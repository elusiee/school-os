package com.empuci.schoolmgt.feature.staff.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.feature.staff.data.*
import com.empuci.schoolmgt.feature.staff.domain.StaffRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class StaffUiState(
    val branchId: String? = null,
    val canView: Boolean = false,
    val canCreate: Boolean = false,
    val canEdit: Boolean = false,
    val canDeactivate: Boolean = false,
    val canAssignRole: Boolean = false,
    val canAssignOrganizationRole: Boolean = false,
    val canReadRoles: Boolean = false,
    val canRevokeRole: Boolean = false,
    val canRevokeOrganizationRole: Boolean = false,
    val assignmentsForStaffId: String? = null,
    val assignments: List<StaffUserRoleAssignmentDto> = emptyList(),
    val assignmentsLoading: Boolean = false,
    val assignmentsLoaded: Boolean = false,
    val assignmentsError: String? = null,
    val people: List<StaffMemberDto> = emptyList(),
    val roleChoices: List<StaffRoleChoiceDto> = emptyList(),
    val rolesLoaded: Boolean = false,
    val page: Int = -1,
    val hasMore: Boolean = false,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val createdStaffId: String? = null
)

class StaffViewModel(
    private val repository: StaffRepository,
    private val sessionManager: SessionManager
) : ViewModel() {
    private val _state = MutableStateFlow(StaffUiState())
    val state = _state.asStateFlow()
    private var loadingJob: Job? = null
    private var mutationJob: Job? = null
    private var rolesJob: Job? = null
    private var assignmentsJob: Job? = null

    init {
        viewModelScope.launch {
            sessionManager.activeBranchId.collect { branchId ->
                loadingJob?.cancel()
                mutationJob?.cancel()
                rolesJob?.cancel()
                assignmentsJob?.cancel()
                val signedIn = (sessionManager.state.value as? SessionState.SignedIn)?.session
                val visible = signedIn?.let { PermissionEvaluator.visiblePermissionCodes(it, branchId).toSet() }
                    ?: emptySet()
                val organizationPermissions = signedIn?.let { session ->
                    session.user.assignments.filter { assignment ->
                        assignment.scope.type == "ORGANIZATION" &&
                            assignment.scope.organization?.id == session.user.organizationId
                    }.flatMap { it.permissions }.toSet()
                } ?: emptySet()
                _state.value = StaffUiState(
                    branchId = branchId,
                    canView = "STAFF_VIEW" in visible,
                    canCreate = "STAFF_CREATE" in visible,
                    canEdit = "STAFF_UPDATE" in visible,
                    canDeactivate = "STAFF_DELETE" in visible,
                    canAssignRole = "STAFF_ASSIGN_ROLE" in visible,
                    canAssignOrganizationRole = "STAFF_ASSIGN_ROLE" in organizationPermissions,
                    canReadRoles = "ROLE_VIEW" in visible,
                    canRevokeRole = "ROLE_REVOKE" in visible,
                    canRevokeOrganizationRole = "ROLE_REVOKE" in organizationPermissions
                )
                if (_state.value.canView) refresh() else {
                    _state.value = _state.value.copy(error = "Staff viewing isn't granted in this context.")
                }
            }
        }
    }

    private fun scope(): SchoolRequestScope =
        if (_state.value.branchId == null) SchoolRequestScope.ORGANIZATION
        else SchoolRequestScope.ACTIVE_BRANCH

    fun clearFeedback() { _state.value = _state.value.copy(error = null, message = null) }

    fun refresh() {
        loadingJob?.cancel()
        val requestScope = scope()
        loadingJob = viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null, page = -1, hasMore = false)
            try {
                val result = repository.list(requestScope, 0)
                _state.value = _state.value.copy(
                    loading = false, people = result.people.distinctBy { it.id },
                    page = 0, hasMore = result.hasMore
                )
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(loading = false, error = "Staff list: ${e.message ?: "Request failed"}")
            }
        }
    }

    fun loadMore() {
        val snapshot = _state.value
        if (!snapshot.hasMore || snapshot.loading || snapshot.busy) return
        val requestScope = scope()
        loadingJob?.cancel()
        loadingJob = viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null)
            try {
                val result = repository.list(requestScope, snapshot.page + 1)
                _state.value = _state.value.copy(
                    people = (snapshot.people + result.people).distinctBy { it.id },
                    page = snapshot.page + 1, hasMore = result.hasMore, loading = false
                )
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(loading = false, error = e.message ?: "Unable to load more staff")
            }
        }
    }

    fun loadRoles() {
        if (!_state.value.canAssignRole || !_state.value.canReadRoles || _state.value.rolesLoaded) return
        rolesJob?.cancel()
        val requestScope = scope()
        rolesJob = viewModelScope.launch {
            try {
                val roles = repository.roles(requestScope)
                _state.value = _state.value.copy(
                    roleChoices = roles.filter { it.id != null && it.active != false }.sortedBy { it.name },
                    rolesLoaded = true
                )
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(error = "Roles: ${e.message ?: "Request failed"}")
            }
        }
    }

    /** Uses documented GET /users/{userId}/roles. Reload after granting/revoking access. */
    fun loadAssignments(staffUserId: String, force: Boolean = false) {
        val snapshot = _state.value
        if (!snapshot.canView || !snapshot.canReadRoles) return
        if (!force && snapshot.assignmentsForStaffId == staffUserId &&
            (snapshot.assignmentsLoaded || snapshot.assignmentsLoading)) return
        assignmentsJob?.cancel()
        val requestScope = scope()
        _state.value = _state.value.copy(
            assignmentsForStaffId = staffUserId,
            assignments = emptyList(),
            assignmentsLoading = true,
            assignmentsLoaded = false,
            assignmentsError = null
        )
        assignmentsJob = viewModelScope.launch {
            try {
                val result = repository.userAssignments(requestScope, staffUserId)
                if (_state.value.assignmentsForStaffId == staffUserId) {
                    _state.value = _state.value.copy(
                        assignments = result,
                        assignmentsLoading = false,
                        assignmentsLoaded = true,
                        assignmentsError = null
                    )
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (_state.value.assignmentsForStaffId == staffUserId) {
                    _state.value = _state.value.copy(
                        assignmentsLoading = false,
                        assignmentsLoaded = false,
                        assignmentsError = "Could not load assignments: ${e.message ?: "Request failed"}"
                    )
                }
            }
        }
    }

    /** Also checked on the server. The UI never grants branch admins organization-level revoke. */
    fun canRevoke(assignment: StaffUserRoleAssignmentDto): Boolean {
        val current = _state.value
        if (!current.canRevokeRole || assignment.id.isNullOrBlank()) return false
        return when (assignment.scopeType) {
            "ORGANIZATION" -> current.canRevokeOrganizationRole
            "BRANCH" -> current.canRevokeOrganizationRole ||
                (current.branchId != null && current.branchId == assignment.branchId)
            else -> false
        }
    }

    fun revokeRole(staffUserId: String, assignmentId: String) {
        val current = _state.value
        if (current.busy || current.assignmentsForStaffId != staffUserId ||
            current.assignmentsLoading || !current.assignmentsLoaded) return
        val assignment = current.assignments.firstOrNull { it.id == assignmentId } ?: return
        if (!canRevoke(assignment)) {
            _state.value = current.copy(error = "This role assignment is outside your permitted scope.")
            return
        }
        val requestScope = scope()
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, error = null, message = null)
            try {
                repository.revokeUserRole(requestScope, staffUserId, assignmentId)
                _state.value = _state.value.copy(
                    busy = false,
                    assignments = _state.value.assignments.filterNot { it.id == assignmentId },
                    message = "Role assignment removed"
                )
                loadAssignments(staffUserId, force = true)
                refresh()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(
                    busy = false, error = "Cannot revoke role: ${e.message ?: "Request failed"}"
                )
            }
        }
    }

    private fun change(message: String, block: suspend (SchoolRequestScope) -> StaffMemberDto) {
        if (_state.value.busy) return
        mutationJob?.cancel()
        val requestScope = scope()
        mutationJob = viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, error = null, message = null)
            try {
                val result = block(requestScope)
                val updated = _state.value.people.toMutableList()
                val position = updated.indexOfFirst { it.id == result.id }
                if (position >= 0) updated[position] = result else updated.add(0, result)
                _state.value = _state.value.copy(
                    busy = false, people = updated,
                    createdStaffId = if (message == "Staff account created") result.id else null,
                    message = message
                )
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(busy = false, error = e.message ?: "Operation failed")
            }
        }
    }

    fun create(request: StaffCreateRequest) {
        if (!_state.value.canCreate) return
        change("Staff account created") { repository.create(it, request) }
    }

    fun update(id: String, request: StaffUpdateRequest) {
        if (!_state.value.canEdit) return
        change("Staff profile updated") { repository.update(it, id, request) }
    }

    fun deactivate(id: String) {
        if (!_state.value.canDeactivate) return
        change("Staff account deactivated") { repository.deactivate(it, id) }
    }

    fun assignRole(staffId: String, roleId: String, scopeType: String) {
        val current = _state.value
        if (!current.canAssignRole || current.busy) return
        if (scopeType == "ORGANIZATION" && !current.canAssignOrganizationRole) {
            _state.value = current.copy(error = "Organization-wide assignment is not permitted")
            return
        }
        if (scopeType == "BRANCH" && current.branchId == null) {
            _state.value = current.copy(error = "Select a campus for a branch role")
            return
        }
        val requestScope = scope()
        val body = StaffRoleAssignmentRequest(
            roleId = roleId, scopeType = scopeType,
            branchId = if (scopeType == "BRANCH") current.branchId else null
        )
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, error = null, message = null)
            try {
                repository.assignRole(requestScope, staffId, body)
                _state.value = _state.value.copy(busy = false, message = "Role assigned successfully")
                loadAssignments(staffId, force = true)
                refresh()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(busy = false, error = e.message ?: "Role assignment failed")
            }
        }
    }
}
