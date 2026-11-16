package com.empuci.schoolmgt.feature.reportcards

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

internal actual fun formatReportGeneratedAt(iso: String, timezone: String, locale: String): String {
    val normalized = normalizedReportInstant(iso) ?: return "Date unavailable"
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val position = ParsePosition(0)
        val instant = parser.parse(normalized, position)
        if (instant == null || position.index != normalized.length) return "Date unavailable"
        val zone = timezone.takeIf { it in TimeZone.getAvailableIDs() } ?: "UTC"
        SimpleDateFormat("EEEE, d MMMM, yyyy", Locale.forLanguageTag(locale)).apply {
            timeZone = TimeZone.getTimeZone(zone)
        }.format(instant)
    } catch (_: Exception) { "Date unavailable" }
}
