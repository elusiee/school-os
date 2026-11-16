package com.empuci.schoolmgt.feature.broadcast.domain

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

internal actual fun deviceTimeZoneId(): String = TimeZone.getDefault().id

internal actual fun localDateTimeToUtcIso(date: String, time: String, zoneId: String): String? = try {
    val parser = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
        isLenient = false
        timeZone = TimeZone.getTimeZone(zoneId)
    }
    val parsed = parser.parse("$date $time")
    if (parsed == null) null else SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }.format(parsed)
} catch (_: Exception) {
    null
}

internal actual fun utcIsoToLocalDateTime(iso: String, zoneId: String): String? = try {
    val core = iso.substringBefore('.').removeSuffix("Z")
    val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
        isLenient = false
        timeZone = TimeZone.getTimeZone("UTC")
    }
    val parsed = parser.parse(core)
    if (parsed == null) null else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
        timeZone = TimeZone.getTimeZone(zoneId)
    }.format(parsed)
} catch (_: Exception) {
    null
}
