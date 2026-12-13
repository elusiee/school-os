package com.empuci.schoolmgt.feature.parentportal.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.feature.parents.data.LinkedChildDto
import com.empuci.schoolmgt.feature.parents.data.ParentApi
import com.empuci.schoolmgt.feature.parentportal.data.*
import com.empuci.schoolmgt.feature.parentportal.domain.ParentPortalRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

data class ParentPortalState(
    val branchId: String? = null,
    val permissions: Set<String> = emptySet(),
    val children: List<LinkedChildDto> = emptyList(),
    val childId: String? = null,
    val tab: String = "Timetable",
    val timetables: List<PersonalTimetableDto> = emptyList(),
    val assessments: List<AssessmentSessionDto> = emptyList(),
    val assignments: List<ParentAssignmentDto> = emptyList(),
    val selectedAssignment: ParentAssignmentDto? = null,
    val attachment: Pair<String, ByteArray>? = null,
    val settings: PublicScheduleSettingsDto? = null,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val notice: String? = null
) {
    fun can(code: String) = code in permissions
    val isParent get() = can("PARENT_PORTAL_VIEW")
    val canTimetable get() = can("TIMETABLE_VIEW")
    val canAssessments get() = can("ASSESSMENT_SCHEDULE_VIEW")
    val canAssignments get() = isParent
    val canManageTimetableAccess get() = can("TIMETABLE_MANAGE_PUBLIC_ACCESS")
    val canManageAssessmentAccess get() = can("ASSESSMENT_MANAGE_PUBLIC_ACCESS")
    val canManageFormAccess get() = can("FORM_MANAGE_PUBLIC_ACCESS")
    val childName get() = children.firstOrNull { it.studentProfileId == childId }?.displayName ?: "My schedule"
}

class ParentPortalViewModel(
    private val repository: ParentPortalRepository,
    private val childrenApi: ParentApi,
    private val sessionManager: SessionManager
) : ViewModel() {
    private val mutable = MutableStateFlow(ParentPortalState())
    val state = mutable.asStateFlow()
    private var work: Job? = null
    private var generation = 0

    init {
        viewModelScope.launch {
            combine(sessionManager.state, sessionManager.activeBranchId) { state, branch ->
                val session = (state as? SessionState.SignedIn)?.session
                branch to session?.let { PermissionEvaluator.visiblePermissionCodes(it, branch).toSet() }.orEmpty()
            }.distinctUntilChanged().collect { (branch, permissions) ->
                work?.cancel(); generation++
                mutable.value = ParentPortalState(branchId = branch, permissions = permissions)
                if (permissions.any {
                        it in setOf("PARENT_PORTAL_VIEW", "TIMETABLE_VIEW", "ASSESSMENT_SCHEDULE_VIEW",
                            "TIMETABLE_MANAGE_PUBLIC_ACCESS", "ASSESSMENT_MANAGE_PUBLIC_ACCESS")
                    }) refresh()
            }
        }
    }

    private fun run(task: suspend () -> Unit) {
        if (mutable.value.loading || mutable.value.busy) return
        val token = generation
        mutable.value = mutable.value.copy(loading = true, error = null)
        work = viewModelScope.launch {
            try {
                task()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (token == generation) mutable.value = mutable.value.copy(error = e.message ?: "Request failed")
            } finally {
                if (token == generation) mutable.value = mutable.value.copy(loading = false)
            }
        }
    }

    fun refresh(initialChildId: String? = null, initialTab: String = "Timetable") = run {
        val s = mutable.value
        // The child list is relationship-scoped and refused for staff accounts.
        val rows = if (s.isParent) childrenApi.myChildren(SchoolRequestScope.ORGANIZATION) else emptyList()
        mutable.value = mutable.value.copy(children = rows)
        // Parent portals are organization-scoped; adopt a linked child's campus so
        // the branch-scoped /me/* schedules can be read.
        if (s.branchId == null && s.isParent) {
            val campus = rows.firstNotNullOfOrNull { it.branchId }
            if (campus != null) {
                sessionManager.usePortalCampus(campus)
                return@run
            }
        }
        val preferredChild = initialChildId?.takeIf { id -> rows.any { it.studentProfileId == id } }
        val nextChildId = preferredChild ?: s.childId
        val nextTab = initialTab.takeIf { it in setOf("Timetable", "Assessments", "Assignments") } ?: s.tab
        mutable.value = mutable.value.copy(childId = nextChildId, tab = nextTab)
        if (nextChildId == null) {
            if (s.canTimetable || s.canAssessments) loadOwn()
        } else {
            loadChild(nextChildId)
        }
        if (s.canManageTimetableAccess || s.canManageAssessmentAccess || s.canManageFormAccess) {
            mutable.value = mutable.value.copy(settings = repository.publicSettings())
        }
    }

    private suspend fun loadOwn() {
        val s = mutable.value
        val timetables = if (s.canTimetable) repository.myTimetable() else emptyList()
        val assessments = if (s.canAssessments) repository.myAssessments(null, null, null) else emptyList()
        val invigilation = if (s.canAssessments && !s.isParent) repository.myInvigilation(null, null) else emptyList()
        mutable.value = mutable.value.copy(
            timetables = timetables,
            assessments = if (invigilation.isEmpty()) assessments else assessments + invigilation
        )
    }

    private suspend fun loadChild(childId: String) {
        val s = mutable.value
        mutable.value = mutable.value.copy(
            timetables = if (s.canTimetable) repository.childTimetable(childId) else emptyList(),
            assessments = if (s.canAssessments) repository.childAssessments(childId, null, null).sessions else emptyList(),
            assignments = if (s.isParent) repository.assignments(childId) else emptyList()
        )
    }

    fun selectChild(id: String) = run {
        require(mutable.value.children.any { it.studentProfileId == id }) { "Choose a linked child" }
        mutable.value = mutable.value.copy(
            childId = id, tab = "Timetable", selectedAssignment = null,
            timetables = emptyList(), assessments = emptyList(), assignments = emptyList()
        )
        loadChild(id)
    }

    fun selectMySchedule() = run {
        mutable.value = mutable.value.copy(
            childId = null, tab = "Timetable", selectedAssignment = null,
            timetables = emptyList(), assessments = emptyList(), assignments = emptyList()
        )
        loadOwn()
    }

    fun selectTab(tab: String) { if (!mutable.value.loading && !mutable.value.busy) mutable.value = mutable.value.copy(tab = tab) }

    fun openAssignment(id: String) = run {
        val child = mutable.value.childId ?: error("Choose a child first")
        val cached = mutable.value.assignments.firstOrNull { it.id == id }
        require(cached != null) { "Assignment is no longer available" }
        mutable.value = mutable.value.copy(selectedAssignment = repository.assignmentDetail(child, id))
    }

    fun closeAssignment() { mutable.value = mutable.value.copy(selectedAssignment = null) }

    fun downloadAttachment(assetId: String, fileName: String) = run {
        val child = mutable.value.childId ?: error("Choose a child first")
        val assignment = mutable.value.selectedAssignment?.id ?: error("Open an assignment first")
        mutable.value = mutable.value.copy(attachment = fileName to repository.attachment(child, assignment, assetId))
    }

    fun clearAttachment() { mutable.value = mutable.value.copy(attachment = null) }
    fun clearNotice() { mutable.value = mutable.value.copy(notice = null) }

    fun loadSettings() = run {
        mutable.value = mutable.value.copy(settings = repository.publicSettings())
    }

    fun saveTimetableAccess(enabled: Boolean, showTeachers: Boolean, showRooms: Boolean, indexing: Boolean) = run {
        mutable.value = mutable.value.copy(
            settings = repository.updateTimetableSettings(enabled, showTeachers, showRooms, indexing),
            notice = "Public timetable access saved"
        )
    }

    fun saveAssessmentAccess(enabled: Boolean, showInvigilators: Boolean, showVenues: Boolean, indexing: Boolean) = run {
        mutable.value = mutable.value.copy(
            settings = repository.updateAssessmentSettings(enabled, showInvigilators, showVenues, indexing),
            notice = "Public assessment access saved"
        )
    }

    fun saveFormAccess(enabled: Boolean) = run {
        mutable.value = mutable.value.copy(
            settings = repository.updateFormSettings(enabled),
            notice = "Public form access saved"
        )
    }
}
