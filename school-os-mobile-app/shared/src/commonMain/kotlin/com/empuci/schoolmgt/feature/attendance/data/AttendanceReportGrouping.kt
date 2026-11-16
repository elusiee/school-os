package com.empuci.schoolmgt.feature.attendance.data

/** Pure grouping logic used by the staff report overview. */
data class AttendanceReportMark(val date: String, val status: String)

data class AttendanceDaySummary(
    val date: String, val present: Int, val absent: Int, val late: Int, val excused: Int
) {
    val total: Int get() = present + absent + late + excused
}

fun attendanceDaySummaries(marks: List<AttendanceReportMark>): List<AttendanceDaySummary> =
    marks.groupBy { it.date }.map { (date, records) ->
        AttendanceDaySummary(date,
            records.count { it.status == "PRESENT" },
            records.count { it.status == "ABSENT" },
            records.count { it.status == "LATE" },
            records.count { it.status == "EXCUSED" })
    }.sortedByDescending { it.date }
