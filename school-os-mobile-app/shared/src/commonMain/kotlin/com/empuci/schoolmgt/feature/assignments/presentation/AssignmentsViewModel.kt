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
import com.empuci.schoolmgt.feature.assets.Asset
import com.empuci.schoolmgt.feature.assets.AssetRepository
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
    val classSectionIds: Set<String> = emptySet(),
    val assignedDate: String = "",
    val dueDate: String = "",
    val allottedMarks: String = "",
    val attachmentIds: List<String> = emptyList(),
    val attachmentNames: List<String> = emptyList(),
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
    val statusFilter: String = "",
    val search: String = "",
    val page: Int = 0,
    val hasMore: Boolean = false,
    val rosterPage: Int = 0,
    val rosterHasMore: Boolean = false,
    val rosterStatus: String = "",
    val rosterSearch: String = "",
    val attachment: Pair<String, ByteArray>? = null,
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
    private val assets: AssetRepository,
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
        if (s.can("ASSIGNMENT_VIEW")) loadList(reset = true)
        if (s.can("ASSIGNMENT_VIEW_REPORTS")) mutable.value = mutable.value.copy(overview = api.overview())
    }

    private suspend fun loadList(reset: Boolean) {
        val s = mutable.value
        val page = if (reset) 0 else s.page + 1
        val result = api.list(s.statusFilter.ifBlank { null }, s.search.ifBlank { null }, page)
        val rows = if (reset) result.content else s.rows + result.content
        mutable.value = mutable.value.copy(rows = rows, page = result.page.number, hasMore = result.page.number + 1 < result.page.totalPages)
    }

    fun loadMore() = run { if (mutable.value.hasMore) loadList(reset = false) }
    fun setSearch(value: String) { mutable.value = mutable.value.copy(search = value) }
    fun applyFilters(status: String) = run { mutable.value = mutable.value.copy(statusFilter = status); loadList(reset = true) }

    fun open(id: String) = run {
        val detail = api.detail(id)
        mutable.value = mutable.value.copy(selected = detail, roster = emptyList(), stats = null, rosterPage = 0, rosterHasMore = false)
        loadRoster(reset = true)
    }

    private suspend fun loadRoster(reset: Boolean) {
        val s = mutable.value
        val id = s.selected?.id ?: return
        if (!s.can("ASSIGNMENT_TRACK")) return
        val page = if (reset) 0 else s.rosterPage + 1
        val result = api.roster(id, s.rosterStatus.ifBlank { null }, page)
        val rowsAll = if (reset) result.content else s.roster + result.content
        val q = s.rosterSearch.trim().lowercase()
        val filtered = if (q.isBlank()) rowsAll else rowsAll.filter { e -> listOfNotNull(e.firstName,e.lastName,e.admissionNumber,e.classSectionName).joinToString(" ").lowercase().contains(q) }
        val stats = if (reset) api.stats(id) else s.stats
        mutable.value = mutable.value.copy(roster = filtered, stats = stats, rosterPage = result.page.number, rosterHasMore = result.page.number + 1 < result.page.totalPages)
    }

    fun loadMoreRoster() = run { if (mutable.value.rosterHasMore) loadRoster(reset = false) }
    fun setRosterStatus(value: String) = run { mutable.value = mutable.value.copy(rosterStatus = value); loadRoster(reset = true) }
    fun setRosterSearch(value: String) { mutable.value = mutable.value.copy(rosterSearch = value) }
    fun applyRosterSearch() = run { loadRoster(reset = true) }
    fun closeDetail() { mutable.value = mutable.value.copy(selected = null, roster = emptyList(), stats = null, rosterPage = 0, rosterHasMore = false, rosterSearch = "", rosterStatus = "", attachment = null) }

    fun startCreate() = run {
        ensureRefs()
        mutable.value = mutable.value.copy(draft = AssignmentDraft(
            academicSessionId = mutable.value.sessions.firstOrNull { it.isCurrent == true }?.id ?: mutable.value.sessions.firstOrNull()?.id.orEmpty(),
        ))
    }

    fun startEdit() = run {
        val d = mutable.value.selected ?: return@run
        ensureRefs()
        val sectionIds = d.targets.filter { it.targetType == "CLASS_SECTION" }.mapNotNull { it.targetId }.toSet()
        mutable.value = mutable.value.copy(draft = AssignmentDraft(
            id = d.id, title = d.title.orEmpty(), description = d.description.orEmpty(),
            assignmentType = d.assignmentType ?: "HOMEWORK", audience = d.audience ?: "CLASS_SECTION",
            academicSessionId = d.academicSessionId.orEmpty(), subjectId = d.subjectId.orEmpty(),
            classSectionIds = sectionIds,
            assignedDate = d.assignedDate.orEmpty(), dueDate = d.dueDate.orEmpty(),
            allottedMarks = d.allottedMarks.asText().orEmpty(),
            attachmentIds = d.attachments.mapNotNull { it.assetId },
            attachmentNames = d.attachments.map { it.fileName ?: "Attachment" },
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

    fun toggleSection(id: String) = updateDraft { d ->
        val next = d.classSectionIds.toMutableSet().apply { if (!add(id)) remove(id) }
        d.copy(classSectionIds = next)
    }

    fun uploadAttachment(fileName: String, bytes: ByteArray) = run(busy = true) {
        val mime = guessMime(fileName)
        val asset = assets.upload(fileName, mime, bytes, "DOCUMENT", fileName, mutable.value.branchId)
        mutable.value.draft?.let { d ->
            mutable.value = mutable.value.copy(draft = d.copy(attachmentIds = d.attachmentIds + asset.id, attachmentNames = d.attachmentNames + asset.name))
        }
        mutable.value = mutable.value.copy(notice = "Attachment uploaded")
    }

    fun removeAttachment(index: Int) = updateDraft { d ->
        d.copy(attachmentIds = d.attachmentIds.filterIndexed { i, _ -> i != index }, attachmentNames = d.attachmentNames.filterIndexed { i, _ -> i != index })
    }

    fun saveDraft() = run(busy = true) {
        val d = mutable.value.draft ?: return@run
        require(d.title.isNotBlank()) { "Title is required" }
        require(d.academicSessionId.isNotBlank()) { "Select an academic session" }
        require(d.assignedDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) { "Assigned date must be YYYY-MM-DD" }
        if (d.dueDate.isNotBlank()) require(d.dueDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) { "Due date must be YYYY-MM-DD" }
        if (d.allottedMarks.isNotBlank()) require(d.allottedMarks.toDoubleOrNull() != null && d.allottedMarks.toDouble() >= 0.0) { "Marks must be a valid number" }
        val request = AssignmentWriteRequest(
            title = d.title.trim(),
            description = d.description.trim().ifBlank { null },
            assignmentType = d.assignmentType,
            audience = d.audience,
            branchId = if (d.audience == "BRANCH") mutable.value.branchId else null,
            classId = d.classId.ifBlank { null },
            classSectionIds = when (d.audience) {
                "CLASS_SECTION", "SUBJECT", "CLASS_SECTIONS" -> d.classSectionIds.toList().ifEmpty { null }
                else -> null
            },
            subjectId = d.subjectId.ifBlank { null },
            studentIds = null,
            academicSessionId = d.academicSessionId,
            assignedDate = d.assignedDate,
            dueDate = d.dueDate.ifBlank { null },
            allottedMarks = d.allottedMarks.toDoubleOrNull(),
            attachmentAssetIds = d.attachmentIds.ifEmpty { null },
        )
        val saved = if (d.id == null) api.create(request) else api.update(d.id, request)
        mutable.value = mutable.value.copy(draft = null, selected = saved, notice = if (d.id == null) "Assignment created" else "Assignment updated")
        refresh()
        loadRoster(reset = true)
    }

    fun publish() = run(busy = true) {
        val id = mutable.value.selected?.id ?: return@run
        mutable.value = mutable.value.copy(selected = api.publish(id), notice = "Assignment published")
        refresh()
    }

    fun archive() = run(busy = true) {
        val id = mutable.value.selected?.id ?: return@run
        api.archive(id)
        mutable.value = mutable.value.copy(selected = null, roster = emptyList(), stats = null, notice = "Assignment archived")
        refresh()
    }

    fun recordCompletion(studentId: String, status: String, score: String, feedback: String) = run(busy = true) {
        val id = mutable.value.selected?.id ?: return@run
        api.recordCompletion(id, studentId, RecordCompletionRequest(status, score.toDoubleOrNull(), feedback.ifBlank { null }))
        loadRoster(reset = true)
        mutable.value = mutable.value.copy(notice = "Tracking updated")
        refresh()
    }

    fun openAttachment(name: String, assetId: String) = run(busy = true) {
        val assignmentId = mutable.value.selected?.id ?: return@run
        mutable.value = mutable.value.copy(attachment = name to api.attachmentContent(assignmentId, assetId))
    }
    fun clearAttachment() { mutable.value = mutable.value.copy(attachment = null) }
    fun clearNotice() { mutable.value = mutable.value.copy(notice = null) }
}

private fun guessMime(name: String): String = when {
    name.endsWith(".pdf", true) -> "application/pdf"
    name.endsWith(".png", true) -> "image/png"
    name.endsWith(".jpg", true) || name.endsWith(".jpeg", true) -> "image/jpeg"
    name.endsWith(".doc", true) -> "application/msword"
    name.endsWith(".docx", true) -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    else -> "application/octet-stream"
}
