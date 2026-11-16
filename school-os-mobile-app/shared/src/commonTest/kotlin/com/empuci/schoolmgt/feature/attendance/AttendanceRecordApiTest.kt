package com.empuci.schoolmgt.feature.attendance

import com.empuci.schoolmgt.feature.attendance.data.AttendanceEntryRequest
import com.empuci.schoolmgt.feature.attendance.data.AttendanceSubjectBatchRequest
import com.empuci.schoolmgt.feature.attendance.data.attendanceUpdateBody
import com.empuci.schoolmgt.feature.attendance.data.decodeMissedAttendancePage
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AttendanceRecordApiTest {
    @Test
    fun decodesMissedAttendancePage() {
        val raw = """{"content":[{"studentProfileId":"11111111-1111-1111-1111-111111111111","admissionNumber":"A-01","studentName":"Ada Obi","classSectionName":"JSS1 A","date":"2026-11-02","status":"ABSENT"}],"page":{"size":20,"number":0,"totalElements":30,"totalPages":2}}"""
        val page = decodeMissedAttendancePage(raw, 0)
        assertEquals("Ada Obi", page.rows.single().studentName)
        assertEquals("JSS1 A", page.rows.single().classSectionName)
        assertTrue(page.more)
        assertFailsWith<IllegalStateException> { decodeMissedAttendancePage("""{"content":[{"studentName":"x"}]}""", 0) }
    }

    @Test
    fun updateBodyValidatesStatusAndOptionalDate() {
        val withDate = attendanceUpdateBody("LATE", "2026-11-03")
        assertEquals("LATE", withDate["status"]!!.jsonPrimitive.content)
        assertEquals("2026-11-03", withDate["date"]!!.jsonPrimitive.content)
        assertNull(attendanceUpdateBody("PRESENT", null)["date"])
        assertFailsWith<IllegalArgumentException> { attendanceUpdateBody("MAYBE", null) }
    }

    @Test
    fun subjectBatchSerializesAllRequiredFields() {
        val body = Json.encodeToString(AttendanceSubjectBatchRequest("sec", "sub", "2026-11-03", listOf(AttendanceEntryRequest("stu", "PRESENT"))))
        assertTrue(body.contains("\"classSectionId\":\"sec\"") && body.contains("\"subjectId\":\"sub\"") && body.contains("\"studentProfileId\":\"stu\""))
    }
}
