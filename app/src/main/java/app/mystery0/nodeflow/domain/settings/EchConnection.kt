package app.mystery0.nodeflow.domain.settings

import kotlinx.coroutines.flow.StateFlow

/** 设置页展示当前网络的探测结果。业务请求与手动重试共用探测状态。 */
interface EchConnection {
    companion object {
        val managedHosts = listOf("www.v2ex.com", "cdn.v2ex.com", "i.v2ex.co", "i.v2ex.com")
    }

    val status: StateFlow<EchStatus>
    val snapshot: StateFlow<EchSnapshot>
    suspend fun check(force: Boolean = false)
    suspend fun speedTest()
    /** 空字符串恢复自动优选。 */
    suspend fun selectNode(ip: String)
    suspend fun inspectDomains()
}

enum class EchStatus { Idle, Checking, Ready, Unavailable }

/** 排序和选路共用的节点信息，不暴露网络客户端。 */
interface EchMeasurement {
    val ip: String
    val latencyMs: Long
}

data class EchNodeResult(
    override val ip: String,
    override val latencyMs: Long,
    val colo: String?,
    val tlsVersion: String?,
    val httpProtocol: String?,
    val resolverLabel: String,
) : EchMeasurement

enum class EchTraceState { Encrypted, Plaintext, Unknown, Failed }

data class EchDomainTrace(
    val host: String,
    val state: EchTraceState,
    val latencyMs: Long?,
    val colo: String?,
    val tlsVersion: String?,
    val httpProtocol: String?,
)

data class EchSnapshot(
    val status: EchStatus = EchStatus.Idle,
    val isSpeedTesting: Boolean = false,
    val isInspectingDomains: Boolean = false,
    val activeNode: EchNodeResult? = null,
    val nodes: List<EchNodeResult> = emptyList(),
    val totalCandidates: Int = 0,
    val manualIp: String = "",
    val fellBackToAuto: Boolean = false,
    val domainTraces: List<EchDomainTrace> = emptyList(),
    val lastTestedAtEpochSeconds: Long? = null,
    val lastInspectedAtEpochSeconds: Long? = null,
    val errorMessage: String? = null,
)
