package app.mystery0.nodeflow.core.network.ech

import app.mystery0.nodeflow.core.datastore.SettingsStore
import app.mystery0.nodeflow.domain.settings.EchConnection
import app.mystery0.nodeflow.domain.settings.EchDomainTrace
import app.mystery0.nodeflow.domain.settings.EchSnapshot
import app.mystery0.nodeflow.domain.settings.EchStatus
import app.mystery0.nodeflow.domain.settings.EchTraceState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException
import java.net.Proxy

private val managedHosts = EchConnection.managedHosts

internal fun usesEch(url: okhttp3.HttpUrl, images: Boolean): Boolean =
    url.isHttps && url.port == 443 && (url.host == V2EX_HOST || (images && url.host in managedHosts))

internal class EchRouting(
    private val store: SettingsStore,
    private val network: EchNetwork,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : EchConnection, Interceptor {
    private class HostRoute {
        val mutex = Mutex()
        var cached: Cached? = null
    }

    private data class Cached(
        val hits: List<EchProbeHit>,
        val total: Int,
        val untilMs: Long,
        val testedAt: Long,
    )

    // 网络或解析器变更时整组替换。旧探测即使晚到也不能覆盖新网络的快照。
    private class Session(val handle: Long?, val fallback: String) {
        val hosts = managedHosts.associateWith { HostRoute() }
        val inspection = Mutex()
        @Volatile var manualIp = ""
    }

    private val settingsLock = Mutex()
    private var current: Session? = null
    private val state = MutableStateFlow(EchSnapshot())
    private val legacyStatus = MutableStateFlow(EchStatus.Idle)
    override val snapshot = state.asStateFlow()
    override val status = legacyStatus.asStateFlow()

    init {
        // 即使设置页已经离开，关闭开关也应立即丢弃所有域名的缓存。
        scope.launch {
            store.settings.map { it.echEnabled to it.echFallbackDns }.distinctUntilChanged().collect {
                session()
            }
        }
    }

    private suspend fun session(): Session? = settingsLock.withLock {
        val settings = store.settings.first()
        val handle = if (settings.echEnabled) network.networkHandle() else null
        synchronized(this) {
            val old = current
            if (!settings.echEnabled) {
                current = null
                publish(EchSnapshot())
            } else if (old == null || old.handle != handle || old.fallback != settings.echFallbackDns) {
                current = Session(handle, settings.echFallbackDns)
                publish(EchSnapshot(manualIp = settings.echPreferredIp))
            }
            current?.apply { manualIp = settings.echPreferredIp }
        }
    }

    private fun publish(value: EchSnapshot) {
        state.value = value
        legacyStatus.value = value.status
    }

    @Synchronized
    private fun Session.update(transform: (EchSnapshot) -> EchSnapshot) {
        if (current === this) publish(transform(state.value))
    }

    private suspend fun Session.measure(host: String): Cached {
        val started = network.elapsedMs()
        val candidates = try {
            network.candidates(fallback, host)
        } catch (_: IOException) {
            emptyList()
        }
        val remaining = ECH_TEST_TIMEOUT_MS - (network.elapsedMs() - started)
        val hits = rankEchCandidates(candidates, totalTimeoutMs = remaining) { network.probe(host, it) }
        // 整批按最短有效期失效，避免手动切回已过期的地址。失败只短暂缓存。
        val ttl = hits.minOfOrNull { it.ttl }?.coerceIn(0, 3600)
        val until = if (ttl == null) network.elapsedMs() + 5000 else started + ttl * 1000
        return Cached(hits, candidates.size, until, network.epochSeconds())
    }

    private suspend fun Session.route(host: String, force: Boolean = false, selecting: Boolean = false): OkHttpClient? {
        val slot = hosts.getValue(host)
        val main = host == V2EX_HOST
        return slot.mutex.withLock {
            if (session() !== this) return@withLock null
            val cached = slot.cached?.takeIf { !force && it.untilMs > network.elapsedMs() }
            val missing = selecting && manualIp.isNotBlank() && cached?.hits?.none { it.ip == manualIp } == true
            val result = if (cached != null && !missing) cached else {
                val previous = snapshot.value
                if (main) update {
                    it.copy(status = EchStatus.Checking, isSpeedTesting = true, manualIp = manualIp, errorMessage = null)
                }
                try {
                    val measured = measure(host)
                    if (session() !== this) return@withLock null
                    slot.cached = measured
                    measured
                } catch (failure: Throwable) {
                    if (main) update {
                        it.copy(status = previous.status, isSpeedTesting = false, errorMessage = previous.errorMessage)
                    }
                    throw failure
                }
            }
            // 图片域名只复用本域名验证过的连接，优先选择主站当前使用的地址。
            val preferred = if (main) manualIp else snapshot.value.activeNode?.ip ?: manualIp
            val (hit, fellBack) = pickPreferredNode(result.hits, preferred)
            if (main) update {
                it.copy(
                    status = if (hit != null) EchStatus.Ready else EchStatus.Unavailable,
                    isSpeedTesting = false,
                    activeNode = hit?.nodeResult,
                    nodes = result.hits.map { node -> node.nodeResult },
                    totalCandidates = result.total,
                    manualIp = preferred,
                    fellBackToAuto = fellBack,
                    lastTestedAtEpochSeconds = result.testedAt,
                    errorMessage = if (hit == null) "当前网络未能建立 ECH 连接" else null,
                )
            }
            hit?.client
        }
    }

    override suspend fun check(force: Boolean) {
        session()?.route(V2EX_HOST, force)
    }

    override suspend fun speedTest() = check(force = true)

    override suspend fun selectNode(ip: String) {
        store.setEchPreferredIp(ip.trim())
        session()?.route(V2EX_HOST, selecting = true)
    }

    override suspend fun inspectDomains() {
        val active = session() ?: return
        active.inspection.withLock {
            active.update { it.copy(isInspectingDomains = true, domainTraces = emptyList(), lastInspectedAtEpochSeconds = null) }
            try {
                for (host in managedHosts) {
                    currentCoroutineContext().ensureActive()
                    val trace = try {
                        active.route(host)?.let { network.inspect(host, it) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    } ?: EchDomainTrace(host, EchTraceState.Failed, null, null, null, null)
                    if (session() !== active) return
                    active.update { it.copy(domainTraces = it.domainTraces + trace) }
                }
                active.update { it.copy(lastInspectedAtEpochSeconds = network.epochSeconds()) }
            } finally {
                active.update { it.copy(isInspectingDomains = false) }
            }
        }
    }

    override fun intercept(chain: Interceptor.Chain): Response = intercept(chain, images = false)

    val imageInterceptor = Interceptor { intercept(it, images = true) }

    private fun intercept(chain: Interceptor.Chain, images: Boolean): Response {
        val request = chain.request()
        if (!usesEch(request.url, images)) return chain.proceed(request)
        val route = runBlocking {
            val active = session() ?: return@runBlocking null
            active.route(request.url.host) ?: throw IOException("ECH connection unavailable")
        } ?: return chain.proceed(request)
        // 仅覆盖连接参数，沿用认证拦截器、Cookie 和写请求的重试策略。
        return chain.withProxy(Proxy.NO_PROXY).withDns(route.dns)
            .withSslSocketFactory(route.sslSocketFactory, route.x509TrustManager)
            .withConnectionPool(route.connectionPool).proceed(request)
    }
}
