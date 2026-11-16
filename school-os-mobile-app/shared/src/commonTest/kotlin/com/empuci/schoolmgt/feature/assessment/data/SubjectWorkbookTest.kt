package com.empuci.schoolmgt.feature.assessment.data

import kotlin.test.Test
import kotlin.test.assertFailsWith

class SubjectWorkbookTest {
    @Test fun acceptsUppercaseExtensionAndExactLimit() {
        validateSubjectWorkbook("CA scores.XLSX", ByteArray(SUBJECT_WORKBOOK_LIMIT))
    }
    @Test fun rejectsOneByteAboveLimit() {
        assertFailsWith<IllegalArgumentException> {
            validateSubjectWorkbook("scores.xlsx", ByteArray(SUBJECT_WORKBOOK_LIMIT + 1))
        }
    }
    @Test fun rejectsLegacyFormatAndDisguisedExtension() {
        for (name in listOf("scores.xls", "scores.xlsx.exe", "scores.csv")) {
            assertFailsWith<IllegalArgumentException> { validateSubjectWorkbook(name, byteArrayOf(1)) }
        }
    }
    @Test fun rejectsEmptyWorkbook() {
        assertFailsWith<IllegalArgumentException> { validateSubjectWorkbook("scores.xlsx", byteArrayOf()) }
    }
}
