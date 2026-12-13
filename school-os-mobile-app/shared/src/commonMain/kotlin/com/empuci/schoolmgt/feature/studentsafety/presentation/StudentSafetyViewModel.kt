package com.empuci.schoolmgt.feature.studentsafety.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.feature.gate.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/** Read-only class-teacher view. No gate movement or pickup mutation lives here. */
data class StudentSafetyState(
    val branchId: String? = null,
    val permissions: Set<String> = emptySet(),
    val dashboard: GateDashboardDto? = null,
    val campus: List<GateCampusEntryDto> = emptyList(),
    val late: List<GateEventDto> = emptyList(),
    val activity: GateActivityPageDto = GateActivityPageDto(),
    val pickups: GatePickupReportPageDto = GatePickupReportPageDto(),
    val search: String = "",
    val loading: Boolean = false,
    val error: String? = null,
) {
    fun can(code: String) = code in permissions
    val canCampus get() = can("GATE_CAMPUS_VIEW")
    val canHistory get() = can("GATE_HISTORY_VIEW")
    val canReports get() = can("GATE_REPORT_VIEW")
    val hasAccess get() = canCampus || canHistory || canReports
}

class StudentSafetyViewModel(
    private val api: GateApi,
    private val sessionManager: SessionManager,
) : ViewModel() {
    private val mutable = MutableStateFlow(StudentSafetyState())
    val state: StateFlow<StudentSafetyState> = mutable.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            combine(sessionManager.state, sessionManager.activeBranchId) { st, branch ->
                val session = (st as? SessionState.SignedIn)?.session
                branch to session?.let { PermissionEvaluator.visiblePermissionCodes(it, branch).toSet() }.orEmpty()
            }.distinctUntilChanged().collect { (branch, permissions) ->
                job?.cancel()
                mutable.value = StudentSafetyState(branchId = branch, permissions = permissions)
                if (permissions.any { it in setOf("GATE_CAMPUS_VIEW", "GATE_HISTORY_VIEW", "GATE_REPORT_VIEW") }) refresh()
            }
        }
    }

    fun setSearch(value: String) { mutable.value = mutable.value.copy(search = value) }

    fun refresh() {
        if (mutable.value.loading) return
        val s = mutable.value
        if (s.branchId == null) {
            mutable.value = s.copy(error = "Select a campus to view student safety.")
            return
        }
        job?.cancel()
        mutable.value = s.copy(loading = true, error = null)
        job = viewModelScope.launch {
            try {
                val query = mutable.value.search.trim().ifBlank { null }
                val dashboard = if (s.canCampus) runCatching { api.dashboard() }.getOrNull() else null
                val campus = if (s.canCampus) runCatching { api.campus(search = query) }.getOrDefault(emptyList()) else emptyList()
                val late = if (s.canHistory) runCatching { api.lateArrivals() }.getOrDefault(emptyList()) else emptyList()
                val activity = if (s.canHistory) runCatching { api.activity(search = query) }.getOrDefault(GateActivityPageDto()) else GateActivityPageDto()
                val pickups = if (s.canReports) runCatching { api.pickupReport(search = query) }.getOrDefault(GatePickupReportPageDto()) else GatePickupReportPageDto()
                mutable.value = mutable.value.copy(loading = false, dashboard = dashboard, campus = campus,
                    late = late, activity = activity, pickups = pickups)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                mutable.value = mutable.value.copy(loading = false, error = e.message ?: "Could not load student safety data.")
            }
        }
    }

    fun clearError() { mutable.value = mutable.value.copy(error = null) }
}
