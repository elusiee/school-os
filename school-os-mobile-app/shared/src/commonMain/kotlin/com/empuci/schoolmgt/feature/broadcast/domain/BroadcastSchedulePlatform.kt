package com.empuci.schoolmgt.feature.broadcast.domain

/** Time-zone aware helpers for scheduled broadcasts. Scheduling uses the device's time zone. */
internal expect fun deviceTimeZoneId(): String

/** Converts local "yyyy-MM-dd" + "HH:mm" in [zoneId] to a UTC instant like 2026-11-05T09:00:00Z, or null when invalid. */
internal expect fun localDateTimeToUtcIso(date: String, time: String, zoneId: String): String?

/** Converts a UTC instant string to "yyyy-MM-dd HH:mm" in [zoneId], or null when it cannot be parsed. */
internal expect fun utcIsoToLocalDateTime(iso: String, zoneId: String): String?
