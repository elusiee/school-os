package com.empuci.schoolmgt.feature.reportcards

/** Normalize ISO instants to second precision and a numeric offset, preserving the date instant. */
internal fun normalizedReportInstant(input: String): String? {
    val match = Regex("^(\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2})(?:\\.\\d{1,9})?(Z|[+-]\\d{2}:?\\d{2})$").matchEntire(input.trim()) ?: return null
    val offset = match.groupValues[2].let { if (it == "Z") "+0000" else it.replace(":", "") }
    return match.groupValues[1] + offset
}

internal expect fun formatReportGeneratedAt(iso: String, timezone: String, locale: String): String
