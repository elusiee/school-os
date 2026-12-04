package com.empuci.schoolmgt.feature.assignments.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.feature.academicsetup.domain.AcademicSetupRepository
import com.empuci.schoolmgt.feature.academicsetup.data.SchoolClassDto
import com.empuci.schoolmgt.feature.academicsetup.data.SchoolClassSectionDto
import com.empuci.schoolmgt.feature.academicsetup.data.SchoolSubjectDto
import com.empuci.schoolmgt.feature.academics.data.AcademicSessionDto
import com.empuci.schoolmgt.feature.academics.domain.AcademicRepository
import com.empuci.schoolmgt.feature.assignments.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

data class AssignmentDraft(
    val id: String? = null,
    val title: String = "",
    val description: String = "",
    val assignmentType: String = "HOMEWORK",
    val audience: String = "CLASS_SECTION",
    val academicSessionId: String = "",
    val subjectId: String = "",
    val classId: String = "",
    val classSectionId: String = "",
    val assignedDate: String = "",
    val dueDate: String = "",
    val allottedMarks: String = "",
)

data class AssignmentsState(
    val branchId: String? = null,
    val permissions: Set<String> = emptySet(),
    val rows: List<AssignmentSummaryDto> = emptyList(),
    val overview: AssignmentOverviewDto? = null,
    val selected: AssignmentDetailDto? = null,
    val roster: List<RosterEntryDto> = emptyList(),
    val stats: AssignmentStatsDto? = null,
    val sessions: List<AcademicSessionDto> = emptyList(),
    val classes: List<SchoolClassDto> = emptyList(),
    val sections: List<SchoolClassSectionDto> = emptyList(),
    val subjects: List<SchoolSubjectDto> = emptyList(),
    val draft: AssignmentDraft? = null,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
) {
    fun can(code: String) = code in permissions
}

class AssignmentsViewModel(
    private val api: AssignmentApi,
    private val academics: AcademicRepository,
    private val setup: AcademicSetupRepository,
    private val sessionManager: SessionManager,
) : ViewModel() {
    private val mutable = MutableStateFlow(AssignmentsState())
    val state = mutable.asStateFlow()
    private var job: Job? = null
    private var generation = 0

    init {
        viewModelScope.launch {
            combine(sessionManager.state, sessionManager.activeBranchId) { st, branch ->
                val session = (st as? SessionState.SignedIn)?.session
                branch to session?.let { PermissionEvaluator.visiblePermissionCodes(it, branch).toSet() }.orEmpty()
            }.distinctUntilChanged().collect { (branch, perms) ->
                job?.cancel(); generation++
                mutable.value = AssignmentsState(branchId = branch, permissions = perms)
                if (perms.any { it.startsWith("ASSIGNMENT_") }) refresh()
            }
        }
    }

    private fun run(busy: Boolean = false, task: suspend () -> Unit) {
        if (mutable.value.loading || mutable.value.busy) return
        val token = generation
        mutable.value = mutable.value.copy(loading = !busy, busy = busy, error = null)
        job = viewModelScope.launch {
            try { task() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { if (token == generation) mutable.value = mutable.value.copy(error = e.message ?: "Request failed") }
            finally { if (token == generation) mutable.value = mutable.value.copy(loading = false, busy = false) }
        }
    }

    fun refresh() = run {
        val s = mutable.value
        if (s.can("ASSIGNMENT_VIEW")) mutable.value = mutable.value.copy(rows = api.list(null, null, 0).content)
        if (s.can("ASSIGNMENT_VIEW_REPORTS")) mutable.value = mutable.value.copy(overview = api.overview())
    }

    fun open(id: String) = run {
        val detail = api.detail(id)
        val roster = if (mutable.value.can("ASSIGNMENT_TRACK")) api.roster(id, null, 0).content else emptyList()
        val stats = if (mutable.value.can("ASSIGNMENT_TRACK")) api.stats(id) else null
        mutable.value = mutable.value.copy(selected = detail, roster = roster, stats = stats)
    }

    fun closeDetail() { mutable.value = mutable.value.copy(selected = null, roster = emptyList(), stats = null) }

    fun startCreate() = run {
        ensureRefs()
        mutable.value = mutable.value.copy(draft = AssignmentDraft(
            academicSessionId = mutable.value.sessions.firstOrNull { it.isCurrent == true }?.id ?: mutable.value.sessions.firstOrNull()?.id.orEmpty(),
            assignedDate = today()
        ))
    }

    fun startEdit() = run {
        val d = mutable.value.selected ?: return@run
        ensureRefs()
        mutable.value = mutable.value.copy(draft = AssignmentDraft(
            id = d.id, title = d.title.orEmpty(), description = d.description.orEmpty(),
            assignmentType = d.assignmentType ?: "HOMEWORK", audience = d.audience ?: "CLASS_SECTION",
            academicSessionId = d.academicSessionId.orEmpty(), subjectId = d.subjectId.orEmpty(),
            classSectionId = d.targets.firstOrNull { it.targetType == "CLASS_SECTION" }?.targetId.orEmpty(),
            assignedDate = d.assignedDate.orEmpty(), dueDate = d.dueDate.orEmpty(),
            allottedMarks = d.allottedMarks.asText().orEmpty()
        ))
    }

    private fun readScope(): SchoolRequestScope = if (mutable.value.branchId == null) SchoolRequestScope.ORGANIZATION else SchoolRequestScope.ACTIVE_BRANCH

    private suspend fun ensureRefs() {
        val scope = readScope()
        val s = mutable.value
        if (s.sessions.isEmpty()) mutable.value = mutable.value.copy(sessions = academics.sessions(scope))
        val st = mutable.value
        if (st.classes.isEmpty()) mutable.value = mutable.value.copy(classes = setup.classes(scope))
        val st2 = mutable.value
        if (st2.sections.isEmpty()) mutable.value = mutable.value.copy(sections = setup.classSections())
        val st3 = mutable.value
        if (st3.subjects.isEmpty()) mutable.value = mutable.value.copy(subjects = setup.subjects(scope))
    }

    fun updateDraft(mut: (AssignmentDraft) -> AssignmentDraft) { mutable.value.draft?.let { mutable.value = mutable.value.copy(draft = mut(it)) } }
    fun cancelDraft() { mutable.value = mutable.value.copy(draft = null) }

    fun saveDraft() = run(busy = true) {
        val d = mutable.value.draft ?: return@run
        require(d.title.isNotBlank()) { "Title is required" }
        require(d.academicSessionId.isNotBlank()) { "Select an academic session" }
        require(d.assignedDate.isNotBlank()) { "Assigned date is required" }
        val request = AssignmentWriteRequest(
            title = d.title.trim(),
            description = d.description.trim().ifBlank { null },
            assignmentType = d.assignmentType,
            audience = d.audience,
            branchId = if (d.audience == "BRANCH") mutable.value.branchId else null,
            classId = d.classId.ifBlank { null },
            classSectionIds = when (d.audience) { "CLASS_SECTION", "SUBJECT" -> listOf(d.classSectionId).filter { it.isNotBlank() }; "CLASS_SECTIONS" -> listOf(d.classSectionId).filter { it.isNotBlank() }; else -> null },
            subjectId = d.subjectId.ifBlank { null },
            studentIds = null,
            academicSessionId = d.academicSessionId,
            assignedDate = d.assignedDate,
            dueDate = d.dueDate.ifBlank { null },
            allottedMarks = d.allottedMarks.toDoubleOrNull(),
        )
        val saved = if (d.id == null) api.create(request) else api.update(d.id, request)
        mutable.value = mutable.value.copy(draft = null, selected = saved, notice = if (d.id == null) "Assignment created" else "Assignment updated")
        refresh()
    }

    fun publish() = run(busy = true) {
        val id = mutable.value.selected?.id ?: return@run
        mutable.value = mutable.value.copy(selected = api.publish(id), notice = "Assignment published")
        refresh()
    }

    fun archive() = run(busy = true) {
        val id = mutable.value.selected?.id ?: return@run
        api.archive(id)
        mutable.value = mutable.value.copy(selected = null, notice = "Assignment archived")
        refresh()
    }

    fun recordCompletion(studentId: String, status: String, score: String, feedback: String) = run(busy = true) {
        val id = mutable.value.selected?.id ?: return@run
        api.recordCompletion(id, studentId, RecordCompletionRequest(status, score.toDoubleOrNull(), feedback.ifBlank { null }))
        mutable.value = mutable.value.copy(
            roster = if (mutable.value.can("ASSIGNMENT_TRACK")) api.roster(id, null, 0).content else mutable.value.roster,
            stats = if (mutable.value.can("ASSIGNMENT_TRACK")) api.stats(id) else mutable.value.stats,
            notice = "Tracking updated"
        )
        refresh()
    }

    fun clearNotice() { mutable.value = mutable.value.copy(notice = null) }
}

private fun today(): String = ""
