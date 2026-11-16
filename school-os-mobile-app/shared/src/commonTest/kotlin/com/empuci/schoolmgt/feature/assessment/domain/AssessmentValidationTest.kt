package com.empuci.schoolmgt.feature.assessment.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AssessmentValidationTest {
    @Test fun exactTotal100() {
        val result = validateAssessmentItems(listOf(
            EditableAssessment("CA 1", "10", "10"),
            EditableAssessment("CA 2", "10", "10"),
            EditableAssessment("Exam", "80", "80")
        ))
        assertNull(result.error)
        assertEquals(10000, result.weightHundredths)
        assertEquals(3, result.items.size)
    }

    @Test fun exactDecimalTotal() {
        val result = validateAssessmentItems(listOf(
            EditableAssessment("A", "33.33", "50"),
            EditableAssessment("B", "33.33", "50"),
            EditableAssessment("C", "33.34", "50")
        ))
        assertNull(result.error)
    }

    @Test fun rejectsIncorrectSum() = assertNotNull(validateAssessmentItems(
        listOf(EditableAssessment("Exam", "60", "60"))
    ).error).let { }

    @Test fun rejectsNegativeAndTooManyDecimals() {
        assertNull(parseHundredths("-2"))
        assertNull(parseHundredths("2.345"))
        assertEquals(200, parseHundredths("2"))
    }

    @Test fun rejectsZeroMaximum() = assertNotNull(validateAssessmentItems(
        listOf(EditableAssessment("Exam", "100", "0"))
    ).error).let { }
}
