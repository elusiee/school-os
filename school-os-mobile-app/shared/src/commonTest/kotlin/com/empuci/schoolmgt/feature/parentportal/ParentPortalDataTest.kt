package com.empuci.schoolmgt.feature.parentportal

import com.empuci.schoolmgt.feature.parentportal.data.*
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class ParentPortalDataTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun decodesTimetableWithUnknownFields() {
        val raw = """[{"timetableId":"t1","timetableName":"SS 1A","termName":"First Term",
            "versionNumber":2,"periods":{"p1":{}},"entries":[
            {"id":"e1","subjectName":"Mathematics","teacherName":"Mr Obi","dayOfWeek":"MONDAY",
             "startTime":"08:00","endTime":"09:00","venueName":"Room 1"}]}]"""
        val rows = json.decodeFromString<List<PersonalTimetableDto>>(raw)
        assertEquals("SS 1A", rows.single().title)
        assertEquals("Mathematics", rows.single().entries.single().subject)
        assertEquals("MONDAY · 08:00–09:00", rows.single().entries.single().whenText)
    }

    @Test
    fun decodesAssessmentAndAssignmentWithNulls() {
        val assessment = json.decodeFromString<StudentAssessmentScheduleDto>(
            """{"studentProfileId":"s1","studentName":"Tobi","sessions":[
                {"id":"a1","assessmentName":"Midterm","assessmentDate":"2026-11-20",
                 "status":"PUBLISHED","classSections":[]}]}"""
        )
        assertEquals("Tobi", assessment.studentName)
        assertEquals("Midterm", assessment.sessions.single().title)

        val assignment = json.decodeFromString<List<ParentAssignmentDto>>(
            """[{"id":"x1","title":"Water Supply Assignment","subjectName":null,
                "allottedMarks":null,"awardedScore":null,"completionStatus":"SUBMITTED","attachments":[]}]"""
        ).single()
        assertEquals("—", assignment.marksText ?: "—")
        assertEquals("SUBMITTED", assignment.completionStatus)
    }

    @Test
    fun decodesPublicScheduleSettings() {
        val settings = json.decodeFromString<PublicScheduleSettingsDto>(
            """{"branchId":"b1","publicTimetableEnabled":false,"publicShowTeacherNames":true,
                "publicAssessmentsShowVenues":true,"updatedAt":"2026-11-16T09:37:53Z"}"""
        )
        assertEquals(false, settings.publicTimetableEnabled)
        assertEquals(true, settings.publicShowTeacherNames)
        assertEquals(true, settings.publicAssessmentsShowVenues)
    }
}
