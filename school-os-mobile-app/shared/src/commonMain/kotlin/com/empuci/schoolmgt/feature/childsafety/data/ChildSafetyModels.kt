package com.empuci.schoolmgt.feature.childsafety.data

import kotlinx.serialization.Serializable
import com.empuci.schoolmgt.feature.gate.data.DismissalDecisionDto
import com.empuci.schoolmgt.feature.gate.data.DismissalEvaluationDto
import com.empuci.schoolmgt.feature.gate.data.DismissalHistoryDto
import com.empuci.schoolmgt.feature.gate.data.DismissalPolicyDto
import com.empuci.schoolmgt.feature.gate.data.DismissalSuspensionDto

@Serializable
data class ChildSummaryDto(
    val studentProfileId: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val admissionNumber: String? = null,
    val branchId: String? = null,
    val branchName: String? = null,
    val classSectionName: String? = null,
    val relationship: String? = null
) {
    val fullName: String get() = listOfNotNull(firstName, lastName).joinToString(" ").ifBlank { admissionNumber ?: "Student" }
    val displayLabel: String get() = listOfNotNull(fullName, branchName).joinToString(" · ")
}

@Serializable
data class ParentGateSummaryDto(
    val studentProfileId: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val admissionNumber: String? = null,
    val classSectionName: String? = null,
    val branchName: String? = null,
    val presenceStatus: String? = null,
    val arrivalAt: String? = null,
    val departureAt: String? = null,
    val arrivalClassification: String? = null,
    val lastMovementAt: String? = null,
    val branchTimezone: String? = null,
    val photoUrl: String? = null
) {
    val fullName: String get() = listOfNotNull(firstName, lastName).joinToString(" ").ifBlank { admissionNumber ?: "Student" }
}

@Serializable
data class ParentGateTimelineItemDto(
    val id: String? = null,
    val eventType: String? = null,
    val eventTime: String? = null,
    val status: String? = null,
    val classification: String? = null,
    val collectorName: String? = null,
    val collectorRelationship: String? = null
)

@Serializable
data class ParentGateAuthorizationDto(
    val authorizationId: String? = null,
    val studentProfileId: String? = null,
    val authorizationType: String? = null,
    val collectorName: String? = null,
    val collectorRelationship: String? = null,
    val collectorPhone: String? = null,
    val status: String? = null,
    val validFrom: String? = null,
    val expiresAt: String? = null,
    val createdAt: String? = null,
    val cancelledAt: String? = null
)

@Serializable
data class PickupAuthorizationDto(
    val authorizationId: String? = null,
    val studentProfileId: String? = null,
    val parentUserId: String? = null,
    val authorizationType: String? = null,
    val collectorName: String? = null,
    val collectorRelationship: String? = null,
    val collectorPhone: String? = null,
    val status: String? = null,
    val validFrom: String? = null,
    val expiresAt: String? = null,
    val createdAt: String? = null,
    val credentialCode: String? = null,
    val credentialSecret: String? = null,
    val authorizedCollectorId: String? = null
) {
    /** One-time QR payload shown to the gate scanner. Keep the secret out of screenshots/logs. */
    val qrPayload: String get() = credentialCode?.let { code -> credentialSecret?.let { secret -> "PICKUP:$code:$secret" } } ?: ""
}

@Serializable
data class PickupAuthorizeRequest(
    val studentProfileId: String,
    val authorizationType: String,
    val collectorName: String? = null,
    val collectorRelationship: String? = null,
    val collectorPhone: String? = null,
    val validDays: Int = 30
)

@Serializable
data class PickupCancelRequest(val reason: String? = null)

@Serializable
data class ParentPickupPreferenceRequest(
    val operationId: String? = null,
    val enabled: Boolean,
    val studentIds: List<String>,
    val reason: String,
    val effectiveStartDate: String? = null,
    val effectiveEndDate: String? = null,
    val expression: Map<String, kotlinx.serialization.json.JsonElement>,
)

@Serializable
data class ParentPickupPreferencesDto(
    val children: List<ParentPickupPreferenceChildDto> = emptyList(),
)

@Serializable
data class ParentPickupPreferenceChildDto(
    val studentProfileId: String,
    val pickupRequired: Boolean = false,
    val canManage: Boolean = false,
    val rules: List<ParentPickupPreferenceRuleDto> = emptyList(),
    val effectivePickupRequired: Boolean = false,
    val policyEvaluationAvailable: Boolean = false,
    val ordinaryReleaseBlocked: Boolean = false,
    val policyExplanation: String = "",
    val schoolRestrictionReason: String? = null,
)

@Serializable
data class ParentPickupPreferenceRuleDto(
    val ruleId: String? = null,
    val reason: String? = null,
    val effectiveStartDate: String? = null,
    val effectiveEndDate: String? = null,
    val expression: Map<String, kotlinx.serialization.json.JsonElement> = emptyMap(),
)

@Serializable
data class ParentDismissalStateDto(
    val studentProfileId: String? = null,
    val studentName: String? = null,
    val className: String? = null,
    val branchPolicy: DismissalPolicyDto? = null,
    val parentDecision: DismissalDecisionDto? = null,
    val schoolDecision: DismissalDecisionDto? = null,
    val suspension: DismissalSuspensionDto? = null,
    val effectiveDecision: DismissalEvaluationDto? = null,
    val history: List<DismissalHistoryDto> = emptyList(),
)

/** A newly created authorization is displayed once; the secret is never returned again. */
data class IssuedPickupCredential(val authorization: PickupAuthorizationDto)
