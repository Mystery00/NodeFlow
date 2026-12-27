package app.mystery0.nodeflow.core.network.ech

import app.mystery0.nodeflow.domain.settings.EchNodeResult
import app.mystery0.nodeflow.domain.settings.EchTraceState
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicInteger

internal fun candidate(index: Int) =
    EchCandidate(byteArrayOf(1), InetAddress.getByName("192.0.2.$index"), 60)

internal fun EchCandidate.node(ms: Long) =
    EchNodeResult(address.hostAddress!!, ms, "HKG", "TLSv1.3", "http/2", resolverLabel)

@OptIn(ExperimentalCoroutinesApi::class)
class EchSpeedTestTest {
    @Test
    fun traceRetainsOnlyProtocolAndColoForMatchingHost() {
        val body = "ip=1.2.3.4\r\nh=$V2EX_HOST\r\nuag=private-agent\r\nloc=CN\r\n" +
            "sni=encrypted\r\ncolo=HKG\r\ntls=TLSv1.3\r\nhttp=http/2\r\n"
        val parsed = parseCloudflareTrace(V2EX_HOST, 200, body)
        assertThat(parsed).isEqualTo(ParsedTrace(EchTraceState.Encrypted, "HKG", "TLSv1.3", "http/2"))
        for (privateValue in listOf("1.2.3.4", "private-agent", "CN")) {
            assertThat(parsed.toString()).doesNotContain(privateValue)
        }
        assertThat(parseCloudflareTrace(V2EX_HOST, 200, "h=$V2EX_HOST\ncolo=ip=1.2.3.4\ntls=uag=X\nhttp=loc=CN"))
            .isEqualTo(ParsedTrace(EchTraceState.Unknown))
    }

    @Test
    fun traceRejectsUntrustedResponsesAndDistinguishesUnknownFromPlaintext() {
        val valid = "h=$V2EX_HOST\nsni=encrypted\ncolo=SIN"
        for (code in listOf(201, 302, 503)) {
            assertThat(parseCloudflareTrace(V2EX_HOST, code, valid)).isEqualTo(ParsedTrace(EchTraceState.Failed))
        }
        for (body in listOf("sni=encrypted", "h=other.example\nsni=encrypted", "$valid\nsni=plaintext")) {
            assertThat(parseCloudflareTrace(V2EX_HOST, 200, body).state).isEqualTo(EchTraceState.Failed)
        }
        assertThat(parseCloudflareTrace(V2EX_HOST, 200, "h=$V2EX_HOST\nsni=plaintext").state)
            .isEqualTo(EchTraceState.Plaintext)
        assertThat(parseCloudflareTrace(V2EX_HOST, 200, "h=$V2EX_HOST\nsni=other").state)
            .isEqualTo(EchTraceState.Unknown)
    }

    @Test
    fun inspectionReadsOnlyBoundedSuccessfulTraceResponses() = runTest {
        val tls = EchTls()
        val body = "h=$V2EX_HOST\nsni=encrypted\n"
        suspend fun inspect(code: Int, content: String): EchTraceState {
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                if (code == 0) throw IOException("offline")
                Response.Builder().request(request).code(code).protocol(Protocol.HTTP_2)
                    .message("test").body(content.toResponseBody()).build()
            }.build()
            return tls.inspectHost(V2EX_HOST, client).state
        }
        assertThat(inspect(200, body)).isEqualTo(EchTraceState.Encrypted)
        assertThat(inspect(200, body + "x".repeat(8192))).isEqualTo(EchTraceState.Failed)
        assertThat(inspect(302, body)).isEqualTo(EchTraceState.Failed)
        assertThat(inspect(0, "")).isEqualTo(EchTraceState.Failed)
    }

    @Test
    fun collectsInResolverAndHostOrderKeepingFirstConfigDespiteFailures() {
        val queries = mutableListOf<Pair<String, String>>()
        val fallback = "192.0.2.50"
        val result = collectCandidates(fallback, V2EX_HOST) { server, host ->
            queries += server to host
            when (server) {
                SYSTEM_DNS -> if (host == V2EX_HOST) listOf(candidate(1)) else listOf(candidate(1).copy(ttl = 10), candidate(2))
                builtInResolvers[1] -> throw IOException("offline")
                builtInResolvers[2] -> listOf(candidate(2), candidate(3))
                else -> listOf(candidate(4))
            }
        }
        assertThat(queries).containsExactlyElementsIn((builtInResolvers + fallback).flatMap {
            listOf(it to V2EX_HOST, it to BOOTSTRAP_HOST)
        }).inOrder()
        assertThat(result.map { it.address }).containsExactlyElementsIn((1..4).map { candidate(it).address }).inOrder()
        assertThat(result.first().ttl).isEqualTo(60)
        assertThat(result.map { it.resolver }).containsExactly("system", "system", "dnspod", "custom").inOrder()
        assertThat(result.last().resolverLabel).doesNotContain(fallback)
    }

    @Test
    fun filtersNonPublicAddressesBeforeApplyingGlobalCap() {
        val invalid = listOf("0.0.0.0", "127.0.0.1", "10.1.2.3", "192.168.1.1", "100.64.0.1", "224.0.0.1",
            "::1", "fc00::1", "fe80::1", "ff02::1").map { candidate(1).copy(address = InetAddress.getByName(it)) }
        val result = collectCandidates("", V2EX_HOST) { server, _ ->
            if (server == SYSTEM_DNS) invalid + (1..8).map(::candidate) else (8..15).map(::candidate)
        }
        assertThat(result.map { it.address }).containsExactlyElementsIn((1..12).map { candidate(it).address }).inOrder()
        assertThat(result.last().resolver).isEqualTo("alidns")
    }

    @Test
    fun limitsParallelismAndRanksSuccessfulNodesByMeasuredLatency() = runTest {
        val active = AtomicInteger()
        val peak = AtomicInteger()
        val ranked = rankEchCandidates((1..10).map(::candidate)) {
            peak.accumulateAndGet(active.incrementAndGet(), ::maxOf)
            try {
                delay(50)
                val n = it.address.address.last().toLong()
                when (n) {
                    2L -> throw IOException("handshake failed")
                    4L -> null
                    else -> it.node(11 - n)
                }
            } finally {
                active.decrementAndGet()
            }
        }
        assertThat(peak.get()).isEqualTo(3)
        assertThat(active.get()).isEqualTo(0)
        assertThat(ranked.map { it.latencyMs }).containsExactly(1L, 2L, 3L, 4L, 5L, 6L, 8L, 10L).inOrder()
    }

    @Test
    fun deadlineCancelsSlowProbesAndKeepsAlreadyCompletedHits() = runTest {
        val ranked = rankEchCandidates((1..6).map(::candidate)) {
            val ms = when (it.address.address.last().toInt()) {
                1 -> 7_999L
                3 -> 100L
                else -> 12_000L
            }
            delay(ms)
            it.node(ms)
        }
        assertThat(currentTime).isEqualTo(8_000)
        assertThat(ranked).containsExactly(candidate(3).node(100), candidate(1).node(7_999)).inOrder()
    }

    @Test
    fun manualChoiceFallsBackOnlyWhenThereIsAnAlternative() {
        val fast = candidate(1).node(10)
        val slow = candidate(2).node(80)
        val ranked = listOf(fast, slow)
        assertThat(pickPreferredNode(ranked, "")).isEqualTo(fast to false)
        assertThat(pickPreferredNode(ranked, slow.ip)).isEqualTo(slow to false)
        assertThat(pickPreferredNode(ranked, candidate(3).node(1).ip)).isEqualTo(fast to true)
        assertThat(pickPreferredNode(emptyList<EchNodeResult>(), slow.ip)).isEqualTo(null to false)
    }
}
