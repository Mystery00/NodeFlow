package app.mystery0.nodeflow.core.network.ech

import app.mystery0.nodeflow.domain.settings.EchDomainTrace
import app.mystery0.nodeflow.domain.settings.EchMeasurement
import app.mystery0.nodeflow.domain.settings.EchNodeResult
import app.mystery0.nodeflow.domain.settings.EchTraceState
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionSpec
import okhttp3.Dns
import okhttp3.Response
import okhttp3.TlsVersion
import okhttp3.OkHttpClient
import okhttp3.Request
import org.conscrypt.Conscrypt
import org.conscrypt.ConscryptNetworkSecurityPolicy
import org.conscrypt.DomainEncryptionMode
import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.net.Socket
import java.net.UnknownHostException
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import javax.net.ssl.X509ExtendedTrustManager
import kotlin.coroutines.resume

/**
 * EngineSocket 会给 X509ExtendedTrustManager 再套一层代理，导致它读不到 ECH 策略。
 * 使用普通接口保留策略对象；Conscrypt 的 Android 适配器通过反射调用带 Socket/Engine
 * 的校验方法，将握手上下文一并交给系统信任管理器。
 */
internal class EchTrustManager(private val system: X509ExtendedTrustManager) : X509TrustManager by system {
    @androidx.annotation.Keep
    fun getNetworkSecurityPolicy(): org.conscrypt.NetworkSecurityPolicy = object : ConscryptNetworkSecurityPolicy() {
        override fun getDomainEncryptionMode(hostname: String?) = DomainEncryptionMode.REQUIRED
    }

    @androidx.annotation.Keep
    fun checkClientTrusted(c: Array<X509Certificate>, a: String, s: Socket) = system.checkClientTrusted(c, a, s)
    @androidx.annotation.Keep
    fun checkServerTrusted(c: Array<X509Certificate>, a: String, s: Socket) = system.checkServerTrusted(c, a, s)
    @androidx.annotation.Keep
    fun checkClientTrusted(c: Array<X509Certificate>, a: String, e: SSLEngine) = system.checkClientTrusted(c, a, e)
    @androidx.annotation.Keep
    fun checkServerTrusted(c: Array<X509Certificate>, a: String, e: SSLEngine) = system.checkServerTrusted(c, a, e)
}

internal class EchSocketFactory(private val delegate: SSLSocketFactory, private val targetHost: String, private val config: ByteArray) : SSLSocketFactory() {
    override fun createSocket(socket: Socket, host: String, port: Int, autoClose: Boolean): Socket {
        if (host != targetHost || port != 443) throw IOException("Unexpected ECH origin")
        val tls = delegate.createSocket(socket, host, port, autoClose) as SSLSocket
        Conscrypt.setHostname(tls, host)
        Conscrypt.setEchConfigList(tls, config)
        return tls
    }

    override fun getDefaultCipherSuites() = delegate.defaultCipherSuites
    override fun getSupportedCipherSuites() = delegate.supportedCipherSuites
    override fun createSocket(host: String, port: Int): Socket = unsupported()
    override fun createSocket(host: String, port: Int, local: InetAddress, localPort: Int): Socket = unsupported()
    override fun createSocket(host: InetAddress, port: Int): Socket = unsupported()
    override fun createSocket(host: InetAddress, port: Int, local: InetAddress, localPort: Int): Socket = unsupported()
    private fun unsupported(): Nothing = throw IOException("ECH requires an authenticated hostname")
}

internal class EchTls {
    private val manager = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).run {
        init(null as KeyStore?)
        trustManagers.filterIsInstance<X509ExtendedTrustManager>().single()
    }
    private val context = SSLContext.getInstance("TLS", Conscrypt.newProvider()).apply {
        init(null, arrayOf(EchTrustManager(manager)), null)
    }

    fun socketFactory(host: String, config: ByteArray): SSLSocketFactory = EchSocketFactory(context.socketFactory, host, config)

    suspend fun probe(host: String, candidate: EchCandidate): EchProbeHit? {
        val client = OkHttpClient.Builder().proxy(Proxy.NO_PROXY)
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    if (hostname != host) throw UnknownHostException("Unexpected ECH origin")
                    return listOf(candidate.address)
                }
            }).sslSocketFactory(socketFactory(host, candidate.config), manager)
            .connectionSpecs(listOf(ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
                .tlsVersions(TlsVersion.TLS_1_3).build()))
            .retryOnConnectionFailure(false)
            .followRedirects(false)
            .callTimeout(ECH_PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .build()
        val trace = inspectHost(host, client)
        if (trace.state != EchTraceState.Encrypted) return null
        val node = EchNodeResult(
            ip = candidate.address.hostAddress ?: return null,
            latencyMs = trace.latencyMs ?: return null,
            colo = trace.colo,
            tlsVersion = trace.tlsVersion,
            httpProtocol = trace.httpProtocol,
            resolverLabel = candidate.resolverLabel,
        )
        return EchProbeHit(client, node, candidate.ttl)
    }

    /** 取消体检或整轮超时时，同时中断正在握手或读响应的请求。 */
    suspend fun inspectHost(host: String, client: OkHttpClient): EchDomainTrace =
        suspendCancellableCoroutine { continuation ->
            val request = Request.Builder().url("https://$host/cdn-cgi/trace").build()
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            val start = System.nanoTime()
            fun finish(trace: ParsedTrace) {
                val elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)
                continuation.resume(EchDomainTrace(host, trace.state, elapsed, trace.colo, trace.tlsVersion, trace.httpProtocol))
            }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = finish(ParsedTrace(EchTraceState.Failed))

                override fun onResponse(call: Call, response: Response) {
                    val parsed = try {
                        response.use {
                            val source = it.body.source()
                            if (it.code != 200 || source.request(8193)) ParsedTrace(EchTraceState.Failed)
                            else parseCloudflareTrace(host, it.code, source.readUtf8())
                        }
                    } catch (_: IOException) {
                        ParsedTrace(EchTraceState.Failed)
                    }
                    finish(parsed)
                }
            })
        }
}

internal data class EchProbeHit(
    val client: OkHttpClient,
    val nodeResult: EchNodeResult,
    val ttl: Long,
) : EchMeasurement by nodeResult

internal data class ParsedTrace(
    val state: EchTraceState,
    val colo: String? = null,
    val tlsVersion: String? = null,
    val httpProtocol: String? = null,
)

private val coloPattern = Regex("[A-Z]{3}")
private val tlsPattern = Regex("TLSv[0-9]+(?:[.][0-9]+)?")
private val httpPattern = Regex("http/[0-9]+(?:[.][0-9]+)?")

/** 仅提取允许展示的协议和机房字段。主机或加密声明冲突时拒绝该响应。 */
internal fun parseCloudflareTrace(host: String, statusCode: Int, body: String): ParsedTrace {
    val failed = ParsedTrace(EchTraceState.Failed)
    if (statusCode != 200) return failed
    var matchedHost = false
    var state: EchTraceState? = null
    var colo: String? = null
    var tls: String? = null
    var http: String? = null
    for (line in body.lineSequence()) {
        when (line.substringBefore('=')) {
            "h" -> {
                if (line != "h=$host" || matchedHost) return failed
                matchedHost = true
            }
            "sni" -> {
                if (state != null) return failed
                state = when (line) {
                    "sni=encrypted" -> EchTraceState.Encrypted
                    "sni=plaintext" -> EchTraceState.Plaintext
                    else -> EchTraceState.Unknown
                }
            }
            "colo" -> colo = line.substringAfter('=').takeIf(coloPattern::matches)
            "tls" -> tls = line.substringAfter('=').takeIf(tlsPattern::matches)
            "http" -> http = line.substringAfter('=').takeIf(httpPattern::matches)
        }
    }
    if (!matchedHost) return failed
    return ParsedTrace(state ?: EchTraceState.Unknown, colo, tls, http)
}
