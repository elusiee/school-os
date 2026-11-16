package com.empuci.schoolmgt.feature.phase4

import com.empuci.schoolmgt.feature.assessment.data.scoreOverrideBody
import com.empuci.schoolmgt.feature.notifyadmin.decodePermissionCheck
import com.empuci.schoolmgt.feature.reportcards.resultOverrideBody
import com.empuci.schoolmgt.feature.reportcards.resultStatusBody
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class Phase4RequestBodiesTest {
    @Test
    fun resultOverrideNeedsScoresAndReason() {
        assertFailsWith<IllegalArgumentException> { resultOverrideBody(null, 70.0, null, null, null, "typo") }
        assertFailsWith<IllegalArgumentException> { resultOverrideBody(300.0, 75.0, null, null, null, "  ") }
        val body = resultOverrideBody(300.0, 75.0, 2, " Good ", "", " Fixed entry ")
        assertEquals("75.0", body["averageScore"]!!.jsonPrimitive.content)
        assertEquals("2", body["position"]!!.jsonPrimitive.content)
        assertEquals("Good", body["teacherRemark"]!!.jsonPrimitive.content)
        assertNull(body["principalRemark"])
        assertEquals("Fixed entry", body["reason"]!!.jsonPrimitive.content)
    }

    @Test
    fun resultStatusOnlyAcceptsDraftOrFinalized() {
        assertEquals("FINALIZED", resultStatusBody("FINALIZED")["status"]!!.jsonPrimitive.content)
        assertFailsWith<IllegalArgumentException> { resultStatusBody("PUBLISHED") }
    }

    @Test
    fun scoreOverrideNeedsValidScoreAndReason() {
        assertFailsWith<IllegalArgumentException> { scoreOverrideBody("abc", "reason", null) }
        assertFailsWith<IllegalArgumentException> { scoreOverrideBody("12.5", "", null) }
        val body = scoreOverrideBody("12.5", " Marked wrongly ", " ")
        assertEquals("Marked wrongly", body["reason"]!!.jsonPrimitive.content)
        assertNull(body["remark"])
    }

    @Test
    fun permissionCheckReadsTheBoolean() {
        assertEquals(true, decodePermissionCheck("""{"hasPermission":true}"""))
        assertEquals(false, decodePermissionCheck("""{"allowed":false}"""))
        assertNull(decodePermissionCheck("""[]"""))
    }
}
