package app.mystery0.nodeflow.core.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val SecondsPerMinute = 60L
private const val SecondsPerHour = 60L * SecondsPerMinute
private const val SecondsPerDay = 24L * SecondsPerHour

private val SameYearFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

internal fun formatAccountJoinDate(epochSeconds: Long?, zoneId: ZoneId = ZoneId.systemDefault()): String? =
    epochSeconds?.takeIf { it > 0 }?.let {
        Instant.ofEpochSecond(it).atZone(zoneId).toLocalDate().toString()
    }

fun formatEpochSeconds(
    epochSeconds: Long?,
    nowEpochSeconds: Long = Instant.now().epochSecond,
    zoneId: ZoneId = ZoneId.systemDefault(),
): String {
    if (epochSeconds == null || epochSeconds <= 0) return ""
    val elapsedSeconds = nowEpochSeconds - epochSeconds
    if (elapsedSeconds < SecondsPerMinute) return "刚刚"
    if (elapsedSeconds < SecondsPerHour) return "${elapsedSeconds / SecondsPerMinute} 分钟前"
    if (elapsedSeconds < SecondsPerDay) return "${elapsedSeconds / SecondsPerHour} 小时前"
    val date = Instant.ofEpochSecond(epochSeconds).atZone(zoneId)
    val currentYear = Instant.ofEpochSecond(nowEpochSeconds).atZone(zoneId).year
    return if (date.year == currentYear) SameYearFormatter.format(date) else date.toLocalDate().toString()
}
