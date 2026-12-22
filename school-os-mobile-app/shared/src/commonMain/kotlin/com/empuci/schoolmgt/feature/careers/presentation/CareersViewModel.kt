package com.empuci.schoolmgt.feature.careers.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.network.RecruitmentScope
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.feature.careers.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class CareersTab(val label: String) {
    VACANCIES("Vacancies"),
    APPLICATIONS("Applications"),
    INTERVIEWS("Interviews"),
    EVALUATIONS("Evaluations"),
    OFFERS("Offers"),
    ONBOARDING("Onboarding")
}

data class CareersState(
    val branchId: String? = null,
    val permissions: Set<String> = emptySet(),
    val canAllCampuses: Boolean = false,
    val scope: RecruitmentScope = RecruitmentScope.CURRENT_BRANCH,
    val tab: CareersTab = CareersTab.VACANCIES,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val notice: String? = null,

    // Vacancies
    val vacancies: List<CareerVacancyDto> = emptyList(),
    val vacancyPage: Int = 0,
    val vacancyHasMore: Boolean = false,
    val vacancySearch: String = "",
    val vacancyStatus: String = "",
    val selectedVacancy: CareerVacancyDto? = null,

    // Applications
    val applications: List<CareerApplicationSummaryDto> = emptyList(),
    val applicationPage: Int = 0,
    val applicationHasMore: Boolean = false,
    val applicationSearch: String = "",
    val applicationStatus: String = "",
    val selectedApplication: CareerApplicationDetailDto? = null,
    val applicationNotes: List<CareerApplicationNoteDto> = emptyList(),
    val applicationReviews: List<CareerApplicationReviewDto> = emptyList(),
    val applicationInterviews: List<CareerInterviewDto> = emptyList(),
    val applicationOffers: List<CareerOfferDto> = emptyList(),

    // Interviews
    val interviews: List<CareerInterviewDto> = emptyList(),
    val selectedInterview: CareerInterviewDto? = null,

    // Evaluations
    val evaluationTemplates: List<CareerEvaluationTemplateDto> = emptyList(),
    val evaluationSummary: CareerEvaluationSummaryDto? = null,

    // Offers history
    val selectedOfferHistory: List<CareerOfferHistoryDto> = emptyList(),

    // Onboarding
    val handoffs: List<CareerOnboardingHandoffSummary> = emptyList(),
    val selectedHandoff: CareerOnboardingDetail? = null,
    val evidence: List<CareerOnboardingEvidenceSummary> = emptyList(),
    val onboardingTemplates: List<OnboardingTemplateDto> = emptyList(),

    // File preview (application document or onboarding evidence)
    val previewFile: Pair<String, ByteArray>? = null
) {
    fun can(code: String) = code in permissions
}

class CareersViewModel(
    private val api: CareersApi,
    private val sessionManager: SessionManager
) : ViewModel() {
    private val mutable = MutableStateFlow(CareersState())
    val state = mutable.asStateFlow()
    private var job: Job? = null
    private var generation = 0

    init {
        viewModelScope.launch {
            combine(
                sessionManager.state,
                sessionManager.activeBranchId,
                sessionManager.activeAssignmentId
            ) { st, branch, assignmentId ->
                val session = (st as? SessionState.SignedIn)?.session
                val perms = session?.let {
                    PermissionEvaluator.visiblePermissionCodes(it, branch, assignmentId).toSet()
                }.orEmpty()
                val orgWide = session?.user?.assignments?.any {
                    it.scope.type == "ORGANIZATION" &&
                        it.scope.organization?.id == session.user.organizationId &&
                        it.permissions.any { p -> p.startsWith("CAREER_") }
                } == true
                Triple(branch, perms, orgWide)
            }.distinctUntilChanged().collect { (branch, perms, orgWide) ->
                job?.cancel()
                generation++
                val defaultScope = if (branch == null && orgWide) RecruitmentScope.ALL_CAMPUSES else RecruitmentScope.CURRENT_BRANCH
                mutable.value = CareersState(
                    branchId = branch,
                    permissions = perms,
                    canAllCampuses = orgWide,
                    scope = defaultScope
                )
                if (perms.any { it.startsWith("CAREER_") }) refreshTab()
            }
        }
    }

    private fun run(busy: Boolean = false, task: suspend () -> Unit) {
        if (mutable.value.loading || mutable.value.busy) return
        val token = generation
        mutable.value = mutable.value.copy(loading = !busy, busy = busy, error = null)
        job = viewModelScope.launch {
            try {
                task()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (token == generation) {
                    mutable.value = mutable.value.copy(error = e.message ?: "Request failed")
                }
            } finally {
                if (token == generation) {
                    mutable.value = mutable.value.copy(loading = false, busy = false)
                }
            }
        }
    }

    fun selectTab(tab: CareersTab) {
        mutable.value = mutable.value.copy(tab = tab, error = null, notice = null)
        refreshTab()
    }

    fun setScope(newScope: RecruitmentScope) {
        if (newScope == RecruitmentScope.ALL_CAMPUSES && !mutable.value.canAllCampuses) return
        if (mutable.value.scope == newScope) return
        mutable.value = mutable.value.copy(scope = newScope, selectedVacancy = null, selectedApplication = null, selectedInterview = null)
        refreshTab()
    }

    fun refreshTab() {
        val s = mutable.value
        val sc = s.scope
        run {
            when (s.tab) {
                CareersTab.VACANCIES -> if (s.can("CAREER_VACANCY_VIEW")) {
                    val p = api.vacancies(sc, s.vacancySearch, s.vacancyStatus, 0)
                    mutable.value = mutable.value.copy(vacancies = p.items, vacancyPage = p.page, vacancyHasMore = p.hasMore)
                }
                CareersTab.APPLICATIONS -> if (s.can("CAREER_APPLICATION_VIEW")) {
                    val p = api.applications(sc, s.applicationSearch, s.applicationStatus, null, 0)
                    mutable.value = mutable.value.copy(applications = p.items, applicationPage = p.page, applicationHasMore = p.hasMore)
                }
                CareersTab.INTERVIEWS -> if (s.can("CAREER_INTERVIEW_VIEW") || s.can("CAREER_INTERVIEW_ASSIGNED_VIEW") || s.can("CAREER_INTERVIEW_MANAGE")) {
                    mutable.value = mutable.value.copy(interviews = api.interviews(sc))
                }
                CareersTab.EVALUATIONS -> if (s.can("CAREER_EVALUATION_TEMPLATE_MANAGE") || s.can("CAREER_EVALUATION_VIEW") || s.can("CAREER_EVALUATION_SUBMIT")) {
                    val templates = runCatching { api.evaluationTemplates(sc) }.getOrDefault(emptyList())
                    mutable.value = mutable.value.copy(evaluationTemplates = templates)
                }
                CareersTab.OFFERS -> if (s.can("CAREER_APPLICATION_VIEW")) {
                    val p = api.applications(sc, "", "", null, 0)
                    mutable.value = mutable.value.copy(applications = p.items)
                }
                CareersTab.ONBOARDING -> {
                    val handoffs = runCatching { api.onboardingHandoffs() }.getOrDefault(emptyList())
                    val templates = runCatching { api.onboardingTemplates() }.getOrDefault(emptyList())
                    mutable.value = mutable.value.copy(handoffs = handoffs, onboardingTemplates = templates)
                }
            }
        }
    }

    // Vacancies ------------------------------------------------------------

    fun searchVacancies(q: String, status: String) {
        mutable.value = mutable.value.copy(vacancySearch = q, vacancyStatus = status)
        refreshTab()
    }

    fun loadMoreVacancies() = run {
        val s = mutable.value
        val next = api.vacancies(s.scope, s.vacancySearch, s.vacancyStatus, s.vacancyPage + 1)
        mutable.value = mutable.value.copy(vacancies = s.vacancies + next.items, vacancyPage = next.page, vacancyHasMore = next.hasMore)
    }

    fun openVacancy(id: String) = run {
        mutable.value = mutable.value.copy(selectedVacancy = api.vacancy(mutable.value.scope, id))
    }

    fun closeVacancyDetail() { mutable.value = mutable.value.copy(selectedVacancy = null) }

    fun saveVacancy(id: String?, req: CareerVacancyRequest) = run(busy = true) {
        val sc = mutable.value.scope
        val saved = if (id == null) api.createVacancy(sc, req) else api.updateVacancy(sc, id, req)
        mutable.value = mutable.value.copy(selectedVacancy = saved, notice = if (id == null) "Vacancy created." else "Vacancy updated.")
        refreshListSilent()
    }

    fun vacancyAction(id: String, action: String) = run(busy = true) {
        val updated = api.vacancyAction(mutable.value.scope, id, action)
        mutable.value = mutable.value.copy(selectedVacancy = updated, notice = "Vacancy ${action}ed.")
        refreshListSilent()
    }

    private suspend fun refreshListSilent() {
        val s = mutable.value
        runCatching {
            val p = api.vacancies(s.scope, s.vacancySearch, s.vacancyStatus, 0)
            mutable.value = mutable.value.copy(vacancies = p.items, vacancyPage = p.page, vacancyHasMore = p.hasMore)
        }
    }

    // Applications ---------------------------------------------------------

    fun searchApplications(q: String, status: String) {
        mutable.value = mutable.value.copy(applicationSearch = q, applicationStatus = status)
        refreshTab()
    }

    fun loadMoreApplications() = run {
        val s = mutable.value
        val next = api.applications(s.scope, s.applicationSearch, s.applicationStatus, null, s.applicationPage + 1)
        mutable.value = mutable.value.copy(applications = s.applications + next.items, applicationPage = next.page, applicationHasMore = next.hasMore)
    }

    fun openApplication(id: String) = run {
        val sc = mutable.value.scope
        val detail = api.applicationDetail(sc, id)
        val notes = runCatching { api.applicationNotes(sc, id) }.getOrDefault(emptyList())
        val reviews = runCatching { api.applicationReviews(sc, id) }.getOrDefault(emptyList())
        val interviews = runCatching { api.applicationInterviews(sc, id) }.getOrDefault(emptyList())
        val offers = runCatching { api.offers(sc, id) }.getOrDefault(emptyList())
        mutable.value = mutable.value.copy(
            selectedApplication = detail,
            applicationNotes = notes,
            applicationReviews = reviews,
            applicationInterviews = interviews,
            applicationOffers = offers
        )
    }

    fun closeApplicationDetail() {
        mutable.value = mutable.value.copy(
            selectedApplication = null,
            applicationNotes = emptyList(),
            applicationReviews = emptyList(),
            applicationInterviews = emptyList(),
            applicationOffers = emptyList()
        )
    }

    fun changeApplicationStatus(id: String, status: String, note: String?) = run(busy = true) {
        val updated = api.updateApplicationStatus(mutable.value.scope, id, status, note)
        mutable.value = mutable.value.copy(selectedApplication = updated, notice = "Status updated to ${status.replace('_', ' ')}.")
    }

    fun addNote(id: String, note: String) = run(busy = true) {
        api.addApplicationNote(mutable.value.scope, id, note)
        mutable.value = mutable.value.copy(applicationNotes = api.applicationNotes(mutable.value.scope, id), notice = "Note added.")
    }

    fun addReview(id: String, recommendation: String?, feedback: String) = run(busy = true) {
        api.addApplicationReview(mutable.value.scope, id, recommendation, feedback)
        mutable.value = mutable.value.copy(applicationReviews = api.applicationReviews(mutable.value.scope, id), notice = "Review saved.")
    }

    fun previewApplicationDoc(appId: String, docId: String, fileName: String) = run {
        val bytes = api.downloadApplicationDocument(mutable.value.scope, appId, docId)
        mutable.value = mutable.value.copy(previewFile = fileName to bytes)
    }

    // Interviews -----------------------------------------------------------

    fun openInterview(interviewId: String) = run {
        val sc = mutable.value.scope
        val detail = api.interviewDetail(sc, interviewId)
        val evalSummary = runCatching { api.evaluations(sc, interviewId) }.getOrNull()
        mutable.value = mutable.value.copy(selectedInterview = detail, evaluationSummary = evalSummary)
    }

    fun closeInterviewDetail() { mutable.value = mutable.value.copy(selectedInterview = null, evaluationSummary = null) }

    fun scheduleInterview(applicationId: String, req: CareerInterviewCreateRequest) = run(busy = true) {
        val created = api.scheduleInterview(mutable.value.scope, applicationId, req)
        val list = api.applicationInterviews(mutable.value.scope, applicationId)
        mutable.value = mutable.value.copy(applicationInterviews = list, selectedInterview = created, notice = "Interview scheduled.")
    }

    fun sendInvitation(interviewId: String) = run(busy = true) {
        val updated = api.sendInterviewInvitation(mutable.value.scope, interviewId)
        mutable.value = mutable.value.copy(selectedInterview = updated, notice = "Invitation sent.")
    }

    fun cancelInterview(interviewId: String, internalReason: String?, message: String?) = run(busy = true) {
        val updated = api.cancelInterview(mutable.value.scope, interviewId, CareerInterviewCancelRequest(internalReason, message))
        mutable.value = mutable.value.copy(selectedInterview = updated, notice = "Interview cancelled.")
    }

    fun completeInterview(interviewId: String, outcome: String, note: String?) = run(busy = true) {
        val updated = api.completeInterview(mutable.value.scope, interviewId, CareerInterviewCompleteRequest(outcome, note))
        mutable.value = mutable.value.copy(selectedInterview = updated, notice = "Interview outcome recorded.")
    }

    // Evaluations ----------------------------------------------------------

    fun createEvaluationTemplate(name: String, description: String?) = run(busy = true) {
        api.createEvaluationTemplate(mutable.value.scope, name, description)
        mutable.value = mutable.value.copy(evaluationTemplates = api.evaluationTemplates(mutable.value.scope), notice = "Evaluation template created.")
    }

    fun assignEvaluation(interviewId: String, templateVersionId: String) = run(busy = true) {
        api.assignEvaluationTemplate(mutable.value.scope, interviewId, templateVersionId)
        mutable.value = mutable.value.copy(evaluationSummary = api.evaluations(mutable.value.scope, interviewId), notice = "Evaluation scorecard assigned.")
    }

    fun saveEvaluationDraft(interviewId: String, scores: List<CareerEvaluationScoreRequest>) = run(busy = true) {
        api.saveMyEvaluationDraft(mutable.value.scope, interviewId, scores)
        mutable.value = mutable.value.copy(evaluationSummary = api.evaluations(mutable.value.scope, interviewId), notice = "Draft saved.")
    }

    fun submitEvaluation(interviewId: String, comment: String) = run(busy = true) {
        api.submitMyEvaluation(mutable.value.scope, interviewId, comment)
        mutable.value = mutable.value.copy(evaluationSummary = api.evaluations(mutable.value.scope, interviewId), notice = "Evaluation submitted.")
    }

    // Offers ---------------------------------------------------------------

    fun createOffer(applicationId: String, req: CareerOfferRequest) = run(busy = true) {
        api.createOffer(mutable.value.scope, applicationId, req)
        mutable.value = mutable.value.copy(applicationOffers = api.offers(mutable.value.scope, applicationId), notice = "Offer draft created.")
    }

    fun sendOffer(applicationId: String, offerId: String) = run(busy = true) {
        api.sendOffer(mutable.value.scope, offerId)
        mutable.value = mutable.value.copy(applicationOffers = api.offers(mutable.value.scope, applicationId), notice = "Offer sent.")
    }

    fun revokeOffer(applicationId: String, offerId: String, note: String?) = run(busy = true) {
        api.revokeOffer(mutable.value.scope, offerId, note)
        mutable.value = mutable.value.copy(applicationOffers = api.offers(mutable.value.scope, applicationId), notice = "Offer revoked.")
    }

    fun loadOfferHistory(offerId: String) = run {
        mutable.value = mutable.value.copy(selectedOfferHistory = api.offerHistory(mutable.value.scope, offerId))
    }

    // Onboarding -----------------------------------------------------------

    fun openHandoff(handoffId: String) = run {
        val detail = api.onboardingDetail(handoffId)
        val ev = runCatching { api.onboardingEvidence(handoffId) }.getOrDefault(emptyList())
        mutable.value = mutable.value.copy(selectedHandoff = detail, evidence = ev)
    }

    fun closeHandoff() { mutable.value = mutable.value.copy(selectedHandoff = null, evidence = emptyList()) }

    fun setOnboardingItemStatus(handoffId: String, itemId: String, status: String) = run(busy = true) {
        api.updateOnboardingItemStatus(handoffId, itemId, status)
        mutable.value = mutable.value.copy(selectedHandoff = api.onboardingDetail(handoffId), notice = "Item updated.")
    }

    fun waiveOnboardingItem(handoffId: String, itemId: String, reason: String) = run(busy = true) {
        api.waiveOnboardingItem(handoffId, itemId, reason)
        mutable.value = mutable.value.copy(selectedHandoff = api.onboardingDetail(handoffId), notice = "Item waived.")
    }

    fun approveOnboarding(handoffId: String, notes: String?) = run(busy = true) {
        api.approveOnboarding(handoffId, notes)
        mutable.value = mutable.value.copy(selectedHandoff = api.onboardingDetail(handoffId), notice = "Onboarding approved.")
    }

    fun cancelOnboarding(handoffId: String, reason: String) = run(busy = true) {
        api.cancelOnboarding(handoffId, reason)
        mutable.value = mutable.value.copy(selectedHandoff = api.onboardingDetail(handoffId), notice = "Onboarding cancelled.")
    }

    fun uploadEvidence(handoffId: String, itemId: String?, fileName: String, bytes: ByteArray) = run(busy = true) {
        api.uploadOnboardingEvidence(handoffId, itemId, fileName, bytes)
        mutable.value = mutable.value.copy(evidence = api.onboardingEvidence(handoffId), notice = "Evidence uploaded.")
    }

    fun verifyEvidence(handoffId: String, evidenceId: String, note: String?) = run(busy = true) {
        api.verifyOnboardingEvidence(handoffId, evidenceId, note)
        mutable.value = mutable.value.copy(evidence = api.onboardingEvidence(handoffId), notice = "Evidence verified.")
    }

    fun previewEvidence(handoffId: String, evidenceId: String, fileName: String) = run {
        val bytes = api.downloadOnboardingEvidence(handoffId, evidenceId)
        mutable.value = mutable.value.copy(previewFile = fileName to bytes)
    }

    fun deleteEvidence(handoffId: String, evidenceId: String) = run(busy = true) {
        api.deleteOnboardingEvidence(handoffId, evidenceId)
        mutable.value = mutable.value.copy(evidence = api.onboardingEvidence(handoffId), notice = "Evidence deleted.")
    }

    fun createOnboardingTemplate(name: String) = run(busy = true) {
        api.createOnboardingTemplate(name)
        mutable.value = mutable.value.copy(onboardingTemplates = api.onboardingTemplates(), notice = "Onboarding template created.")
    }

    fun clearPreview() { mutable.value = mutable.value.copy(previewFile = null) }
    fun clearNotice() { mutable.value = mutable.value.copy(notice = null) }
}
