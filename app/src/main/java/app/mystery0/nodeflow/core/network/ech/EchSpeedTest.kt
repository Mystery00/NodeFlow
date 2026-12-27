package app.mystery0.nodeflow.core.network.ech

import app.mystery0.nodeflow.domain.settings.EchMeasurement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentLinkedQueue

internal const val ECH_TEST_TIMEOUT_MS = 8_000L
internal const val ECH_PROBE_TIMEOUT_MS = 3_000L

internal suspend fun <T : EchMeasurement> rankEchCandidates(
    candidates: List<EchCandidate>,
    concurrency: Int = 3,
    totalTimeoutMs: Long = ECH_TEST_TIMEOUT_MS,
    probe: suspend (EchCandidate) -> T?,
): List<T> {
    val permits = Semaphore(concurrency)
    // 结果归外层所有，超时取消未完成的探测时保留已确认的节点。
    val hits = ConcurrentLinkedQueue<T>()
    withTimeoutOrNull(totalTimeoutMs) {
        for (candidate in candidates) launch {
            permits.withPermit {
                val hit = try {
                    probe(candidate)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                } catch (_: LinkageError) {
                    // 当前设备无法加载 Conscrypt。
                    null
                }
                currentCoroutineContext().ensureActive()
                if (hit != null) hits.add(hit)
            }
        }
    }
    return hits.sortedBy { it.latencyMs }
}

internal fun <T : EchMeasurement> pickPreferredNode(ranked: List<T>, manualIp: String): Pair<T?, Boolean> {
    val fastest = ranked.firstOrNull() ?: return null to false
    if (manualIp.isBlank()) return fastest to false
    val preferred = ranked.firstOrNull { it.ip == manualIp }
    return (preferred ?: fastest) to (preferred == null)
}
