package com.empuci.schoolmgt.feature.attendance.presentation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AttendanceCalendarTest {
    @Test fun datePickerRoundTripsDatesInSupportedRange() {
        listOf("1900-01-01", "1969-12-31", "1970-01-01", "2000-02-29",
            "2026-10-17", "2030-12-31", "2100-03-01").forEach { date ->
            assertEquals(date, AttendanceCalendar.isoFromEpochMillis(
                assertNotNull(AttendanceCalendar.epochMillis(date))))
        }
    }

    @Test fun invalidDatesRejected() {
        assertNull(AttendanceCalendar.epochMillis("2026-02-29"))
        assertNull(AttendanceCalendar.epochMillis("2026-13-10"))
        assertNull(AttendanceCalendar.epochMillis("bad"))
    }

    @Test fun utcMidnightBoundariesAndReadableDate() {
        assertEquals("1969-12-31", AttendanceCalendar.isoFromEpochMillis(-1L))
        assertEquals("17 Oct 2026", AttendanceCalendar.friendly("2026-10-17"))
    }
}
