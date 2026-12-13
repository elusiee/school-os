package com.empuci.schoolmgt.feature.parents.data

import kotlinx.serialization.Serializable

@Serializable
data class ParentChoiceDto(
    val id: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val isActive: Boolean? = null
) {
    val displayName: String get() = listOfNotNull(firstName, lastName)
        .joinToString(" ").ifBlank { email ?: "Unnamed parent" }
}

@Serializable
data class ParentStudentChoiceDto(
    val id: String? = null,
    val admissionNumber: String? = null,
    val firstName: String? = null,
    val lastName: String? = null
) {
    val displayName: String get() = listOfNotNull(firstName, lastName)
        .joinToString(" ").ifBlank { admissionNumber ?: "Unnamed student" }
}

@Serializable
data class LinkedChildDto(
    val studentProfileId: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val admissionNumber: String? = null,
    val branchId: String? = null,
    val branchName: String? = null,
    val classSectionName: String? = null,
    val relationship: String? = null,
    val isPrimaryContact: Boolean? = null
) {
    val displayName: String get() = listOfNotNull(firstName, lastName)
        .joinToString(" ").ifBlank { admissionNumber ?: "Unnamed child" }
}

@Serializable
data class ParentChildSummaryDto(
    val studentProfileId: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val admissionNumber: String? = null,
    val branchId: String? = null,
    val branchName: String? = null,
    val classSectionName: String? = null,
    val relationship: String? = null,
    val isPrimaryContact: Boolean? = null,
    val classTeacherName: String? = null,
    val classTeacherPhone: String? = null,
    val reportStatus: String? = null,
    val reportTermName: String? = null,
    val reportSessionName: String? = null,
    val reportPosition: Int? = null,
    val reportAverageScore: Double? = null,
    val reportGradeLabel: String? = null,
    val reportTopSubjectName: String? = null,
    val reportTopSubjectScore: Double? = null,
    val reportTeacherRemark: String? = null,
    val attendanceFrom: String? = null,
    val attendanceTo: String? = null,
    val presentCount: Long? = null,
    val absentCount: Long? = null,
    val lateCount: Long? = null,
    val excusedCount: Long? = null,
    val attendanceRatePercentage: Double? = null,
    val feeStatus: String? = null,
    val feeTermName: String? = null,
    val feeBillCount: Long? = null,
    val feeTotalAmount: Double? = null,
    val feeAmountPaid: Double? = null,
    val feeBalanceDue: Double? = null,
    val reportAccessRestricted: Boolean? = null,
    val reportRestrictionReason: String? = null,
) {
    val displayName: String get() = listOfNotNull(firstName, lastName).joinToString(" ").ifBlank { admissionNumber ?: "Unnamed child" }
}

@Serializable
data class ParentStudentMapRequest(
    val parentUserId: String,
    val studentProfileId: String,
    val relationship: String,
    val isPrimaryContact: Boolean
)

data class ChoicePage<T>(val records: List<T>, val hasMore: Boolean)
