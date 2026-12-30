package com.empuci.schoolmgt.feature.gate.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class DismissalTimeWindowDto(
    val dayOfWeek: Int = 1,
    val startTime: String = "14:00",
    val endTime: String = "17:00",
)

@Serializable
data class DismissalPolicyClassDto(
    val classId: String? = null,
    val className: String? = null,
)

@Serializable
data class DismissalPolicyDto(
    val branchId: String? = null,
    val branchName: String? = null,
    val timeZone: String? = null,
    val pickupVerificationRequired: Boolean = true,
    val selfDismissalEnabled: Boolean = false,
    val parentManagementEnabled: Boolean = false,
    val schoolManagementEnabled: Boolean = false,
    val minimumAge: Int? = null,
    val maximumAge: Int? = null,
    val eligibleClassIds: Set<String> = emptySet(),
    val eligibleClasses: List<DismissalPolicyClassDto> = emptyList(),
    val windows: List<DismissalTimeWindowDto> = emptyList(),
)

@Serializable
data class DismissalDecisionDto(
    val source: String? = null,
    val status: String? = null,
    val effectiveStartDate: String? = null,
    val effectiveEndDate: String? = null,
    val windows: List<DismissalTimeWindowDto> = emptyList(),
    val reason: String? = null,
    val decidedAt: String? = null,
)

@Serializable
data class DismissalEvaluationDto(
    val allowed: Boolean = false,
    val code: String? = null,
    val explanation: String? = null,
)

@Serializable
data class DismissalSuspensionDto(
    val id: String? = null,
    val status: String? = null,
    val reason: String? = null,
    val suspendedBy: String? = null,
    val suspendedAt: String? = null,
    val suspendedThrough: String? = null,
    val reinstatedBy: String? = null,
    val reinstatedAt: String? = null,
    val reinstatementReason: String? = null,
)

@Serializable
data class DismissalHistoryDto(
    val id: String? = null,
    val source: String? = null,
    val action: String? = null,
    val actorUserId: String? = null,
    val reason: String? = null,
    val beforeState: JsonObject? = null,
    val afterState: JsonObject? = null,
    val recordedAt: String? = null,
)

@Serializable
data class StudentDismissalStateDto(
    val studentProfileId: String? = null,
    val studentName: String? = null,
    val admissionNumber: String? = null,
    val branchId: String? = null,
    val branchName: String? = null,
    val className: String? = null,
    val classSectionName: String? = null,
    val profilePhotoUrl: String? = null,
    val parentDecision: DismissalDecisionDto? = null,
    val schoolDecision: DismissalDecisionDto? = null,
    val suspension: DismissalSuspensionDto? = null,
    val effectiveDecision: DismissalEvaluationDto? = null,
    val history: List<DismissalHistoryDto> = emptyList(),
)

@Serializable
data class DismissalTimeWindowRequest(
    val dayOfWeek: Int,
    val startTime: String,
    val endTime: String,
)

@Serializable
data class ParentDismissalUpdateRequest(
    val enabled: Boolean,
    val effectiveStartDate: String? = null,
    val effectiveEndDate: String? = null,
    val windows: List<DismissalTimeWindowRequest> = emptyList(),
)

@Serializable
data class GateDismissalPolicyUpdateRequest(
    val selfDismissalEnabled: Boolean,
    val parentManagementEnabled: Boolean,
    val schoolManagementEnabled: Boolean,
    val minimumAge: Int? = null,
    val maximumAge: Int? = null,
    val eligibleClassIds: Set<String> = emptySet(),
    val windows: List<DismissalTimeWindowRequest> = emptyList(),
)

@Serializable
data class SchoolDismissalUpdateRequest(
    val status: String,
    val effectiveStartDate: String? = null,
    val effectiveEndDate: String? = null,
    val windows: List<DismissalTimeWindowRequest> = emptyList(),
    val reason: String,
)

@Serializable
data class StudentDismissalSuspensionRequest(
    val reason: String,
    val suspendedThrough: String? = null,
)

@Serializable
data class StudentDismissalReinstatementRequest(val reason: String)
