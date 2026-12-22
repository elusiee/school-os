package com.empuci.schoolmgt.feature.careers.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.RecruitmentScope
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*

/**
 * School-side Careers / Recruitment & Onboarding API client ONLY.
 * Candidate portal (/api/v1/careers/...) is deliberately excluded (web-only by decision).
 * All /careers/recruitment/... requests carry X-Recruitment-Scope (CURRENT_BRANCH or ALL_CAMPUSES).
 */
class CareersApi(private val client: AuthenticatedSchoolApiClient) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val uuidRegex = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
    private fun uuid(value: String): String = value.also { require(uuidRegex.matches(it)) { "Invalid record ID" } }

    private fun reqScope(recruitmentScope: RecruitmentScope) =
        if (recruitmentScope == RecruitmentScope.ALL_CAMPUSES) SchoolRequestScope.ORGANIZATION
        else SchoolRequestScope.ACTIVE_BRANCH

    // 1. Vacancies ---------------------------------------------------------

    suspend fun vacancies(
        scope: RecruitmentScope,
        query: String? = null,
        status: String? = null,
        page: Int = 0,
        size: Int = 20
    ): CareersPage<CareerVacancyDto> = json.decodeFromString(
        client.request("/careers/recruitment/vacancies", HttpMethod.Get, reqScope(scope), recruitmentScope = scope) {
            url.parameters.append("page", page.toString())
            url.parameters.append("size", size.toString())
            query?.takeIf { it.isNotBlank() }?.let { url.parameters.append("q", it.trim()) }
            status?.takeIf { it.isNotBlank() }?.let { url.parameters.append("status", it) }
        }.bodyAsText()
    )

    suspend fun vacancy(scope: RecruitmentScope, id: String): CareerVacancyDto = json.decodeFromString(
        client.request("/careers/recruitment/vacancies/${uuid(id)}", HttpMethod.Get, reqScope(scope), recruitmentScope = scope).bodyAsText()
    )

    suspend fun createVacancy(scope: RecruitmentScope, req: CareerVacancyRequest): CareerVacancyDto = json.decodeFromString(
        client.request("/careers/recruitment/vacancies", HttpMethod.Post, reqScope(scope), recruitmentScope = scope) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(req))
        }.bodyAsText()
    )

    suspend fun updateVacancy(scope: RecruitmentScope, id: String, req: CareerVacancyRequest): CareerVacancyDto = json.decodeFromString(
        client.request("/careers/recruitment/vacancies/${uuid(id)}", HttpMethod.Put, reqScope(scope), recruitmentScope = scope) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(req))
        }.bodyAsText()
    )

    suspend fun vacancyAction(scope: RecruitmentScope, id: String, action: String): CareerVacancyDto {
        require(action in setOf("publish", "close", "archive"))
        return json.decodeFromString(
            client.request("/careers/recruitment/vacancies/${uuid(id)}/$action", HttpMethod.Post, reqScope(scope), recruitmentScope = scope).bodyAsText()
        )
    }

    // 2. Applications ------------------------------------------------------

    suspend fun applications(
        scope: RecruitmentScope,
        query: String? = null,
        status: String? = null,
        vacancyId: String? = null,
        page: Int = 0,
        size: Int = 20
    ): CareersPage<CareerApplicationSummaryDto> = json.decodeFromString(
        client.request("/careers/recruitment/applications", HttpMethod.Get, reqScope(scope), recruitmentScope = scope) {
            url.parameters.append("page", page.toString())
            url.parameters.append("size", size.toString())
            query?.takeIf { it.isNotBlank() }?.let { url.parameters.append("q", it.trim()) }
            status?.takeIf { it.isNotBlank() }?.let { url.parameters.append("status", it) }
            vacancyId?.takeIf { it.isNotBlank() }?.let { url.parameters.append("vacancyId", uuid(it)) }
        }.bodyAsText()
    )

    suspend fun applicationDetail(scope: RecruitmentScope, id: String): CareerApplicationDetailDto = json.decodeFromString(
        client.request("/careers/recruitment/applications/${uuid(id)}", HttpMethod.Get, reqScope(scope), recruitmentScope = scope).bodyAsText()
    )

    suspend fun updateApplicationStatus(scope: RecruitmentScope, id: String, status: String, note: String?): CareerApplicationDetailDto = json.decodeFromString(
        client.request("/careers/recruitment/applications/${uuid(id)}/status", HttpMethod.Post, reqScope(scope), recruitmentScope = scope) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CareerApplicationStatusRequest(status, note?.takeIf { it.isNotBlank() })))
        }.bodyAsText()
    )

    suspend fun applicationNotes(scope: RecruitmentScope, id: String): List<CareerApplicationNoteDto> = json.decodeFromString(
        client.request("/careers/recruitment/applications/${uuid(id)}/notes", HttpMethod.Get, reqScope(scope), recruitmentScope = scope).bodyAsText()
    )

    suspend fun addApplicationNote(scope: RecruitmentScope, id: String, note: String): CareerApplicationNoteDto = json.decodeFromString(
        client.request("/careers/recruitment/applications/${uuid(id)}/notes", HttpMethod.Post, reqScope(scope), recruitmentScope = scope) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CareerApplicationNoteRequest(note.trim())))
        }.bodyAsText()
    )

    suspend fun applicationReviews(scope: RecruitmentScope, id: String): List<CareerApplicationReviewDto> = json.decodeFromString(
        client.request("/careers/recruitment/applications/${uuid(id)}/reviews", HttpMethod.Get, reqScope(scope), recruitmentScope = scope).bodyAsText()
    )

    suspend fun addApplicationReview(scope: RecruitmentScope, id: String, recommendation: String?, feedback: String): CareerApplicationReviewDto = json.decodeFromString(
        client.request("/careers/recruitment/applications/${uuid(id)}/reviews", HttpMethod.Post, reqScope(scope), recruitmentScope = scope) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CareerApplicationReviewRequest(recommendation?.takeIf { it.isNotBlank() }, feedback.trim())))
        }.bodyAsText()
    )

    suspend fun downloadApplicationDocument(scope: RecruitmentScope, applicationId: String, documentId: String): ByteArray =
        client.request(
            "/careers/recruitment/applications/${uuid(applicationId)}/documents/${uuid(documentId)}/download",
            HttpMethod.Get,
            reqScope(scope),
            recruitmentScope = scope
        ).readRawBytes()

    // 3. Interviews --------------------------------------------------------

    suspend fun interviews(scope: RecruitmentScope, from: String? = null, to: String? = null): List<CareerInterviewDto> = json.decodeFromString(
        client.request("/careers/recruitment/interviews", HttpMethod.Get, reqScope(scope), recruitmentScope = scope) {
            from?.takeIf { it.isNotBlank() }?.let { url.parameters.append("from", it) }
            to?.takeIf { it.isNotBlank() }?.let { url.parameters.append("to", it) }
        }.bodyAsText()
    )

    suspend fun applicationInterviews(scope: RecruitmentScope, applicationId: String): List<CareerInterviewDto> = json.decodeFromString(
        client.request("/careers/recruitment/applications/${uuid(applicationId)}/interviews", HttpMethod.Get, reqScope(scope), recruitmentScope = scope).bodyAsText()
    )

    suspend fun interviewDetail(scope: RecruitmentScope, interviewId: String): CareerInterviewDto = json.decodeFromString(
        client.request("/careers/recruitment/interviews/${uuid(interviewId)}", HttpMethod.Get, reqScope(scope), recruitmentScope = scope).bodyAsText()
    )

    suspend fun scheduleInterview(scope: RecruitmentScope, applicationId: String, req: CareerInterviewCreateRequest): CareerInterviewDto = json.decodeFromString(
        client.request("/careers/recruitment/applications/${uuid(applicationId)}/interviews", HttpMethod.Post, reqScope(scope), recruitmentScope = scope) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(req))
        }.bodyAsText()
    )

    suspend fun sendInterviewInvitation(scope: RecruitmentScope, interviewId: String): CareerInterviewDto = json.decodeFromString(
        client.request("/careers/recruitment/interviews/${uuid(interviewId)}/send-invitation", HttpMethod.Post, reqScope(scope), recruitmentScope = scope).bodyAsText()
    )

    suspend fun rescheduleInterview(scope: RecruitmentScope, interviewId: String, req: CareerInterviewRescheduleRequest): CareerInterviewDto = json.decodeFromString(
        client.request("/careers/recruitment/interviews/${uuid(interviewId)}/reschedule", HttpMethod.Post, reqScope(scope), recruitmentScope = scope) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(req))
        }.bodyAsText()
    )

    suspend fun cancelInterview(scope: RecruitmentScope, interviewId: String, req: CareerInterviewCancelRequest): CareerInterviewDto = json.decodeFromString(
        client.request("/careers/recruitment/interviews/${uuid(interviewId)}/cancel", HttpMethod.Post, reqScope(scope), recruitmentScope = scope) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(req))
        }.bodyAsText()
    )

    suspend fun completeInterview(scope: RecruitmentScope, interviewId: String, req: CareerInterviewCompleteRequest): CareerInterviewDto = json.decodeFromString(
        client.request("/careers/recruitment/interviews/${uuid(interviewId)}/complete", HttpMethod.Post, reqScope(scope), recruitmentScope = scope) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(req))
        }.bodyAsText()
    )

    // 4. Evaluations -------------------------------------------------------

    suspend fun evaluationTemplates(scope: RecruitmentScope): List<CareerEvaluationTemplateDto> = json.decodeFromString(
        client.request("/careers/recruitment/evaluation-templates", HttpMethod.Get, SchoolRequestScope.ORGANIZATION, recruitmentScope = scope).bodyAsText()
    )

    suspend fun createEvaluationTemplate(scope: RecruitmentScope, name: String, description: String?): CareerEvaluationTemplateDto = json.decodeFromString(
        client.request("/careers/recruitment/evaluation-templates", HttpMethod.Post, SchoolRequestScope.ORGANIZATION, recruitmentScope = scope) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CareerEvaluationTemplateCreateRequest(name.trim(), description?.takeIf { it.isNotBlank() })))
        }.bodyAsText()
    )

    suspend fun createEvaluationTemplateVersion(
        scope: RecruitmentScope,
        templateId: String,
        req: CareerEvaluationTemplateVersionRequest
    ): CareerEvaluationTemplateVersionDto = json.decodeFromString(
        client.request("/careers/recruitment/evaluation-templates/${uuid(templateId)}/versions", HttpMethod.Post, SchoolRequestScope.ORGANIZATION, recruitmentScope = scope) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(req))
        }.bodyAsText()
    )

    suspend fun assignEvaluationTemplate(scope: RecruitmentScope, interviewId: String, templateVersionId: String) {
        client.request("/careers/recruitment/interviews/${uuid(interviewId)}/evaluation-assignment", HttpMethod.Post, reqScope(scope), recruitmentScope = scope) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CareerEvaluationAssignmentRequest(uuid(templateVersionId))))
        }
    }

    suspend fun evaluations(scope: RecruitmentScope, interviewId: String): CareerEvaluationSummaryDto = json.decodeFromString(
        client.request("/careers/recruitment/interviews/${uuid(interviewId)}/evaluations", HttpMethod.Get, reqScope(scope), recruitmentScope = scope).bodyAsText()
    )

    suspend fun saveMyEvaluationDraft(scope: RecruitmentScope, interviewId: String, scores: List<CareerEvaluationScoreRequest>): CareerEvaluationDto = json.decodeFromString(
        client.request("/careers/recruitment/interviews/${uuid(interviewId)}/evaluations/me", HttpMethod.Put, reqScope(scope), recruitmentScope = scope) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CareerEvaluationDraftRequest(scores)))
        }.bodyAsText()
    )

    suspend fun submitMyEvaluation(scope: RecruitmentScope, interviewId: String, overallComment: String): CareerEvaluationDto = json.decodeFromString(
        client.request("/careers/recruitment/interviews/${uuid(interviewId)}/evaluations/me/submit", HttpMethod.Post, reqScope(scope), recruitmentScope = scope) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CareerEvaluationSubmitRequest(overallComment.trim())))
        }.bodyAsText()
    )

    // 5. Offers ------------------------------------------------------------

    suspend fun offers(scope: RecruitmentScope, applicationId: String): List<CareerOfferDto> = json.decodeFromString(
        client.request("/careers/recruitment/applications/${uuid(applicationId)}/offers", HttpMethod.Get, reqScope(scope), recruitmentScope = scope).bodyAsText()
    )

    suspend fun createOffer(scope: RecruitmentScope, applicationId: String, req: CareerOfferRequest): CareerOfferDto = json.decodeFromString(
        client.request("/careers/recruitment/applications/${uuid(applicationId)}/offers", HttpMethod.Post, reqScope(scope), recruitmentScope = scope) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(req))
        }.bodyAsText()
    )

    suspend fun updateOfferDraft(scope: RecruitmentScope, offerId: String, req: CareerOfferRequest): CareerOfferDto = json.decodeFromString(
        client.request("/careers/recruitment/offers/${uuid(offerId)}", HttpMethod.Put, reqScope(scope), recruitmentScope = scope) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(req))
        }.bodyAsText()
    )

    suspend fun sendOffer(scope: RecruitmentScope, offerId: String): CareerOfferDto = json.decodeFromString(
        client.request("/careers/recruitment/offers/${uuid(offerId)}/send", HttpMethod.Post, reqScope(scope), recruitmentScope = scope).bodyAsText()
    )

    suspend fun revokeOffer(scope: RecruitmentScope, offerId: String, note: String?): CareerOfferDto = json.decodeFromString(
        client.request("/careers/recruitment/offers/${uuid(offerId)}/revoke", HttpMethod.Post, reqScope(scope), recruitmentScope = scope) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(CareerOfferRevokeRequest(note?.takeIf { it.isNotBlank() })))
        }.bodyAsText()
    )

    suspend fun offerHistory(scope: RecruitmentScope, offerId: String): List<CareerOfferHistoryDto> = json.decodeFromString(
        client.request("/careers/recruitment/offers/${uuid(offerId)}/history", HttpMethod.Get, reqScope(scope), recruitmentScope = scope).bodyAsText()
    )

    // 6. Onboarding --------------------------------------------------------

    private fun JsonObject.str(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    private fun JsonObject.obj(key: String): JsonObject? = get(key) as? JsonObject

    private fun parseHandoff(o: JsonObject): CareerOnboardingHandoffSummary {
        val cand = o.obj("candidate")
        val candName = listOfNotNull(cand?.str("firstName"), cand?.str("lastName")).joinToString(" ").ifBlank { cand?.str("email") }
        return CareerOnboardingHandoffSummary(
            id = o.str("id").orEmpty(),
            roleTitle = o.str("snapshotRoleTitle") ?: "Onboarding handoff",
            status = o.str("status") ?: "PENDING",
            employmentType = o.str("snapshotEmploymentType"),
            proposedStartDate = o.str("snapshotProposedStartDate"),
            candidateName = candName,
            approvalNotes = o.str("approvalNotes"),
            cancelledReason = o.str("cancelledReason")
        )
    }

    suspend fun onboardingHandoffs(): List<CareerOnboardingHandoffSummary> {
        val arr = json.parseToJsonElement(client.get("/careers/onboarding", SchoolRequestScope.ACTIVE_BRANCH).bodyAsText()) as? JsonArray
            ?: return emptyList()
        return arr.mapNotNull { (it as? JsonObject)?.let(::parseHandoff) }.filter { it.id.isNotBlank() }
    }

    suspend fun onboardingDetail(handoffId: String): CareerOnboardingDetail {
        val root = json.parseToJsonElement(client.get("/careers/onboarding/${uuid(handoffId)}", SchoolRequestScope.ACTIVE_BRANCH).bodyAsText()).jsonObject
        val handoff = parseHandoff(root.obj("handoff") ?: root)
        val categories = (root["categories"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            .associate { it.str("id").orEmpty() to it.str("name") }
        val items = (root["items"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { o ->
            val id = o.str("id") ?: return@mapNotNull null
            val catId = o.obj("category")?.str("id")
            CareerOnboardingItemSummary(
                id = id,
                title = o.str("title") ?: "Checklist item",
                description = o.str("description"),
                required = (o["required"] as? JsonPrimitive)?.booleanOrNull ?: true,
                status = o.str("status") ?: "PENDING",
                categoryName = o.obj("category")?.str("name") ?: catId?.let { categories[it] },
                waiveReason = o.str("waiveReason")
            )
        }
        return CareerOnboardingDetail(handoff, items)
    }

    suspend fun updateOnboardingItemStatus(handoffId: String, itemId: String, status: String) {
        require(status in setOf("PENDING", "IN_PROGRESS", "COMPLETED"))
        client.request("/careers/onboarding/${uuid(handoffId)}/items/${uuid(itemId)}/status", HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json)
            setBody(buildJsonObject { put("status", status) }.toString())
        }
    }

    suspend fun waiveOnboardingItem(handoffId: String, itemId: String, reason: String) {
        require(reason.isNotBlank()) { "Provide a reason for waiving this item." }
        client.request("/careers/onboarding/${uuid(handoffId)}/items/${uuid(itemId)}/waive", HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json)
            setBody(buildJsonObject { put("reason", reason.trim()) }.toString())
        }
    }

    suspend fun approveOnboarding(handoffId: String, notes: String?) {
        client.request("/careers/onboarding/${uuid(handoffId)}/approve", HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json)
            setBody(buildJsonObject { notes?.takeIf { it.isNotBlank() }?.let { put("notes", it.trim()) } }.toString())
        }
    }

    suspend fun cancelOnboarding(handoffId: String, reason: String) {
        require(reason.isNotBlank()) { "Provide a reason for cancelling." }
        client.request("/careers/onboarding/${uuid(handoffId)}/cancel", HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json)
            setBody(buildJsonObject { put("reason", reason.trim()) }.toString())
        }
    }

    suspend fun onboardingEvidence(handoffId: String): List<CareerOnboardingEvidenceSummary> {
        val arr = json.parseToJsonElement(client.get("/careers/onboarding/${uuid(handoffId)}/evidence", SchoolRequestScope.ACTIVE_BRANCH).bodyAsText()) as? JsonArray
            ?: return emptyList()
        return arr.mapNotNull { it as? JsonObject }.mapNotNull { o ->
            val id = o.str("id") ?: return@mapNotNull null
            CareerOnboardingEvidenceSummary(
                id = id,
                fileName = o.str("originalFileName") ?: "Evidence file",
                contentType = o.str("contentType"),
                sizeBytes = (o["fileSizeBytes"] as? JsonPrimitive)?.longOrNull,
                verifiedAt = o.str("verifiedAt"),
                verificationNote = o.str("verificationNote"),
                supersededAt = o.str("supersededAt")
            )
        }
    }

    suspend fun uploadOnboardingEvidence(handoffId: String, itemId: String?, fileName: String, bytes: ByteArray) {
        require(bytes.isNotEmpty() && bytes.size <= 10 * 1024 * 1024) { "Choose a file under 10 MB." }
        val safeName = fileName.substringAfterLast('/').substringAfterLast('\\').ifBlank { "evidence.pdf" }
        client.request("/careers/onboarding/${uuid(handoffId)}/evidence", HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH) {
            itemId?.takeIf { it.isNotBlank() }?.let { url.parameters.append("itemId", uuid(it)) }
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append("file", bytes, Headers.build {
                            append(HttpHeaders.ContentDisposition, "filename=\"$safeName\"")
                            append(HttpHeaders.ContentType, "application/octet-stream")
                        })
                    }
                )
            )
        }
    }

    suspend fun downloadOnboardingEvidence(handoffId: String, evidenceId: String): ByteArray =
        client.get("/careers/onboarding/${uuid(handoffId)}/evidence/${uuid(evidenceId)}/download", SchoolRequestScope.ACTIVE_BRANCH).readRawBytes()

    suspend fun verifyOnboardingEvidence(handoffId: String, evidenceId: String, note: String?) {
        client.request("/careers/onboarding/${uuid(handoffId)}/evidence/${uuid(evidenceId)}/verify", HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json)
            setBody(buildJsonObject { note?.takeIf { it.isNotBlank() }?.let { put("note", it.trim()) } }.toString())
        }
    }

    suspend fun replaceOnboardingEvidence(handoffId: String, evidenceId: String, reason: String?, fileName: String, bytes: ByteArray) {
        require(bytes.isNotEmpty() && bytes.size <= 10 * 1024 * 1024) { "Choose a file under 10 MB." }
        val safeName = fileName.substringAfterLast('/').substringAfterLast('\\').ifBlank { "evidence.pdf" }
        client.request("/careers/onboarding/${uuid(handoffId)}/evidence/${uuid(evidenceId)}/replace", HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH) {
            reason?.takeIf { it.isNotBlank() }?.let { url.parameters.append("reason", it.trim()) }
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append("file", bytes, Headers.build {
                            append(HttpHeaders.ContentDisposition, "filename=\"$safeName\"")
                            append(HttpHeaders.ContentType, "application/octet-stream")
                        })
                    }
                )
            )
        }
    }

    suspend fun deleteOnboardingEvidence(handoffId: String, evidenceId: String) {
        client.request("/careers/onboarding/${uuid(handoffId)}/evidence/${uuid(evidenceId)}", HttpMethod.Delete, SchoolRequestScope.ACTIVE_BRANCH)
    }

    // Onboarding Templates -------------------------------------------------

    suspend fun onboardingTemplates(): List<OnboardingTemplateDto> =
        json.decodeFromString(client.get("/careers/onboarding/templates", SchoolRequestScope.ORGANIZATION).bodyAsText())

    suspend fun createOnboardingTemplate(name: String): OnboardingTemplateDto = json.decodeFromString(
        client.request("/careers/onboarding/templates", HttpMethod.Post, SchoolRequestScope.ORGANIZATION) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(OnboardingTemplateRequest(name.trim(), false)))
        }.bodyAsText()
    )

    suspend fun onboardingTemplateVersions(templateId: String): List<OnboardingTemplateVersionDto> =
        json.decodeFromString(client.get("/careers/onboarding/templates/${uuid(templateId)}/versions", SchoolRequestScope.ORGANIZATION).bodyAsText())

    suspend fun onboardingTemplateVersionDetail(templateId: String, versionId: String): OnboardingTemplateVersionDetailDto =
        json.decodeFromString(client.get("/careers/onboarding/templates/${uuid(templateId)}/versions/${uuid(versionId)}", SchoolRequestScope.ORGANIZATION).bodyAsText())

    suspend fun createOnboardingDraft(templateId: String): OnboardingTemplateVersionDto = json.decodeFromString(
        client.request("/careers/onboarding/templates/${uuid(templateId)}/draft", HttpMethod.Post, SchoolRequestScope.ORGANIZATION).bodyAsText()
    )

    suspend fun publishOnboardingTemplate(templateId: String): OnboardingTemplateVersionDto = json.decodeFromString(
        client.request("/careers/onboarding/templates/${uuid(templateId)}/publish", HttpMethod.Post, SchoolRequestScope.ORGANIZATION).bodyAsText()
    )

    suspend fun createOnboardingCategory(templateId: String, name: String, sortOrder: Int = 0): OnboardingTemplateCategoryDto = json.decodeFromString(
        client.request("/careers/onboarding/templates/${uuid(templateId)}/categories", HttpMethod.Post, SchoolRequestScope.ORGANIZATION) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(OnboardingCategoryRequest(name.trim(), sortOrder)))
        }.bodyAsText()
    )

    suspend fun createOnboardingItem(templateId: String, categoryId: String, req: OnboardingItemRequest): OnboardingTemplateItemDto = json.decodeFromString(
        client.request("/careers/onboarding/templates/${uuid(templateId)}/categories/${uuid(categoryId)}/items", HttpMethod.Post, SchoolRequestScope.ORGANIZATION) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(req))
        }.bodyAsText()
    )
}
