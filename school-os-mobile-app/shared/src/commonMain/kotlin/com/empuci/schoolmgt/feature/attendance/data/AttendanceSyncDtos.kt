package com.empuci.schoolmgt.feature.attendance.data

import kotlinx.serialization.Serializable

@Serializable
data class AttendanceSyncRequest(
    val operationId: String,
    val classSectionId: String,
    val studentProfileId: String,
    val date: String,
    val subjectId: String? = null,
    val status: String,
    val expectedRevision: Long? = null
)

@Serializable
data class AttendanceSyncReceipt(
    val operationId: String,
    val recordId: String,
    val revision: Long,
    val status: String,
    val outcome: String
)
