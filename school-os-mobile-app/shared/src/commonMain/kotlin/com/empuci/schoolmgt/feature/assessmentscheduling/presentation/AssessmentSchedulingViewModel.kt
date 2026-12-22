package com.empuci.schoolmgt.feature.assessmentscheduling.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.network.SchoolRequestScope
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class AssessmentSchedulingState(
    val branchId:String?=null,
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
    val loading:Boolean=false,val busy:Boolean=false,val error:String?=null,val notice:String?=null
){ fun can(code:String)=code in permissions }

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
    init { viewModelScope.launch {
        combine(sessionManager.state, sessionManager.activeBranchId){ st, branch ->
            val session = (st as? SessionState.SignedIn)?.session
            branch to session?.let { PermissionEvaluator.visiblePermissionCodes(it, branch).toSet() }.orEmpty()
        }.distinctUntilChanged().collect { (branch, perms) ->
            job?.cancel(); generation++; mutable.value = AssessmentSchedulingState(branchId=branch, permissions=perms)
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
    fun openSession(sessionId:String) = run { val a=mutable.value.selected?.id ?: return@run; mutable.value=mutable.value.copy(selectedSessionId=sessionId, candidates=runCatching{api.candidates(a,sessionId)}.getOrDefault(emptyList()), invigilators=runCatching{api.invigilators(a,sessionId)}.getOrDefault(emptyList())) }
    fun addCandidate(studentId:String) = run(busy=true){ val a=mutable.value.selected?.id ?: return@run; val s=mutable.value.selectedSessionId ?: return@run; api.addCandidate(a,s,CandidateRequest(studentId.trim(),true)); mutable.value=mutable.value.copy(candidates=api.candidates(a,s), notice="Candidate added") }
    fun removeCandidate(candidateId:String) = run(busy=true){ val a=mutable.value.selected?.id ?: return@run; val s=mutable.value.selectedSessionId ?: return@run; api.removeCandidate(a,s,candidateId); mutable.value=mutable.value.copy(candidates=api.candidates(a,s)) }
    fun addInvigilator(userId:String) = run(busy=true){ val a=mutable.value.selected?.id ?: return@run; val s=mutable.value.selectedSessionId ?: return@run; api.addInvigilator(a,s,InvigilatorRequest(userId.trim(),"PRIMARY")); mutable.value=mutable.value.copy(invigilators=api.invigilators(a,s), notice="Invigilator added") }
    fun removeInvigilator(invigilatorId:String) = run(busy=true){ val a=mutable.value.selected?.id ?: return@run; val s=mutable.value.selectedSessionId ?: return@run; api.removeInvigilator(a,s,invigilatorId); mutable.value=mutable.value.copy(invigilators=api.invigilators(a,s)) }
    fun close(){ mutable.value = mutable.value.copy(selected=null, versions=emptyList(), sessions=emptyList(), changes=emptyList(), candidates=emptyList(), invigilators=emptyList(), selectedSessionId=null, selectedVersionId=null) }
    fun clearNotice(){ mutable.value=mutable.value.copy(notice=null) }
}
