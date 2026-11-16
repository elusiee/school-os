package com.empuci.schoolmgt.feature.assessment.presentation

import com.empuci.schoolmgt.feature.assessment.data.GradingTemplate

data class SubjectExcelState(
    val busy: Boolean = false,
    val uploading: Boolean = false,
    val sent: Long = 0,
    val total: Long? = null,
    val template: GradingTemplate? = null,
    val fileName: String? = null,
    val bytes: ByteArray? = null,
    val report: String? = null,
    val error: String? = null,
    val uncertain: Boolean = false
)
