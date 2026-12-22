package com.empuci.schoolmgt.feature.careers.data

import kotlinx.serialization.Serializable

/** Careers endpoints return { items, page, size, totalItems, totalPages } instead of Spring Page. */
@Serializable
data class CareersPage<T>(
    val items: List<T> = emptyList(),
    val page: Int = 0,
    val size: Int = 20,
    val totalItems: Long = 0,
    val totalPages: Int = 0
) {
    val hasMore: Boolean get() = page + 1 < totalPages
}

// 1. Vacancies -------------------------------------------------------------

@Serializable
data class CareerVacancyDto(
    val id: String,
    val organizationId: String? = null,
    val schoolName: String? = null,
    val schoolSlug: String? = null,
    val branchId: String? = null,
    val branchName: String? = null,
    val title: String,
    val department: String? = null,
    val jobCategory: String? = null,
    val employmentType: String? = null,
    val workMode: String? = null,
    val location: String? = null,
    val summary: String? = null,
    val description: String? = null,
    val requirements: String? = null,
    val responsibilities: String? = null,
    val status: String = "DRAFT",
    val publishedAt: String? = null,
    val closesAt: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null
)

@Serializable
data class CareerVacancyRequest(
    val title: String,
    val department: String? = null,
    val jobCategory: String? = null,
    val employmentType: String,
    val workMode: String? = null,
    val location: String? = null,
    val summary: String? = null,
    val description: String,
    val requirements: String? = null,
    val responsibilities: String? = null,
    val branchId: String? = null,
    val closesAt: String? = null
)

// 2. Applications ----------------------------------------------------------

@Serializable
data class CareerApplicationSummaryDto(
    val id: String,
    val vacancyId: String? = null,
    val vacancyTitle: String? = null,
    val candidateId: String? = null,
    val candidateName: String? = null,
    val candidateEmail: String? = null,
    val status: String = "SUBMITTED",
    val submittedAt: String? = null,
    val updatedAt: String? = null
)

@Serializable
data class CareerApplicationDocumentDto(
    val id: String,
    val documentType: String? = null,
    val originalFileName: String? = null,
    val contentType: String? = null,
    val fileSizeBytes: Long? = null,
    val uploadedAt: String? = null
)

@Serializable
data class CareerStatusHistoryDto(
    val id: String? = null,
    val fromStatus: String? = null,
    val toStatus: String? = null,
    val changedBy: String? = null,
    val note: String? = null,
    val changedAt: String? = null
)

@Serializable
data class CareerApplicationDetailDto(
    val id: String,
    val vacancyId: String? = null,
    val vacancyTitle: String? = null,
    val candidateId: String? = null,
    val candidateFirstName: String? = null,
    val candidateLastName: String? = null,
    val candidateEmail: String? = null,
    val candidatePhone: String? = null,
    val status: String = "SUBMITTED",
    val coverLetter: String? = null,
    val phoneSnapshot: String? = null,
    val submittedAt: String? = null,
    val withdrawnAt: String? = null,
    val updatedAt: String? = null,
    val documents: List<CareerApplicationDocumentDto> = emptyList(),
    val statusHistory: List<CareerStatusHistoryDto> = emptyList()
) {
    val fullName: String
        get() = listOfNotNull(candidateFirstName, candidateLastName).joinToString(" ").ifBlank { candidateEmail ?: "Candidate" }
}

@Serializable
data class CareerApplicationStatusRequest(val status: String, val note: String? = null)

@Serializable
data class CareerApplicationNoteRequest(val note: String)

@Serializable
data class CareerApplicationNoteDto(
    val id: String,
    val authorId: String? = null,
    val note: String,
    val createdAt: String? = null
)

@Serializable
data class CareerApplicationReviewRequest(val recommendation: String? = null, val feedback: String)

@Serializable
data class CareerApplicationReviewDto(
    val id: String,
    val reviewerId: String? = null,
    val recommendation: String? = null,
    val feedback: String,
    val createdAt: String? = null
)

// 3. Interviews ------------------------------------------------------------

@Serializable
data class CareerInterviewDto(
    val id: String,
    val applicationId: String? = null,
    val applicationCandidateName: String? = null,
    val vacancyTitle: String? = null,
    val mode: String = "ONLINE",
    val status: String = "SCHEDULED",
    val scheduledStartAt: String? = null,
    val scheduledEndAt: String? = null,
    val timezone: String? = null,
    val location: String? = null,
    val meetingUrl: String? = null,
    val meetingDetails: String? = null,
    val instructionsForCandidate: String? = null,
    val internalNotes: String? = null,
    val cancelledAt: String? = null,
    val cancellationMessageForCandidate: String? = null,
    val completedAt: String? = null,
    val attendanceOutcome: String? = null,
    val candidateConfirmedAt: String? = null,
    val reminderSentAt: String? = null,
    val interviewerUserIds: List<String> = emptyList(),
    val history: List<CareerStatusHistoryDto> = emptyList()
)

@Serializable
data class CareerInterviewCreateRequest(
    val mode: String,
    val scheduledStartAt: String,
    val scheduledEndAt: String,
    val timezone: String = "Africa/Lagos",
    val location: String? = null,
    val meetingUrl: String? = null,
    val meetingDetails: String? = null,
    val instructionsForCandidate: String? = null,
    val internalNotes: String? = null,
    val interviewerUserIds: List<String> = emptyList()
)

@Serializable
data class CareerInterviewRescheduleRequest(
    val mode: String,
    val scheduledStartAt: String,
    val scheduledEndAt: String,
    val timezone: String = "Africa/Lagos",
    val location: String? = null,
    val meetingUrl: String? = null,
    val meetingDetails: String? = null,
    val instructionsForCandidate: String? = null,
    val internalNotes: String? = null,
    val interviewerUserIds: List<String> = emptyList(),
    val note: String? = null
)

@Serializable
data class CareerInterviewCancelRequest(
    val internalReason: String? = null,
    val messageForCandidate: String? = null
)

@Serializable
data class CareerInterviewCompleteRequest(
    val outcome: String,
    val note: String? = null
)

// 4. Evaluations -----------------------------------------------------------

@Serializable
data class CareerEvaluationCriterionDto(
    val id: String? = null,
    val label: String,
    val description: String? = null,
    val displayOrder: Int = 0,
    val required: Boolean = true,
    val weight: Double? = null
)

@Serializable
data class CareerEvaluationTemplateVersionDto(
    val id: String,
    val templateId: String? = null,
    val versionNumber: Int = 1,
    val status: String? = null,
    val scoringScaleMin: Int = 1,
    val scoringScaleMax: Int = 5,
    val lockedAt: String? = null,
    val criteria: List<CareerEvaluationCriterionDto> = emptyList()
)

@Serializable
data class CareerEvaluationTemplateDto(
    val id: String,
    val name: String,
    val description: String? = null,
    val status: String? = null,
    val branchId: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val versions: List<CareerEvaluationTemplateVersionDto> = emptyList()
)

@Serializable
data class CareerEvaluationTemplateCreateRequest(val name: String, val description: String? = null)

@Serializable
data class CareerEvaluationCriterionRequest(
    val label: String,
    val description: String? = null,
    val required: Boolean = true,
    val weight: Double? = null
)

@Serializable
data class CareerEvaluationTemplateVersionRequest(
    val scoringScaleMin: Int,
    val scoringScaleMax: Int,
    val criteria: List<CareerEvaluationCriterionRequest>
)

@Serializable
data class CareerEvaluationAssignmentRequest(val templateVersionId: String)

@Serializable
data class CareerEvaluationScoreDto(
    val criterionId: String,
    val criterionLabel: String? = null,
    val displayOrder: Int = 0,
    val score: Double? = null,
    val comment: String? = null,
    val required: Boolean = true,
    val weight: Double? = null
)

@Serializable
data class CareerEvaluationDto(
    val id: String? = null,
    val interviewId: String? = null,
    val assessorUserId: String? = null,
    val status: String? = null,
    val overallComment: String? = null,
    val overallScoreComputed: Double? = null,
    val overallScoreMethod: String? = null,
    val submittedAt: String? = null,
    val templateVersionId: String? = null,
    val scores: List<CareerEvaluationScoreDto> = emptyList()
)

@Serializable
data class CareerEvaluationSummaryDto(
    val interviewId: String? = null,
    val assignedCount: Int = 0,
    val submittedCount: Int = 0,
    val submittedEvaluations: List<CareerEvaluationDto> = emptyList(),
    val myEvaluation: CareerEvaluationDto? = null
)

@Serializable
data class CareerEvaluationScoreRequest(
    val criterionId: String,
    val score: Double,
    val comment: String? = null
)

@Serializable
data class CareerEvaluationDraftRequest(val scores: List<CareerEvaluationScoreRequest>)

@Serializable
data class CareerEvaluationSubmitRequest(val overallComment: String)

// 5. Offers ----------------------------------------------------------------

@Serializable
data class CareerOfferDto(
    val id: String,
    val applicationId: String? = null,
    val vacancyId: String? = null,
    val vacancyTitle: String? = null,
    val status: String = "DRAFT",
    val roleTitleSnapshot: String? = null,
    val employmentType: String? = null,
    val compensationAmount: Double? = null,
    val currency: String? = null,
    val paymentFrequency: String? = null,
    val proposedStartDate: String? = null,
    val expiryDate: String? = null,
    val candidateTerms: String? = null,
    val internalNotes: String? = null,
    val sentAt: String? = null,
    val respondedAt: String? = null,
    val acceptedAt: String? = null,
    val declinedAt: String? = null,
    val revokedAt: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null
)

@Serializable
data class CareerOfferRequest(
    val roleTitleSnapshot: String,
    val employmentType: String,
    val compensationAmount: Double,
    val currency: String,
    val paymentFrequency: String,
    val proposedStartDate: String,
    val expiryDate: String,
    val candidateTerms: String,
    val internalNotes: String? = null
)

@Serializable
data class CareerOfferRevokeRequest(val note: String? = null)

@Serializable
data class CareerOfferHistoryDto(
    val id: String? = null,
    val fromStatus: String? = null,
    val toStatus: String? = null,
    val changedByUserId: String? = null,
    val note: String? = null,
    val changedAt: String? = null
)

// 6. Onboarding (handoffs/items/evidence decoded safely from raw JSON) ----

data class CareerOnboardingHandoffSummary(
    val id: String,
    val roleTitle: String,
    val status: String,
    val employmentType: String? = null,
    val proposedStartDate: String? = null,
    val candidateName: String? = null,
    val approvalNotes: String? = null,
    val cancelledReason: String? = null
)

data class CareerOnboardingItemSummary(
    val id: String,
    val title: String,
    val description: String? = null,
    val required: Boolean = true,
    val status: String = "PENDING",
    val categoryName: String? = null,
    val waiveReason: String? = null
)

data class CareerOnboardingEvidenceSummary(
    val id: String,
    val fileName: String,
    val contentType: String? = null,
    val sizeBytes: Long? = null,
    val verifiedAt: String? = null,
    val verificationNote: String? = null,
    val supersededAt: String? = null
)

data class CareerOnboardingDetail(
    val handoff: CareerOnboardingHandoffSummary,
    val items: List<CareerOnboardingItemSummary> = emptyList()
)

@Serializable
data class OnboardingTemplateDto(
    val id: String,
    val organizationId: String? = null,
    val name: String,
    val archived: Boolean = false,
    val createdAt: String? = null,
    val updatedAt: String? = null
)

@Serializable
data class OnboardingTemplateRequest(val name: String, val archived: Boolean = false)

@Serializable
data class OnboardingTemplateVersionDto(
    val id: String,
    val versionNumber: Int = 1,
    val status: String? = null,
    val createdAt: String? = null,
    val publishedAt: String? = null
)

@Serializable
data class OnboardingTemplateCategoryDto(val id: String, val name: String, val sortOrder: Int = 0)

@Serializable
data class OnboardingTemplateItemDto(
    val id: String,
    val title: String,
    val description: String? = null,
    val required: Boolean = true,
    val sortOrder: Int = 0,
    val archived: Boolean = false
)

@Serializable
data class OnboardingCategoryWithItemsDto(
    val category: OnboardingTemplateCategoryDto,
    val items: List<OnboardingTemplateItemDto> = emptyList()
)

@Serializable
data class OnboardingTemplateVersionDetailDto(
    val version: OnboardingTemplateVersionDto,
    val categories: List<OnboardingCategoryWithItemsDto> = emptyList()
)

@Serializable
data class OnboardingCategoryRequest(val name: String, val sortOrder: Int = 0)

@Serializable
data class OnboardingItemRequest(
    val title: String,
    val description: String? = null,
    val required: Boolean = true,
    val sortOrder: Int = 0,
    val archived: Boolean = false
)

@Serializable
data class ReorderRequest(val orderedIds: List<String>)
