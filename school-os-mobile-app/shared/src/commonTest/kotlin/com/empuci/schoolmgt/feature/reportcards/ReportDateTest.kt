package com.empuci.schoolmgt.feature.reportcards

import kotlin.test.*

class ReportDateTest {
    @Test fun normalizesNanosecondsWithoutLosingTimezone() {
        assertEquals("2026-10-19T20:02:40+0000", normalizedReportInstant("2026-10-19T20:02:40.543480Z"))
        assertEquals("2026-10-20T00:30:00+0100", normalizedReportInstant("2026-10-20T00:30:00+01:00"))
    }
    @Test fun formatsDateInSchoolTimezoneAcrossMidnight() {
        assertEquals("Tuesday, 20 October, 2026",
            formatReportGeneratedAt("2026-10-19T23:30:00Z", "Africa/Lagos", "en-NG"))
        assertEquals("Monday, 19 October, 2026",
            formatReportGeneratedAt("2026-10-19T20:02:40.543480Z", "Africa/Lagos", "en-NG"))
    }
    @Test fun invalidOrMissingDatesDoNotExposeRawTimestamp() {
        assertNull(normalizedReportInstant(""))
        assertNull(normalizedReportInstant("2026-10-20"))
        assertEquals("Date unavailable", formatReportGeneratedAt("not-a-date", "Africa/Lagos", "en-NG"))
    }
}
