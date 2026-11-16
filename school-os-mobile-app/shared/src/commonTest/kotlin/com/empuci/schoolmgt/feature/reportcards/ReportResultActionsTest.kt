package com.empuci.schoolmgt.feature.reportcards

import kotlin.test.*
import kotlinx.serialization.json.*

class ReportResultActionsTest {
    private val section = "70000000-0000-4000-8000-000000000001"
    private val term = "60000000-0000-4000-8000-000000000002"
    @Test fun generationHasExactDocumentedKeys() {
        val body = generationPayload(section, term)
        assertEquals(setOf("classSectionId", "termId"), body.keys)
        assertEquals(section, body["classSectionId"]?.jsonPrimitive?.content)
        assertEquals(term, body["termId"]?.jsonPrimitive?.content)
    }
    @Test fun finalizeUsesQuotedSectionUuidRatherThanObjectOrTerm() {
        assertEquals("\"$section\"", finalizationPayload(section).toString())
        assertNotEquals("\"$term\"", finalizationPayload(section).toString())
    }
    @Test fun malformedIdsAreRejectedBeforeNetworkWrites() {
        assertFailsWith<IllegalArgumentException> { generationPayload("bad", term) }
        assertFailsWith<IllegalArgumentException> { generationPayload(section, "bad") }
        assertFailsWith<IllegalArgumentException> { finalizationPayload("bad") }
    }
    @Test fun finalizationRequiresCurrentSessionAndActiveTerm() {
        assertTrue(canFinalizeSelection(true, "ACTIVE"))
        for (current in listOf(false, null)) assertFalse(canFinalizeSelection(current, "ACTIVE"))
        for (status in listOf("CLOSED", "LOCKED", "COMPLETED", "PLANNED", null)) {
            assertFalse(canFinalizeSelection(true, status))
        }
    }
}
