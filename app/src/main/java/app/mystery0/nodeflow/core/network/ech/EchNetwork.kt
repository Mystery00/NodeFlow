package app.mystery0.nodeflow.core.network.ech

import android.net.ConnectivityManager
import android.os.SystemClock
import app.mystery0.nodeflow.domain.settings.EchDomainTrace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** 将 Android 网络、计时和实际探测与路由状态机隔离。 */
internal interface EchNetwork {
    fun networkHandle(): Long?
    fun elapsedMs(): Long
    fun epochSeconds(): Long
    suspend fun candidates(fallback: String, host: String): List<EchCandidate>
    suspend fun probe(host: String, candidate: EchCandidate): EchProbeHit?
    suspend fun inspect(host: String, client: OkHttpClient): EchDomainTrace
}

internal class AndroidEchNetwork(private val connectivity: ConnectivityManager) : EchNetwork {
    private val dns by lazy { EchDns() }
    private val tls by lazy { EchTls() }

    override fun networkHandle() = connectivity.activeNetwork?.networkHandle
    override fun elapsedMs() = SystemClock.elapsedRealtime()
    override fun epochSeconds() = System.currentTimeMillis() / 1000

    override suspend fun candidates(fallback: String, host: String) = runInterruptible(Dispatchers.IO) {
        // 为握手至少预留一轮单节点超时。慢解析器不能拖垮已收集到的候选。
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(ECH_TEST_TIMEOUT_MS - ECH_PROBE_TIMEOUT_MS)
        collectCandidates(fallback, host) { server, name -> dns.lookup(server, name, deadline) }
    }

    override suspend fun probe(host: String, candidate: EchCandidate) = withContext(Dispatchers.IO) {
        tls.probe(host, candidate)
    }

    override suspend fun inspect(host: String, client: OkHttpClient) = tls.inspectHost(host, client)
}
