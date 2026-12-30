package com.empuci.schoolmgt.feature.assessmentscheduling.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.core.scanning.ScanCoordinator
import com.empuci.schoolmgt.core.scanning.ScanEvent
import com.empuci.schoolmgt.core.scanning.ScanInputSource
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.feature.academicsetup.domain.AcademicSetupRepository
import com.empuci.schoolmgt.feature.academics.domain.AcademicRepository
import com.empuci.schoolmgt.feature.academics.data.AcademicSessionDto
import com.empuci.schoolmgt.feature.academics.data.TermDto
import com.empuci.schoolmgt.feature.academicsetup.data.SchoolClassSectionDto
import com.empuci.schoolmgt.feature.academicsetup.data.SchoolSubjectDto
import com.empuci.schoolmgt.feature.assessmentscheduling.data.*
import com.empuci.schoolmgt.feature.gate.data.normalizeScannedValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlin.time.Clock

data class AssessmentSchedulingState(
    val branchId:String?=null,
    val currentUserId:String?=null,
    val permissions:Set<String> = emptySet(),
    val rows:List<AssessmentSummaryDto> = emptyList(),
    val selected:AssessmentSummaryDto?=null,
    val versions:List<VersionDto> = emptyList(),
    val selectedVersionId:String?=null,
    val sessions:List<SessionDto> = emptyList(),
    val changes:List<ChangeDto> = emptyList(),
    val candidates:List<CandidateDto> = emptyList(),
    val invigilators:List<InvigilatorDto> = emptyList(),
    val selectedSessionId:String?=null,
    val terms:List<TermDto> = emptyList(),
    val academicSessions:List<AcademicSessionDto> = emptyList(),
    val sections:List<SchoolClassSectionDto> = emptyList(),
    val subjects:List<SchoolSubjectDto> = emptyList(),
    val identityScannerOpen:Boolean=false,
    val identityScanProcessing:Boolean=false,
    val identityScanError:String?=null,
    val identityPreview:AssessmentIdentityPreviewDto?=null,
    val identityPhotoBytes:ByteArray?=null,
    val identityBusy:Boolean=false,
    val identityError:String?=null,
    val loading:Boolean=false,val busy:Boolean=false,val error:String?=null,val notice:String?=null
){ fun can(code:String)=code in permissions }

private data class PendingCandidateCard(
    val assessmentId: String,
    val sessionId: String,
    val token: String,
)

class AssessmentSchedulingViewModel(
    private val api: AssessmentSchedulingApi,
    private val academics: AcademicRepository,
    private val setup: AcademicSetupRepository,
    private val sessionManager: SessionManager,
): ViewModel() {
    private val mutable = MutableStateFlow(AssessmentSchedulingState())
    val state = mutable.asStateFlow()
    private var job: Job? = null
    private var generation = 0
    private var pendingCandidateCard: PendingCandidateCard? = null
    private val identityScanCoordinator = ScanCoordinator()
    val identityScanCoordinatorForInput: ScanCoordinator get() = identityScanCoordinator
    private var identityPreviewJob: Job? = null
    init { viewModelScope.launch {
        combine(sessionManager.state, sessionManager.activeBranchId){ st, branch ->
            val session = (st as? SessionState.SignedIn)?.session
            Triple(branch, session?.let { PermissionEvaluator.visiblePermissionCodes(it, branch).toSet() }.orEmpty(),
                session?.user?.id)
        }.distinctUntilChanged().collect { (branch, perms, userId) ->
            job?.cancel(); clearPendingIdentity(); generation++; mutable.value = AssessmentSchedulingState(branchId=branch, permissions=perms)
            mutable.value = mutable.value.copy(currentUserId = userId)
            if (perms.any { it.startsWith("ASSESSMENT_") }) refresh()
        }
    }}
    private fun run(busy:Boolean=false, task:suspend()->Unit){ if(mutable.value.loading||mutable.value.busy) return; val token=generation; mutable.value=mutable.value.copy(loading=!busy,busy=busy,error=null); job=viewModelScope.launch{ try{task()} catch(e:CancellationException){throw e} catch(e:Exception){ if(token==generation) mutable.value=mutable.value.copy(error=e.message?:"Request failed") } finally { if(token==generation) mutable.value=mutable.value.copy(loading=false,busy=false) } } }
    private fun scope() = if (mutable.value.branchId==null) SchoolRequestScope.ORGANIZATION else SchoolRequestScope.ACTIVE_BRANCH

    fun refresh() = run { mutable.value = mutable.value.copy(rows = api.list()); if(mutable.value.academicSessions.isEmpty()) mutable.value = mutable.value.copy(academicSessions = academics.sessions(scope())) }
    fun loadTerms(sessionId:String) = run { mutable.value = mutable.value.copy(terms = academics.terms(sessionId, scope())) }
    private suspend fun ensureRefs(){ val sc=scope(); if(mutable.value.sections.isEmpty()) mutable.value=mutable.value.copy(sections=setup.classSections()); if(mutable.value.subjects.isEmpty()) mutable.value=mutable.value.copy(subjects=setup.subjects(sc)) }

    fun create(name:String,type:String,sessionId:String,termId:String,start:String,end:String) = run(busy=true){
        api.create(CreateAssessmentRequest(name.trim(),type, null, sessionId, termId, start, end, emptyList())); mutable.value=mutable.value.copy(notice="Assessment created"); refresh()
    }
    fun open(id:String) = run {
        ensureRefs()
        val detail = api.get(id)
        val versions = api.versions(id)
        val selectedVersion = detail.draftVersionId ?: detail.activeVersionId ?: versions.lastOrNull()?.id
        val sessions = if (selectedVersion!=null) api.sessions(id, selectedVersion) else emptyList()
        val changes = api.changes(id)
        mutable.value = mutable.value.copy(selected=detail, versions=versions, selectedVersionId=selectedVersion, sessions=sessions, changes=changes, candidates=emptyList(), invigilators=emptyList(), selectedSessionId=null)
    }
    fun selectVersion(versionId:String) = run { val a=mutable.value.selected?.id ?: return@run; mutable.value=mutable.value.copy(selectedVersionId=versionId, sessions=api.sessions(a,versionId), selectedSessionId=null, candidates=emptyList(), invigilators=emptyList()) }
    fun createVersion() = run(busy=true){ val a=mutable.value.selected?.id ?: return@run; val v=api.createVersion(a); val versions=api.versions(a); mutable.value=mutable.value.copy(versions=versions, selectedVersionId=v.id, sessions=emptyList(), notice="Version created") }
    fun validateVersion() = run(busy=true){ val a=mutable.value.selected?.id ?: return@run; val v=mutable.value.selectedVersionId ?: return@run; api.validateVersion(a,v); mutable.value=mutable.value.copy(versions=api.versions(a), notice="Version validated") }
    fun publishVersion() = run(busy=true){ val a=mutable.value.selected?.id ?: return@run; val v=mutable.value.selectedVersionId ?: return@run; api.publishVersion(a,v); open(a); mutable.value=mutable.value.copy(notice="Version published") }
    fun deleteAssessment() = run(busy=true){ val a=mutable.value.selected?.id ?: return@run; api.delete(a); close(); mutable.value=mutable.value.copy(notice="Assessment deleted"); refresh() }
    fun updateAssessment(name:String, type:String, description:String, start:String, end:String) = run(busy=true){
        val a=mutable.value.selected?.id ?: return@run
        api.update(a, UpdateAssessmentRequest(
            name = name.trim().ifBlank { null },
            assessmentType = type.trim().ifBlank { null },
            description = description.trim().ifBlank { null },
            startDate = start.trim().ifBlank { null },
            endDate = end.trim().ifBlank { null }
        ))
        val detail = api.get(a)
        mutable.value = mutable.value.copy(selected = detail, notice = "Assessment updated")
        refresh()
    }
    fun addSession(subjectId:String,date:String,start:String,end:String,venueId:String,notes:String) = run(busy=true){ val a=mutable.value.selected?.id ?: return@run; val v=mutable.value.selectedVersionId ?: return@run; api.createSession(a,v, SessionRequest(subjectId,date,start,end,venueId.ifBlank{null}, emptyList(), notes.ifBlank{null})); mutable.value=mutable.value.copy(sessions=api.sessions(a,v), notice="Session added") }
    fun updateSession(sessionId:String,subjectId:String,date:String,start:String,end:String,venueId:String,notes:String) = run(busy=true){
        val a=mutable.value.selected?.id ?: return@run
        val v=mutable.value.selectedVersionId ?: return@run
        api.updateSession(a, sessionId, SessionRequest(subjectId, date, start, end, venueId.ifBlank { null }, emptyList(), notes.ifBlank { null }))
        mutable.value=mutable.value.copy(sessions=api.sessions(a,v), notice="Session updated")
    }
    fun deleteSession(sessionId:String) = run(busy=true){ val a=mutable.value.selected?.id ?: return@run; val v=mutable.value.selectedVersionId ?: return@run; api.deleteSession(a,sessionId); mutable.value=mutable.value.copy(sessions=api.sessions(a,v), notice="Session removed") }
    fun openSession(sessionId:String) = run {
        val a=mutable.value.selected?.id ?: return@run
        clearPendingIdentity()
        mutable.value=mutable.value.copy(
            selectedSessionId=sessionId,
            candidates=runCatching{api.candidates(a,sessionId)}.getOrDefault(emptyList()),
            invigilators=runCatching{api.invigilators(a,sessionId)}.getOrDefault(emptyList()),
            identityScannerOpen=false,
            identityPreview=null,
            identityPhotoBytes=null,
            identityError=null,
            identityScanError=null,
        )
    }
    fun addCandidate(studentId:String) = run(busy=true){ val a=mutable.value.selected?.id ?: return@run; val s=mutable.value.selectedSessionId ?: return@run; api.addCandidate(a,s,CandidateRequest(studentId.trim(),true)); mutable.value=mutable.value.copy(candidates=api.candidates(a,s), notice="Candidate added") }
    fun removeCandidate(candidateId:String) = run(busy=true){ val a=mutable.value.selected?.id ?: return@run; val s=mutable.value.selectedSessionId ?: return@run; api.removeCandidate(a,s,candidateId); mutable.value=mutable.value.copy(candidates=api.candidates(a,s)) }
    fun addInvigilator(userId:String) = run(busy=true){ val a=mutable.value.selected?.id ?: return@run; val s=mutable.value.selectedSessionId ?: return@run; api.addInvigilator(a,s,InvigilatorRequest(userId.trim(),"PRIMARY")); mutable.value=mutable.value.copy(invigilators=api.invigilators(a,s), notice="Invigilator added") }
    fun removeInvigilator(invigilatorId:String) = run(busy=true){ val a=mutable.value.selected?.id ?: return@run; val s=mutable.value.selectedSessionId ?: return@run; api.removeInvigilator(a,s,invigilatorId); mutable.value=mutable.value.copy(invigilators=api.invigilators(a,s)) }
    fun openIdentityScanner() {
        if (mutable.value.selected?.id == null || mutable.value.selectedSessionId == null) return
        clearPendingIdentity()
        identityScanCoordinator.reset()
        mutable.value = mutable.value.copy(
            identityScannerOpen = true,
            identityScanProcessing = false,
            identityScanError = null,
            identityPreview = null,
            identityPhotoBytes = null,
            identityBusy = false,
            identityError = null,
        )
    }

    fun closeIdentityScanner() {
        clearPendingIdentity()
        identityScanCoordinator.reset()
        mutable.value = mutable.value.copy(
            identityScannerOpen = false,
            identityScanProcessing = false,
            identityScanError = null,
        )
    }

    fun onIdentityQrDetected(raw: String) {
        if (!mutable.value.identityScannerOpen) return
        consumeIdentityScanEvent(identityScanCoordinator.offerPayload(raw, ScanInputSource.CAMERA, Clock.System.now().toEpochMilliseconds()))
    }

    fun onIdentityHidScanEvents(events: List<ScanEvent>) {
        events.forEach(::consumeIdentityScanEvent)
    }

    private fun consumeIdentityScanEvent(event: ScanEvent) {
        when (event) {
            is ScanEvent.Accepted -> processIdentityScan(event.submissionId, event.result.payload)
            ScanEvent.Duplicate -> Unit
            ScanEvent.Backpressure -> mutable.value = mutable.value.copy(identityScanError = "Wait for the current identity check before scanning again.")
            is ScanEvent.Rejected -> mutable.value = mutable.value.copy(identityScanError = "The scan was incomplete or malformed. Resume scanner input and try again.")
        }
    }

    private fun processIdentityScan(submissionId: Long, raw: String) {
        val current = mutable.value
        if (!current.identityScannerOpen) {
            identityScanCoordinator.fail(submissionId)
            return
        }
        if (current.identityScanProcessing) {
            identityScanCoordinator.fail(submissionId)
            mutable.value = current.copy(identityScanError = "Wait for the current identity check before scanning again.")
            return
        }
        val token = normalizeScannedValue(raw)
        if (!Regex("^[A-Za-z0-9_-]{40,64}$").matches(token)) {
            identityScanCoordinator.fail(submissionId)
            mutable.value = current.copy(
                identityScanProcessing = false,
                identityScanError = "This QR code is not a valid student ID card.",
            )
            return
        }
        val assessmentId = current.selected?.id
        if (assessmentId == null) {
            identityScanCoordinator.fail(submissionId)
            return
        }
        val sessionId = current.selectedSessionId
        if (sessionId == null) {
            identityScanCoordinator.fail(submissionId)
            return
        }
        mutable.value = current.copy(identityScanProcessing = true, identityScanError = null)
        identityPreviewJob = viewModelScope.launch {
            try {
                val preview = api.previewCandidateIdentity(assessmentId, sessionId, token)
                val photoBytes = if (preview.profilePhotoAvailable) {
                    api.candidateIdentityPhoto(assessmentId, sessionId, preview.candidateId)
                } else null
                identityPreviewJob = null
                pendingCandidateCard = PendingCandidateCard(assessmentId, sessionId, token)
                identityScanCoordinator.complete(submissionId, Clock.System.now().toEpochMilliseconds())
                mutable.value = mutable.value.copy(
                    identityScannerOpen = false,
                    identityScanProcessing = false,
                    identityScanError = null,
                    identityPreview = preview,
                    identityPhotoBytes = photoBytes,
                    identityError = null,
                )
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                identityPreviewJob = null
                identityScanCoordinator.fail(submissionId)
                mutable.value = mutable.value.copy(
                    identityScanProcessing = false,
                    identityScanError = "The student card could not be verified for this sitting. Try again.",
                )
            }
        }
    }

    fun rejectIdentity() {
        val preview = mutable.value.identityPreview ?: return
        val pending = pendingCandidateCard ?: return
        if (mutable.value.identityBusy) return
        mutable.value = mutable.value.copy(identityBusy = true, identityError = null)
        viewModelScope.launch {
            try {
                api.rejectCandidateIdentity(pending.assessmentId, pending.sessionId, preview.candidateId)
                clearPendingIdentity()
                mutable.value = mutable.value.copy(
                    identityPreview = null,
                    identityPhotoBytes = null,
                    identityBusy = false,
                    identityError = null,
                    notice = "Identity rejection recorded. The candidate was not checked in.",
                )
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                mutable.value = mutable.value.copy(
                    identityBusy = false,
                    identityError = exception.message ?: "The rejection could not be recorded.",
                )
            }
        }
    }

    fun confirmIdentityCheckIn() {
        val pending = pendingCandidateCard ?: return
        val candidateName = mutable.value.identityPreview?.studentName ?: "Candidate"
        if (mutable.value.identityBusy) return
        mutable.value = mutable.value.copy(identityBusy = true, identityError = null)
        viewModelScope.launch {
            try {
                api.confirmCandidateCheckIn(pending.assessmentId, pending.sessionId, pending.token)
                clearPendingIdentity()
                mutable.value = mutable.value.copy(
                    identityPreview = null,
                    identityPhotoBytes = null,
                    identityBusy = false,
                    identityError = null,
                    notice = "$candidateName checked in successfully.",
                )
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                mutable.value = mutable.value.copy(
                    identityBusy = false,
                    identityError = exception.message ?: "Candidate check-in could not be completed.",
                )
            }
        }
    }

    private fun clearPendingIdentity() {
        identityPreviewJob?.cancel()
        identityPreviewJob = null
        pendingCandidateCard = null
        identityScanCoordinator.reset()
    }

    fun close(){ clearPendingIdentity(); mutable.value = mutable.value.copy(selected=null, versions=emptyList(), sessions=emptyList(), changes=emptyList(), candidates=emptyList(), invigilators=emptyList(), selectedSessionId=null, selectedVersionId=null, identityScannerOpen=false, identityPreview=null, identityPhotoBytes=null, identityError=null) }
    fun clearNotice(){ mutable.value=mutable.value.copy(notice=null) }

    override fun onCleared() {
        identityPreviewJob?.cancel()
        identityScanCoordinator.dispose()
        super.onCleared()
    }
}
