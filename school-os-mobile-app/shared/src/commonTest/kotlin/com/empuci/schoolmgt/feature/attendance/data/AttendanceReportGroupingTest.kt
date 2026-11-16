package com.empuci.schoolmgt.feature.attendance.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AttendanceReportGroupingTest {
    @Test fun groupsByDateAndStatus() {
        val values = listOf(
            AttendanceReportMark("2026-10-17", "PRESENT"),
            AttendanceReportMark("2026-10-17", "LATE"),
            AttendanceReportMark("2026-10-16", "ABSENT"),
            AttendanceReportMark("2026-10-16", "EXCUSED")
        )
        val dates = attendanceDaySummaries(values)
        assertEquals(2, dates.size)
        assertEquals("2026-10-17", dates[0].date)
        assertEquals(2, dates[0].total)
        assertEquals(1, dates[0].present)
        assertEquals(1, dates[0].late)
        assertEquals(1, dates[1].absent)
        assertEquals(1, dates[1].excused)
    }
    @Test fun emptyReportReturnsEmptyDates() {
        assertTrue(attendanceDaySummaries(emptyList()).isEmpty())
    }
}
