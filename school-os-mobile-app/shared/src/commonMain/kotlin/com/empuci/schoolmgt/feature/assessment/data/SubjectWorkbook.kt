package com.empuci.schoolmgt.feature.assessment.data

const val SUBJECT_WORKBOOK_LIMIT = 10 * 1024 * 1024
fun validateSubjectWorkbook(name: String, bytes: ByteArray) {
    require(name.endsWith(".xlsx", ignoreCase = true)) { "Choose an .xlsx file. Older .xls files are not supported." }
    require(bytes.isNotEmpty()) { "The selected file is empty." }
    require(bytes.size <= SUBJECT_WORKBOOK_LIMIT) { "That file is too large. Maximum size is 10 MB." }
}
