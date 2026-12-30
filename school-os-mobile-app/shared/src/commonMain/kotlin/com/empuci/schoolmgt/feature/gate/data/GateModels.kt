package com.empuci.schoolmgt.feature.gate.data

import kotlinx.serialization.Serializable

// Requests -----------------------------------------------------------------

@Serializable
data class GateMovementRequest(
    val studentProfileId: String,
    val gateLocationId: String? = null,
    val method: String = "MANUAL",
    val notes: String? = null
)

@Serializable
data class GateDismissalPreviewRequest(val token: String)

@Serializable
data class GateDismissalConfirmRequest(
    val token: String,
    val gateLocationId: String? = null,
    val notes: String? = null
)

@Serializable
data class GateSettingsUpdateRequest(
    val arrivalStartTime: String? = null,
    val expectedArrivalTime: String? = null,
    val gracePeriodMinutes: Int? = null,
    val dismissalTime: String? = null,
    val earlyDepartureMinutes: Int? = null,
    val pickupVerificationRequired: Boolean? = null,
    val pickupCredentialTtlMinutes: Int? = null,
    val collectorVerificationRequired: Boolean? = null,
    val parentNotificationsEnabled: Boolean? = null,
    val exceptionalReleasePolicy: String? = null,
    val schoolDayStartTime: String? = null,
    val schoolDayEndTime: String? = null,
    val isActive: Boolean? = null
)

@Serializable
data class StudentPickupRequirementRequest(
    val required: Boolean,
    val reason: String,
    val effectiveStartDate: String? = null,
    val effectiveEndDate: String? = null,
)

@Serializable
data class PickupVerifyRequest(val credentialId: String, val secret: String)

@Serializable
data class PickupReleaseRequest(
    val credentialId: String,
    val secret: String,
    val releaseMethod: String,
    val collectorId: String,
    val collectorName: String? = null,
    val collectorVerificationMethod: String? = null,
    val notes: String? = null
)

@Serializable
data class PickupExceptionalReleaseRequest(
    val authorizationId: String,
    val collectorId: String,
    val collectorName: String,
    val collectorVerificationMethod: String,
    val reason: String
)

@Serializable
data class StudentIdCardScanRequest(val token: String)

@Serializable
data class StudentIdCardConfigRequest(
    val layout: String,
    val primaryColor: String,
    val accentColor: String,
    val showBranch: Boolean,
    val showClass: Boolean,
    val returnInstructions: String? = null
)

// Responses ----------------------------------------------------------------

@Serializable
data class GateEventDto(
    val id: String? = null,
    val studentProfileId: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val admissionNumber: String? = null,
    val eventType: String? = null,
    val eventTime: String? = null,
    val recordedAt: String? = null,
    val gateLocationId: String? = null,
    val recordedByUserId: String? = null,
    val method: String? = null,
    val classification: String? = null
)

@Serializable
data class GateCampusEntryDto(
    val studentProfileId: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val admissionNumber: String? = null,
    val eventType: String? = null,
    val eventTime: String? = null,
    val classification: String? = null,
    val presenceStatus: String? = null,
    val photoUrl: String? = null,
    val classSectionName: String? = null
) {
    val fullName: String get() = listOfNotNull(firstName, lastName).joinToString(" ").ifBlank { admissionNumber ?: "Student" }
}

@Serializable
data class GateActivityDto(
    val id: String? = null,
    val studentProfileId: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val admissionNumber: String? = null,
    val eventType: String? = null,
    val eventTime: String? = null,
    val recordedAt: String? = null,
    val method: String? = null,
    val classification: String? = null,
    val classSectionName: String? = null
) {
    val fullName: String get() = listOfNotNull(firstName, lastName).joinToString(" ").ifBlank { admissionNumber ?: "Student" }
}

@Serializable
data class PageInfoDto(
    val size: Int = 0,
    val number: Int = 0,
    val totalElements: Long = 0,
    val totalPages: Int = 0
)

@Serializable
data class GateActivityPageDto(val content: List<GateActivityDto> = emptyList(), val page: PageInfoDto = PageInfoDto())

@Serializable
data class GateDashboardDto(
    val eligibleStudents: Long = 0,
    val arrived: Long = 0,
    val notYetArrived: Long = 0,
    val lateArrivals: Long = 0,
    val currentlyOnCampus: Long = 0,
    val departed: Long = 0,
    val earlyDepartures: Long = 0,
    val pickupActivity: Long = 0,
    val exceptionalReleases: Long = 0,
    val currentlyOnCampusStudents: List<GateCampusEntryDto> = emptyList()
)

@Serializable
data class GateReconciliationItemDto(
    val studentProfileId: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val admissionNumber: String? = null,
    val classSectionName: String? = null,
    val lastArrivalAt: String? = null,
    val gateLocationId: String? = null
) {
    val fullName: String get() = listOfNotNull(firstName, lastName).joinToString(" ").ifBlank { admissionNumber ?: "Student" }
}

@Serializable
data class GateReconciliationPageDto(
    val content: List<GateReconciliationItemDto> = emptyList(),
    val page: PageInfoDto = PageInfoDto()
)

@Serializable
data class PickupReportRowDto(
    val releaseId: String? = null,
    val studentProfileId: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val admissionNumber: String? = null,
    val classSectionName: String? = null,
    val releaseType: String? = null,
    val status: String? = null,
    val collectorName: String? = null,
    val collectorRelationship: String? = null,
    val collectorVerificationMethod: String? = null,
    val releaseMethod: String? = null,
    val releaseTime: String? = null
) {
    val fullName: String get() = listOfNotNull(firstName, lastName).joinToString(" ").ifBlank { admissionNumber ?: "Student" }
}

@Serializable
data class GatePickupReportPageDto(val content: List<PickupReportRowDto> = emptyList(), val page: PageInfoDto = PageInfoDto())

@Serializable
data class GateSettingsDto(
    val id: String? = null,
    val branchId: String? = null,
    val arrivalStartTime: String? = null,
    val expectedArrivalTime: String? = null,
    val gracePeriodMinutes: Int? = null,
    val dismissalTime: String? = null,
    val earlyDepartureMinutes: Int? = null,
    val pickupVerificationRequired: Boolean? = null,
    val pickupCredentialTtlMinutes: Int? = null,
    val collectorVerificationRequired: Boolean? = null,
    val parentNotificationsEnabled: Boolean? = null,
    val exceptionalReleasePolicy: String? = null,
    val schoolDayStartTime: String? = null,
    val schoolDayEndTime: String? = null,
    val isActive: Boolean? = null
)

@Serializable
data class PickupCredentialDto(
    val credentialId: String? = null,
    val credentialType: String? = null,
    val status: String? = null,
    val expiresAt: String? = null,
    val usedAt: String? = null,
    val attempts: Int? = null,
    val studentProfileId: String? = null,
    val studentName: String? = null,
    val admissionNumber: String? = null,
    val profilePhotoUrl: String? = null,
    val collectorName: String? = null,
    val collectorRelationship: String? = null,
    val classSectionName: String? = null,
    val authorizationId: String? = null,
    val authorizedCollectorId: String? = null
)

@Serializable
data class StudentPickupRequirementDto(
    val required: Boolean = false,
    val ruleId: String? = null,
    val effectiveStartDate: String? = null,
    val effectiveEndDate: String? = null,
    val reason: String? = null,
    val effectivePickupRequired: Boolean = false,
    val policyEvaluationAvailable: Boolean = false,
    val ordinaryReleaseBlocked: Boolean = false,
    val policyExplanation: String? = null,
)

@Serializable
data class GateDismissalDecisionDto(
    val allowed: Boolean = false,
    val code: String? = null,
    val explanation: String? = null
)

@Serializable
data class GateDismissalPreviewDto(
    val qrType: String? = null,
    val studentProfileId: String? = null,
    val studentName: String? = null,
    val admissionNumber: String? = null,
    val branchId: String? = null,
    val branchName: String? = null,
    val className: String? = null,
    val classSectionName: String? = null,
    val profilePhotoUrl: String? = null,
    val cardVersion: Int? = null,
    val currentlyOnCampus: Boolean = false,
    val decision: GateDismissalDecisionDto = GateDismissalDecisionDto()
)

@Serializable
data class PickupReleaseDto(
    val releaseId: String? = null,
    val gateEventId: String? = null,
    val authorizationId: String? = null,
    val status: String? = null,
    val releaseMethod: String? = null,
    val releaseTime: String? = null
)

@Serializable
data class StudentIdCardConfigDto(
    val layout: String? = null,
    val primaryColor: String? = null,
    val accentColor: String? = null,
    val showBranch: Boolean = false,
    val showClass: Boolean = false,
    val returnInstructions: String? = null
)

@Serializable
data class StudentIdCardIssueDto(
    val studentProfileId: String? = null,
    val token: String? = null,
    val cardVersion: Int = 0,
    val issuedAt: String? = null,
    val studentName: String? = null,
    val admissionNumber: String? = null,
    val branchName: String? = null,
    val classSectionName: String? = null,
    val profilePhotoUrl: String? = null,
    val schoolName: String? = null,
    val schoolAddress: String? = null,
    val schoolPhone: String? = null,
    val schoolEmail: String? = null,
    val schoolLogoAssetId: String? = null,
    val classTeacherName: String? = null,
    val teacherSignatureMode: String? = null,
    val teacherSignatureAssetId: String? = null,
    val headTeacherName: String? = null,
    val headTeacherTitle: String? = null,
    val headTeacherSignatureMode: String? = null,
    val headTeacherSignatureAssetId: String? = null,
    val schoolStampAssetId: String? = null,
    val config: StudentIdCardConfigDto? = null
) {
    val qrPayload: String get() = token?.let { "SCHOOL-OS-ID:$it" } ?: ""
}

@Serializable
data class StudentIdCardStatusDto(
    val active: Boolean = false,
    val cardVersion: Int? = null,
    val issuedAt: String? = null
)

@Serializable
data class StudentIdCardScanDto(
    val studentProfileId: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val admissionNumber: String? = null,
    val branchName: String? = null,
    val classSectionName: String? = null,
    val profilePhotoUrl: String? = null,
    val currentlyOnCampus: Boolean = false,
    val pickupVerificationRequired: Boolean = false
) {
    val fullName: String get() = listOfNotNull(firstName, lastName).joinToString(" ").ifBlank { admissionNumber ?: "Student" }
}

@Serializable
data class RevokedDto(val revoked: Boolean = false)

/** Payloads accepted by the shared gate scanner, never credentials for staff access. */
internal fun normalizeScannedValue(raw: String): String = raw.trim().removePrefix("SCHOOL-OS-ID:")

internal fun isPickupQr(raw: String): Boolean {
    val parts = raw.trim().split(":")
    return parts.size == 3 && parts[0] == "PICKUP" && parts[1].isNotBlank() && parts[2].isNotBlank()
}

internal sealed interface GateQrPayload {
    data class StudentCard(val token: String) : GateQrPayload
    data class LegacyStudentLookup(val studentId: String) : GateQrPayload
    data class PickupCredential(val code: String, val secret: String) : GateQrPayload
    object Invalid : GateQrPayload
}

internal enum class GateQrContext { MOVEMENT, PICKUP }

internal fun dispatchGateQr(raw: String, context: GateQrContext): GateQrPayload {
    val value = raw.trim()
    val parts = value.split(":")
    if (parts.size == 3 && parts[0] == "PICKUP" && parts[1].isNotBlank() && parts[2].isNotBlank()) {
        return GateQrPayload.PickupCredential(parts[1], parts[2])
    }
    if (context == GateQrContext.MOVEMENT && value.startsWith("GATE:")) {
        val studentId = value.removePrefix("GATE:")
        val uuid = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
        return if (uuid.matches(studentId)) GateQrPayload.LegacyStudentLookup(studentId) else GateQrPayload.Invalid
    }

    val token = when {
        value.startsWith("SCHOOL-OS-ID:") -> value.removePrefix("SCHOOL-OS-ID:")
        !value.contains(":") -> value
        else -> return GateQrPayload.Invalid
    }
    return if (
        context == GateQrContext.MOVEMENT &&
        token.length in 40..64 &&
        token.all { it.isLetterOrDigit() || it == '-' || it == '_' }
    ) GateQrPayload.StudentCard(token) else GateQrPayload.Invalid
}
