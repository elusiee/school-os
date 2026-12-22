package com.empuci.schoolmgt.feature.access.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.feature.access.data.model.*
import com.empuci.schoolmgt.feature.access.domain.AccessRepository
import com.empuci.schoolmgt.feature.forms.data.FormDetailDto
import com.empuci.schoolmgt.feature.forms.data.activeFields
import kotlinx.serialization.json.JsonElement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AccessAdminState(
    val busy: Boolean = false,
    val roles: List<RoleDto> = emptyList(),
    val resourceChoices: List<ResourceChoice> = emptyList(),
    val resourceChoicesType: String? = null,
    val resourceChoicesScope: SchoolRequestScope? = null,
    val resourceError: String? = null,
    val createdUser: UserResponseDto? = null,
    val updatedUser: UserResponseDto? = null,
    /** Sensitive: only held in memory until explicitly dismissed or navigation changes. */
    val oneTimePassword: String? = null,
    val passwordResetUserId: String? = null,
    val permissions: List<PermissionDto> = emptyList(),
    val customUserForm: FormDetailDto? = null,
    val customUserValues: Map<String, JsonElement> = emptyMap(),
    val assignments: List<UserRoleAssignmentDto> = emptyList(),
    val effectiveAssignments: List<UserRoleAssignmentDto>? = null,
    val effectiveUserId: String? = null,
    val loadedUserId: String? = null,
    val createdStaffId: String? = null,
    val createdUserId: String? = null,
    val users: List<UserResponseDto> = emptyList(),
    val usersPage: Int = 0,
    val usersLastPage: Boolean = true,
    val usersTotal: Long = 0,
    val usersSearch: String = "",
    val error: String? = null,
    val message: String? = null
)

class AccessAdminViewModel(private val repository: AccessRepository) : ViewModel() {
    private val _state = MutableStateFlow(AccessAdminState())
    val state = _state.asStateFlow()

    // Updated whenever the Access screen's selected branch changes.
    private var currentScope: SchoolRequestScope = SchoolRequestScope.ORGANIZATION

    private fun runTask(block: suspend () -> Unit) = viewModelScope.launch {
        if (_state.value.busy) return@launch
        _state.value = _state.value.copy(busy = true, error = null, message = null)
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = _state.value.copy(error = e.message ?: "Request failed")
        } finally {
            _state.value = _state.value.copy(busy = false)
        }
    }

    fun loadInitial(
        loadRoles: Boolean,
        loadPermissions: Boolean,
        loadUsers: Boolean,
        scope: SchoolRequestScope
    ) = runTask {
        currentScope = scope
        // A forbidden/unavailable role catalog must not hide an authorized user directory.
        val errors = mutableListOf<String>()
        val roleList = if (loadRoles) try {
            repository.roles(scope)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errors.add("Roles: ${e.message ?: "Unable to load"}")
            emptyList()
        } else emptyList()
        val customForm = try {
            repository.userRegistrationForm()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errors.add("Additional information: ${e.message ?: "Unable to load"}")
            null
        }
        val permissionList = if (loadPermissions) try {
            repository.permissions(scope)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errors.add("Permissions: ${e.message ?: "Unable to load"}")
            emptyList()
        } else emptyList()
        val page = if (loadUsers) try {
            repository.users(0, "", scope)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errors.add("Users: ${e.message ?: "Unable to load"}")
            null
        } else null
        _state.value = _state.value.copy(
            roles = roleList,
            permissions = permissionList,
            customUserForm = customForm,
            users = page?.content.orEmpty(),
            usersPage = 0,
            usersLastPage = page?.effectiveLast ?: true,
            usersTotal = page?.effectiveTotal ?: 0,
            usersSearch = "",
            loadedUserId = null,
            updatedUser = null,
            oneTimePassword = null,
            passwordResetUserId = null,
            assignments = emptyList(),
            error = errors.joinToString("; ").ifBlank { null }
        )
    }

    fun loadUsers(search: String, scope: SchoolRequestScope, nextPage: Boolean = false) = runTask {
        val cleanSearch = if (scope == SchoolRequestScope.ACTIVE_BRANCH) "" else search.trim()
        val requestedPage = if (nextPage) _state.value.usersPage + 1 else 0
        val page = repository.users(requestedPage, cleanSearch, scope)
        _state.value = _state.value.copy(
            users = if (nextPage) (_state.value.users + page.content).distinctBy { it.id } else page.content,
            usersPage = page.effectivePage,
            usersLastPage = page.effectiveLast,
            usersTotal = page.effectiveTotal,
            usersSearch = cleanSearch
        )
    }

    private fun customPayload(): Map<String, JsonElement>? {
        val form = _state.value.customUserForm ?: return null
        val out = mutableMapOf<String, JsonElement>()
        activeFields(form.fields).forEach { field ->
            _state.value.customUserValues[field.key]?.let { out[field.key] = it }
        }
        return out.takeIf { it.isNotEmpty() }
    }

    fun setCustomUserValue(key: String, value: JsonElement) {
        _state.value = _state.value.copy(customUserValues = _state.value.customUserValues + (key to value))
    }

    fun clearCustomUserValue(key: String) {
        _state.value = _state.value.copy(customUserValues = _state.value.customUserValues - key)
    }

    fun clearCustomUserValues() { _state.value = _state.value.copy(customUserValues = emptyMap()) }

    fun createUser(request: UserCreateRequest, scope: SchoolRequestScope) = runTask {
        _state.value = _state.value.copy(createdUserId = null, createdUser = null)
        val created = repository.createUser(request.copy(customFields = customPayload()), scope)
        _state.value = _state.value.copy(
            createdUserId = created.id,
            createdUser = created,
            message = "Account created. Assign access separately; the account has no new role yet."
        )
        clearCustomUserValues()
    }

    fun clearSensitiveResult() {
        _state.value = _state.value.copy(oneTimePassword = null, passwordResetUserId = null)
    }

    /** Use the precise endpoint for the UI context; backend enforces permissions and tenant isolation. */
    fun editUserProfile(userId: String, request: UserUpdateRequest, scope: SchoolRequestScope) = runTask {
        require(request.firstName.isNotBlank() && request.lastName.isNotBlank()) { "First and last name are required." }
        require(request.email.contains('@')) { "Enter a valid email address." }
        val withCustom = request.copy(customFields = customPayload())
        val response = when (scope) {
            SchoolRequestScope.ORGANIZATION -> repository.updateUserInOrganization(userId, withCustom)
            SchoolRequestScope.ACTIVE_BRANCH -> repository.updateUserInCurrentBranch(userId, withCustom)
        }
        _state.value = _state.value.copy(
            updatedUser = response,
            users = _state.value.users.map { if (it.id == userId) response else it },
            message = "Profile changes saved."
        )
    }

    fun setUserEnabled(userId: String, enabled: Boolean, scope: SchoolRequestScope) = runTask {
        val response = repository.setUserEnabled(userId, enabled, scope)
        _state.value = _state.value.copy(
            updatedUser = response,
            users = _state.value.users.map { if (it.id == userId) response else it },
            message = if (enabled) "Account enabled." else "Account disabled."
        )
    }

    fun archiveUser(userId: String, scope: SchoolRequestScope) = runTask {
        repository.archiveUser(userId, scope)
        val refreshed = runCatching { repository.user(userId, scope) }.getOrNull()
        _state.value = _state.value.copy(
            updatedUser = refreshed ?: _state.value.updatedUser,
            users = if (refreshed != null) _state.value.users.map { if (it.id == userId) refreshed else it } else _state.value.users,
            message = "User archived."
        )
    }

    fun restoreUser(userId: String, scope: SchoolRequestScope) = runTask {
        repository.restoreUser(userId, scope)
        val refreshed = runCatching { repository.user(userId, scope) }.getOrNull()
        _state.value = _state.value.copy(
            updatedUser = refreshed ?: _state.value.updatedUser,
            users = if (refreshed != null) _state.value.users.map { if (it.id == userId) refreshed else it } else _state.value.users,
            message = "User restored."
        )
    }

    fun resetUserPassword(userId: String, scope: SchoolRequestScope) = runTask {
        _state.value = _state.value.copy(oneTimePassword = null, passwordResetUserId = null)
        val response = repository.resetUserPassword(userId, scope)
        // The backend may return a temporaryPassword; never persist or print it.
        _state.value = _state.value.copy(
            oneTimePassword = response.temporaryPassword?.takeIf { it.isNotBlank() },
            passwordResetUserId = userId,
            message = if (response.temporaryPassword.isNullOrBlank())
                "Password reset requested. No temporary password was returned."
            else "Password reset completed. Share the temporary password privately."
        )
    }

    fun loadCatalog(loadRoles: Boolean, loadPermissions: Boolean) = runTask {
        val roles = if (loadRoles) repository.roles(currentScope) else emptyList()
        val permissions = if (loadPermissions) repository.permissions(currentScope) else emptyList()
        _state.value = _state.value.copy(roles = roles, permissions = permissions)
    }

    fun loadUserProfile(userId: String, scope: SchoolRequestScope) = runTask {
        val user = repository.user(userId, scope)
        _state.value = _state.value.copy(updatedUser = user, users = _state.value.users.map { if (it.id == userId) user else it })
    }
    fun loadEffectiveAssignments(userId: String, scope: SchoolRequestScope) = runTask {
        val result = repository.effectiveAssignments(userId, scope)
        _state.value = _state.value.copy(effectiveAssignments = result, effectiveUserId = userId)
    }

    fun loadUserAssignments(userId: String, scope: SchoolRequestScope) = runTask {
        val clean = userId.trim()
        val result = repository.userAssignments(clean, scope)
        _state.value = _state.value.copy(loadedUserId = clean, assignments = result)
    }

    fun loadResourceChoices(type: String, query: String, scope: SchoolRequestScope) = runTask {
        try {
            val choices = repository.resourceChoices(type, query, scope)
            _state.value = _state.value.copy(resourceChoices = choices, resourceChoicesType = type, resourceChoicesScope = scope, resourceError = null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = _state.value.copy(
                resourceChoices = emptyList(),
                resourceChoicesType = type, resourceChoicesScope = scope,
                resourceError = "Cannot load ${type.replace('_', ' ').lowercase()} names in this context."
            )
        }
    }

    fun clearUserAssignments() {
        _state.value = _state.value.copy(loadedUserId = null, assignments = emptyList(), effectiveAssignments = null, effectiveUserId = null)
    }

    fun assignRole(userId: String, request: RoleAssignRequest, scope: SchoolRequestScope) = runTask {
        val created = repository.assign(userId.trim(), request, scope)
        val updated = if (_state.value.loadedUserId == userId.trim()) {
            _state.value.assignments + created
        } else emptyList()
        _state.value = _state.value.copy(
            loadedUserId = userId.trim(), assignments = updated,
            message = "Role assignment created. Reload to verify server state."
        )
    }

    fun revokeRole(userId: String, assignmentId: String, scope: SchoolRequestScope) = runTask {
        repository.revoke(userId.trim(), assignmentId, scope)
        _state.value = _state.value.copy(
            loadedUserId = userId.trim(),
            assignments = _state.value.assignments.filterNot { it.id == assignmentId },
            message = "Role assignment revoked. Reload to verify server state."
        )
    }

    fun createCustomRole(name: String, description: String, codes: Set<String>) = runTask {
        repository.createRole(
            RoleUpsertRequest(
                name = name.trim(),
                description = description.trim().ifBlank { null },
                permissionCodes = codes.sorted()
            ),
            currentScope
        )
        _state.value = _state.value.copy(
            roles = repository.roles(currentScope),
            message = "Custom role created. Assign it to users explicitly."
        )
    }

    fun saveRole(role: RoleDto, name: String, description: String, codes: Set<String>) = runTask {
        require(role.active != false) { "Archived roles cannot be edited." }
        require(role.name != "SCHOOL_OWNER") { "The School Owner role is protected." }
        val roleId = requireNotNull(role.id) { "Role ID is missing" }
        // The server must enforce this too. Built-in role metadata is immutable.
        val roleName = if (role.systemRole == true) role.name.orEmpty() else name.trim()
        require(roleName.isNotBlank()) { "Role name is required." }
        val roleDescription = if (role.systemRole == true) role.description
                              else description.trim().ifBlank { null }
        // Optimistic-concurrency check: refuse to overwrite permissions someone else changed since this role was opened.
        val latest = repository.role(roleId, currentScope)
        if (latest.active == false || latest.permissionCodes.orEmpty().toSet() != role.permissionCodes.orEmpty().toSet()) {
            _state.value = _state.value.copy(roles = repository.roles(currentScope))
            error("This role was changed by someone else. Review the refreshed role before saving again.")
        }
        repository.updateRole(
            roleId,
            RoleUpsertRequest(
                name = roleName,
                description = roleDescription,
                permissionCodes = codes.sorted()
            ),
            currentScope
        )
        _state.value = _state.value.copy(
            roles = repository.roles(currentScope),
            message = "Role permissions updated. Affected users may need to sign in again."
        )
    }

    fun archiveCustomRole(role: RoleDto) = runTask {
        require(role.systemRole == false && role.active != false) { "Only active custom roles can be archived." }
        val roleId = requireNotNull(role.id) { "Role ID is missing" }
        repository.archiveRole(roleId, currentScope)
        _state.value = _state.value.copy(
            roles = repository.roles(currentScope),
            message = "Role archived. Check existing user assignments for this role."
        )
    }

    fun createStaff(request: StaffCreateRequest, scope: SchoolRequestScope) = runTask {
        val response = repository.createStaff(request, scope)
        _state.value = _state.value.copy(
            createdStaffId = response.id,
            message = "Staff account created. Assign access separately using its user ID."
        )
    }
}
