package app.mystery0.nodeflow.core.ui

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class FormattersTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = Instant.parse("2026-06-29T05:30:00Z").epochSecond

    @Test
    fun relativeTimeChangesAtMinuteAndHourBoundaries() {
        fun ago(seconds: Long) = formatEpochSeconds(now - seconds, now, zone)
        assertThat(ago(59)).isEqualTo("刚刚")
        assertThat(ago(60)).isEqualTo("1 分钟前")
        assertThat(ago(12 * 60)).isEqualTo("12 分钟前")
        assertThat(ago(3599)).isEqualTo("59 分钟前")
        assertThat(ago(3600)).isEqualTo("1 小时前")
        assertThat(ago(3 * 3600)).isEqualTo("3 小时前")
        assertThat(ago(86400 - 1)).isEqualTo("23 小时前")
    }

    @Test
    fun sameYearOmitsYearAndSecondsStartingAtExactlyOneDay() {
        assertThat(formatEpochSeconds(now - 86400, now, zone)).isEqualTo("06-28 13:30")
        assertThat(formatEpochSeconds(now - 86401, now, zone)).isEqualTo("06-28 13:29")
    }

    @Test
    fun calendarYearUsesLocalZoneForBothInstants() {
        val newYear = Instant.parse("2025-12-31T16:01:00Z").epochSecond
        assertThat(formatEpochSeconds(newYear, now, zone)).isEqualTo("01-01 00:01")
        assertThat(formatEpochSeconds(newYear, now, ZoneId.of("UTC"))).isEqualTo("2025-12-31")
        assertThat(formatEpochSeconds(newYear - 86400, newYear, zone)).isEqualTo("2025-12-31")
        assertThat(formatEpochSeconds(newYear - 3600, newYear, zone)).isEqualTo("1 小时前")
    }

    @Test
    fun missingAndNonPositiveTimestampsAreEmpty() {
        assertThat(formatEpochSeconds(null, now, zone)).isEmpty()
        assertThat(formatEpochSeconds(0, now, zone)).isEmpty()
        assertThat(formatEpochSeconds(-1, now, zone)).isEmpty()
    }
}
