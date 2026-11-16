package com.empuci.schoolmgt.core.ui.components

/** Pure multiplatform UTC calendar arithmetic for Material 3 DatePicker (UTC-midnight millis).
 * The selected school-local calendar DATE is stored as yyyy-MM-dd, not a timezone-sensitive instant.
 */
internal object SchoolOSCalendar {
    private const val dayMillis = 86_400_000L
    private val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    fun epochMillis(date: String): Long? {
        val match = Regex("(\\d{4})-(\\d{2})-(\\d{2})").matchEntire(date) ?: return null
        val y = match.groupValues[1].toInt()
        val m = match.groupValues[2].toInt()
        val d = match.groupValues[3].toInt()
        if (y !in 1..9999 || m !in 1..12) return null
        val leap = (y % 4 == 0 && y % 100 != 0) || y % 400 == 0
        val lastDay = when (m) { 2 -> if (leap) 29 else 28; 4, 6, 9, 11 -> 30; else -> 31 }
        if (d !in 1..lastDay) return null
        val year = y - if (m <= 2) 1 else 0
        val era = year / 400
        val yearOfEra = year - era * 400
        val monthIndex = m + if (m > 2) -3 else 9
        val dayOfYear = (153 * monthIndex + 2) / 5 + d - 1
        val yearOfEraDay = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear
        return (era * 146097L + yearOfEraDay - 719468L) * dayMillis
    }

    fun isoFromEpochMillis(millis: Long): String {
        val z = SchoolOSCalendarFloor.div(millis, dayMillis) + 719468L
        val era = SchoolOSCalendarFloor.div(z, 146097L)
        val doe = (z - era * 146097L).toInt()
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        var y = yoe + era.toInt() * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = mp + if (mp < 10) 3 else -9
        if (m <= 2) y++
        return "${y.toString().padStart(4, '0')}-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
    }

    fun friendly(date: String): String {
        if (epochMillis(date) == null) return "Choose date"
        val m = date.substring(5, 7).toInt()
        return "${date.substring(8, 10).toInt()} ${months[m - 1]} ${date.substring(0, 4)}"
    }
}

/** Kotlin/JVM and Kotlin/Native consistently floor negative epoch-day values. */
private object SchoolOSCalendarFloor {
    fun div(a: Long, b: Long): Long {
        val q = a / b
        return if (a % b != 0L && ((a < 0L) != (b < 0L))) q - 1 else q
    }
}
