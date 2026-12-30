package com.empuci.schoolmgt.feature.attendance.data

import kotlinx.serialization.Serializable

@Serializable
data class AttendanceSectionDto(
    val id: String? = null,
    val name: String? = null,
    val className: String? = null,
    val academicSessionName: String? = null,
    val isActive: Boolean? = null
) {
    val label: String get() = listOfNotNull(className, name)
        .filter { it.isNotBlank() }.joinToString(" - ").ifBlank { "Unnamed section" }
}

@Serializable
data class AttendanceStudentDto(
    val id: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val admissionNumber: String? = null,
    val enrollmentStatus: String? = null
) {
    val label: String get() = listOfNotNull(firstName, lastName)
        .filter { it.isNotBlank() }.joinToString(" ").ifBlank { admissionNumber ?: "Unnamed student" }
}

@Serializable
data class AttendanceEntryRequest(
    val studentProfileId: String,
    val status: String
)

@Serializable
data class AttendanceSubjectBatchRequest(
    val classSectionId: String,
    val subjectId: String,
    val date: String,
    val records: List<AttendanceEntryRequest>
)

@Serializable
data class AttendanceDailyBatchRequest(
    val classSectionId: String,
    val date: String,
    val records: List<AttendanceEntryRequest>
)

@Serializable
data class AttendanceStudentCardScanRequest(
    val token: String,
    val classSectionId: String,
    val subjectId: String? = null,
)

@Serializable
data class AttendanceStudentCardScanResponse(
    val studentProfileId: String,
)
