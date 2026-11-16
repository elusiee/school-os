@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.empuci.schoolmgt.feature.broadcast.domain

import platform.Foundation.*

private fun posixFormatter(pattern: String, zone: NSTimeZone): NSDateFormatter {
    val formatter = NSDateFormatter()
    formatter.locale = NSLocale(localeIdentifier = "en_US_POSIX")
    formatter.timeZone = zone
    formatter.dateFormat = pattern
    formatter.lenient = false
    return formatter
}

internal actual fun deviceTimeZoneId(): String = NSTimeZone.localTimeZone.name

internal actual fun localDateTimeToUtcIso(date: String, time: String, zoneId: String): String? {
    val zone = NSTimeZone.timeZoneWithName(zoneId) ?: NSTimeZone.localTimeZone
    val parsed = posixFormatter("yyyy-MM-dd HH:mm", zone).dateFromString("$date $time") ?: return null
    return posixFormatter("yyyy-MM-dd'T'HH:mm:ss'Z'", NSTimeZone.timeZoneForSecondsFromGMT(0)).stringFromDate(parsed)
}

internal actual fun utcIsoToLocalDateTime(iso: String, zoneId: String): String? {
    val core = iso.substringBefore('.').removeSuffix("Z")
    val parsed = posixFormatter("yyyy-MM-dd'T'HH:mm:ss", NSTimeZone.timeZoneForSecondsFromGMT(0)).dateFromString(core) ?: return null
    val zone = NSTimeZone.timeZoneWithName(zoneId) ?: NSTimeZone.localTimeZone
    return posixFormatter("yyyy-MM-dd HH:mm", zone).stringFromDate(parsed)
}
