package dev.takeoff.util

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class TakeoffDateFormatterTest {
    @Test
    fun formatsSameDayTimestampInIst() {
        val ist = ZoneId.of("Asia/Kolkata")
        val now = ZonedDateTime.of(2026, 12, 16, 11, 0, 0, 0, ist)
        val millis = ZonedDateTime.of(2026, 12, 16, 10, 45, 30, 0, ist).toInstant().toEpochMilli()
        assertEquals("10:45:30", TakeoffDateFormatter.formatTimestamp(millis, context = null, now = now))
    }
}
