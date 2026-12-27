package app.mystery0.nodeflow.testing

import app.mystery0.nodeflow.domain.settings.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

class FakeEchConnection : EchConnection {
    val checks = mutableListOf<Boolean>()
    val selections = mutableListOf<String>()
    val speedGate = CompletableDeferred<Unit>()
    val inspectionGate = CompletableDeferred<Unit>()
    var speedCalls = 0
    var inspections = 0
    var cancelled = false
    override val status = MutableStateFlow(EchStatus.Idle)
    override val snapshot = MutableStateFlow(EchSnapshot())

    override suspend fun check(force: Boolean) {
        checks += force
        if (force) publish(EchSnapshot(status = EchStatus.Ready))
    }

    private fun publish(value: EchSnapshot) {
        snapshot.value = value
        status.value = value.status
    }

    override suspend fun speedTest() {
        speedCalls++
        publish(EchSnapshot(status = EchStatus.Checking, isSpeedTesting = true))
        speedGate.await()
        publish(EchSnapshot(status = EchStatus.Ready))
    }

    override suspend fun selectNode(ip: String) {
        selections += ip
        publish(snapshot.value.copy(manualIp = ip))
    }

    override suspend fun inspectDomains() {
        inspections++
        val results = EchConnection.managedHosts.map {
            EchDomainTrace(it, EchTraceState.Encrypted, 42, "HKG", "TLSv1.3", "http/2")
        }
        publish(snapshot.value.copy(isInspectingDomains = true, domainTraces = results.take(1)))
        try {
            inspectionGate.await()
            publish(snapshot.value.copy(domainTraces = results))
        } catch (e: CancellationException) {
            cancelled = true
            throw e
        } finally {
            publish(snapshot.value.copy(isInspectingDomains = false))
        }
    }
}
