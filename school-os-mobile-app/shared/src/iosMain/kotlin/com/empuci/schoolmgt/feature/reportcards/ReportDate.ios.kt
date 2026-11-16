@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package com.empuci.schoolmgt.feature.reportcards

import platform.Foundation.*

internal actual fun formatReportGeneratedAt(iso: String, timezone: String, locale: String): String {
    val normalized = normalizedReportInstant(iso) ?: return "Date unavailable"
    val parser = NSDateFormatter().apply {
        this.locale = NSLocale(localeIdentifier = "en_US_POSIX")
        timeZone = NSTimeZone.timeZoneForSecondsFromGMT(0)
        dateFormat = "yyyy-MM-dd'T'HH:mm:ssZ"
        lenient = false
    }
    val instant = parser.dateFromString(normalized) ?: return "Date unavailable"
    return NSDateFormatter().apply {
        this.locale = NSLocale(localeIdentifier = locale.replace('-', '_'))
        timeZone = NSTimeZone.timeZoneWithName(timezone) ?: NSTimeZone.timeZoneForSecondsFromGMT(0)
        dateFormat = "EEEE, d MMMM, yyyy"
    }.stringFromDate(instant)
}
