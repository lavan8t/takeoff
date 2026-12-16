package dev.takeoff.util

import android.content.Context
import android.text.format.DateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object TakeoffDateFormatter {
    private val istZone: ZoneId = ZoneId.of("Asia/Kolkata")

    fun formatTimestamp(
        epochMillis: Long,
        context: Context? = null,
        now: ZonedDateTime = ZonedDateTime.now(istZone),
    ): String {
        val is24Hour = context?.let { DateFormat.is24HourFormat(it) } ?: true
        val zoned = Instant.ofEpochMilli(epochMillis).atZone(istZone)
        val timePattern = if (is24Hour) "HH:mm:ss" else "h:mm:ss a"
        val pattern = if (zoned.year == now.year && zoned.dayOfYear == now.dayOfYear) {
            timePattern
        } else if (zoned.year == now.year) {
            "d MMM, $timePattern"
        } else {
            "d MMM yyyy, $timePattern"
        }
        return zoned.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
    }
}
