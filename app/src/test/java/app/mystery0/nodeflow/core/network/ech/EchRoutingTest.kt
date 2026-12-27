package app.mystery0.nodeflow.core.network.ech

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import app.mystery0.nodeflow.core.datastore.SettingsStore
import app.mystery0.nodeflow.domain.settings.EchDomainTrace
import app.mystery0.nodeflow.domain.settings.EchSnapshot
import app.mystery0.nodeflow.domain.settings.EchStatus
import app.mystery0.nodeflow.domain.settings.EchTraceState
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.junit.Test
import java.io.IOException
import java.net.InetAddress

@OptIn(ExperimentalCoroutinesApi::class)
class EchRoutingTest {
    private val data = object : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }
    private val store = SettingsStore(data)
    private val network = FakeNetwork()
    private val hosts = listOf(V2EX_HOST, "cdn.v2ex.com", "i.v2ex.co", "i.v2ex.com")

    private class FakeNetwork : EchNetwork {
        var handle = 1L
        var elapsed = 0L
        var ttl = 60L
        var dnsMs = 0L
        var slowMs = 10L
        var available = true
        var failedHost: String? = null
        val lookups = mutableListOf<Pair<String, String>>()
        val inspected = mutableListOf<Pair<String, String>>()
        private val clients = mutableMapOf<OkHttpClient, Pair<String, String>>()

        override fun networkHandle() = handle
        override fun elapsedMs() = elapsed
        override fun epochSeconds() = 1_000L + elapsed / 1000

        override suspend fun candidates(fallback: String, host: String): List<EchCandidate> {
            lookups += host to fallback
            delay(dnsMs)
            elapsed += dnsMs
            return listOf(candidate(1), candidate(2), candidate(3))
        }

        override suspend fun probe(host: String, candidate: EchCandidate): EchProbeHit? {
            val index = candidate.address.address.last().toInt()
            delay(if (index == 1) 10 else slowMs)
            if (!available || index == 3) return null
            val node = candidate.node(if (index == 2) 40 else 10)
            val client = OkHttpClient()
            clients[client] = host to node.ip
            return EchProbeHit(client, node, ttl)
        }

        override suspend fun inspect(host: String, client: OkHttpClient): EchDomainTrace {
            val route = clients.getValue(client)
            assertThat(route.first).isEqualTo(host)
            inspected += route
            delay(100)
            if (host == failedHost) throw IOException("offline")
            return EchDomainTrace(host, EchTraceState.Encrypted, 100, "SIN", "TLSv1.3", "http/2")
        }
    }

    private suspend fun TestScope.routing(): EchRouting {
        store.setEchEnabled(true)
        return EchRouting(store, network, backgroundScope)
    }

    @Test
    fun speedTestPublishesRankedHitsAndCachedSelectionPersistsWithoutAnotherLookup() = runTest {
        val routing = routing()
        val job = launch { routing.speedTest() }
        runCurrent()
        assertThat(routing.status.value).isEqualTo(EchStatus.Checking)
        assertThat(routing.snapshot.value.isSpeedTesting).isTrue()
        job.join()
        val ready = routing.snapshot.value
        assertThat(ready.status).isEqualTo(EchStatus.Ready)
        assertThat(ready.isSpeedTesting).isFalse()
        assertThat(ready.totalCandidates).isEqualTo(3)
        assertThat(ready.nodes).containsExactly(candidate(1).node(10), candidate(2).node(40)).inOrder()
        assertThat(ready.activeNode).isEqualTo(ready.nodes.first())
        assertThat(ready.lastTestedAtEpochSeconds).isEqualTo(1_000)
        val before = testScheduler.currentTime
        routing.selectNode(" 192.0.2.2 ")
        assertThat(data.data.value[stringPreferencesKey("ech_preferred_ip")]).isEqualTo("192.0.2.2")
        assertThat(SettingsStore(data).settings.first().echPreferredIp).isEqualTo("192.0.2.2")
        assertThat(routing.snapshot.value.activeNode).isEqualTo(ready.nodes.last())
        assertThat(routing.snapshot.value.fellBackToAuto).isFalse()
        routing.selectNode("")
        assertThat(routing.snapshot.value.activeNode).isEqualTo(ready.nodes.first())
        assertThat(store.settings.first().echPreferredIp).isEmpty()
        assertThat(testScheduler.currentTime).isEqualTo(before)
        assertThat(network.lookups).hasSize(1)
        routing.selectNode("192.0.2.3")
        assertThat(network.lookups).hasSize(2)
        assertThat(routing.snapshot.value.manualIp).isEqualTo("192.0.2.3")
        assertThat(routing.snapshot.value.fellBackToAuto).isTrue()
        assertThat(routing.snapshot.value.activeNode).isEqualTo(ready.nodes.first())
    }

    @Test
    fun eachDomainPublishesImmediatelyAndReusesOnlyItsOwnSelectedClient() = runTest {
        val routing = routing()
        network.failedHost = hosts[1]
        val job = launch { routing.inspectDomains() }
        runCurrent()
        assertThat(routing.snapshot.value.isInspectingDomains).isTrue()
        for (count in 1..4) {
            advanceTimeBy(110)
            runCurrent()
            val traces = routing.snapshot.value.domainTraces
            assertThat(traces.map { it.host }).containsExactlyElementsIn(hosts.take(count)).inOrder()
            assertThat(traces.last().state).isEqualTo(if (count == 2) EchTraceState.Failed else EchTraceState.Encrypted)
        }
        job.join()
        assertThat(routing.snapshot.value.isInspectingDomains).isFalse()
        assertThat(routing.snapshot.value.lastInspectedAtEpochSeconds).isEqualTo(1_000)
        routing.selectNode("192.0.2.2")
        routing.inspectDomains()
        assertThat(network.inspected).containsExactlyElementsIn(
            hosts.map { it to "192.0.2.1" } + hosts.map { it to "192.0.2.2" },
        ).inOrder()
        assertThat(network.lookups).hasSize(4)
        store.setEchEnabled(false)
        runCurrent()
        assertThat(routing.snapshot.value).isEqualTo(EchSnapshot())
        assertThat(routing.status.value).isEqualTo(EchStatus.Idle)
        store.setEchEnabled(true)
        routing.inspectDomains()
        assertThat(network.lookups).hasSize(8)
        assertThat(routing.snapshot.value.activeNode?.ip).isEqualTo("192.0.2.2")
    }

    @Test
    fun cancellingInspectionKeepsCompletedDomainsAndReleasesLocks() = runTest {
        val routing = routing()
        val job = launch { routing.inspectDomains() }
        advanceTimeBy(150)
        job.cancelAndJoin()
        val stopped = routing.snapshot.value
        assertThat(stopped.isInspectingDomains).isFalse()
        assertThat(stopped.lastInspectedAtEpochSeconds).isNull()
        assertThat(stopped.domainTraces.map { it.host }).containsExactly(V2EX_HOST)
        routing.inspectDomains()
        assertThat(routing.snapshot.value.domainTraces).hasSize(4)
    }

    @Test
    fun dnsAndProbesShareOneDeadlineWithoutLosingFastHits() = runTest {
        network.dnsMs = 4_000
        network.slowMs = 6_000
        val routing = routing()
        routing.speedTest()
        assertThat(testScheduler.currentTime).isEqualTo(8_000)
        assertThat(routing.snapshot.value.nodes).containsExactly(candidate(1).node(10))
        assertThat(routing.status.value).isEqualTo(EchStatus.Ready)
    }

    @Test
    fun cancelledRetestRestoresUsableRouteAndClearsBusyFlag() = runTest {
        val routing = routing()
        routing.speedTest()
        val ready = routing.snapshot.value
        val job = launch { routing.speedTest() }
        runCurrent()
        assertThat(routing.status.value).isEqualTo(EchStatus.Checking)
        job.cancelAndJoin()
        assertThat(routing.snapshot.value).isEqualTo(ready)
        assertThat(routing.status.value).isEqualTo(EchStatus.Ready)
        routing.check()
        assertThat(network.lookups).hasSize(2)
    }

    @Test
    fun disabledDuringProbeCannotRepublishStaleResults() = runTest {
        val routing = routing()
        val job = launch { routing.speedTest() }
        runCurrent()
        store.setEchEnabled(false)
        runCurrent()
        assertThat(routing.snapshot.value).isEqualTo(EchSnapshot())
        job.join()
        assertThat(routing.snapshot.value).isEqualTo(EchSnapshot())
        routing.inspectDomains()
        assertThat(network.inspected).isEmpty()
    }

    @Test
    fun cacheHonorsExpiryNetworkDnsAndForcedRefresh() = runTest {
        val routing = routing()
        network.ttl = 9_000L
        routing.check()
        network.elapsed = 3_599_999
        routing.check()
        assertThat(network.lookups).hasSize(1)
        network.elapsed++
        routing.check()
        assertThat(network.lookups).hasSize(2)
        network.handle++
        routing.check()
        assertThat(network.lookups).hasSize(3)
        store.setEchFallbackDns("192.0.2.50")
        network.ttl = 1
        routing.check()
        assertThat(network.lookups.last()).isEqualTo(V2EX_HOST to "192.0.2.50")
        network.elapsed += 1_000
        routing.check()
        assertThat(network.lookups).hasSize(5)
        network.available = false
        routing.speedTest()
        assertThat(routing.status.value).isEqualTo(EchStatus.Unavailable)
        assertThat(routing.snapshot.value.activeNode).isNull()
        assertThat(routing.snapshot.value.nodes).isEmpty()
        assertThat(routing.snapshot.value.errorMessage).isNotNull()
        network.available = true
        routing.check(force = true)
        assertThat(routing.status.value).isEqualTo(EchStatus.Ready)
        assertThat(routing.snapshot.value.errorMessage).isNull()
    }

    @Test
    fun echWithoutIpHintsUsesAddressRecordsAndShortestTtl() {
        val name = org.xbill.DNS.Name.fromString("www.v2ex.com.")
        val https = org.xbill.DNS.Record.fromString(name, org.xbill.DNS.Type.HTTPS, 1, 60, "1 . ech=AQID", name)
        val ip = InetAddress.getByName("192.0.2.5")
        val result = resolveCandidates(V2EX_HOST) { _, type ->
            when (type) {
                org.xbill.DNS.Type.HTTPS -> listOf(https)
                org.xbill.DNS.Type.A -> listOf(org.xbill.DNS.ARecord(name, 1, 10, ip))
                else -> emptyList()
            }
        }
        assertThat(result.single().address).isEqualTo(ip)
        assertThat(result.single().ttl).isEqualTo(10L)
    }

    @Test
    fun onlyKnownHttpsImageOriginsUseImageRoute() {
        for (host in listOf("cdn.v2ex.com", "i.v2ex.co", "i.v2ex.com")) {
            val url = "https://$host/a.png".toHttpUrl()
            assertThat(usesEch(url, images = true)).isTrue()
            assertThat(usesEch(url, images = false)).isFalse()
            val queries = mutableListOf<String>()
            collectCandidates("", host) { _, name ->
                queries += name
                emptyList()
            }
            assertThat(queries).containsExactlyElementsIn(builtInResolvers.flatMap { listOf(host, BOOTSTRAP_HOST) }).inOrder()
        }
        for (url in listOf("http://cdn.v2ex.com/a", "https://i.v2ex.com:8443/a", "https://cdn.v2ex.com.example/a", "https://i.imgur.com/a")) {
            assertThat(usesEch(url.toHttpUrl(), images = true)).isFalse()
        }
    }
}
