package com.empuci.schoolmgt.feature.access.data

import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.feature.access.data.model.*
import com.empuci.schoolmgt.feature.access.domain.AccessRepository

class AccessRepositoryImpl(private val api: AccessApi) : AccessRepository {
    override suspend fun user(userId: String, scope: SchoolRequestScope) = api.user(userId, scope)
    override suspend fun userRegistrationForm() = api.userRegistrationForm()
    override suspend fun effectiveAssignments(userId: String, scope: SchoolRequestScope) = api.effectiveAssignments(userId, scope)

    override suspend fun users(page: Int, search: String, scope: SchoolRequestScope) = api.users(page, search, scope)
    override suspend fun createUser(request: UserCreateRequest, scope: SchoolRequestScope) = api.createUser(request, scope)
    override suspend fun updateUserInCurrentBranch(userId: String, request: UserUpdateRequest) = api.updateUserInCurrentBranch(userId, request)
    override suspend fun updateUserInOrganization(userId: String, request: UserUpdateRequest) = api.updateUserInOrganization(userId, request)
    override suspend fun setUserEnabled(userId: String, enabled: Boolean, scope: SchoolRequestScope) = api.setUserEnabled(userId, enabled, scope)
    override suspend fun archiveUser(userId: String, scope: SchoolRequestScope) = api.archiveUser(userId, scope)
    override suspend fun restoreUser(userId: String, scope: SchoolRequestScope) = api.restoreUser(userId, scope)
    override suspend fun resetUserPassword(userId: String, scope: SchoolRequestScope) = api.resetUserPassword(userId, scope)
    override suspend fun roles(scope: SchoolRequestScope) = api.roles(scope)
    override suspend fun role(roleId: String, scope: SchoolRequestScope) = api.role(roleId, scope)
    override suspend fun permissions(scope: SchoolRequestScope) = api.permissions(scope)
    override suspend fun userAssignments(userId: String, scope: SchoolRequestScope) = api.userAssignments(userId, scope)
    override suspend fun assign(userId: String, request: RoleAssignRequest, scope: SchoolRequestScope) = api.assign(userId, request, scope)
    override suspend fun revoke(userId: String, assignmentId: String, scope: SchoolRequestScope) = api.revoke(userId, assignmentId, scope)
    override suspend fun createRole(request: RoleUpsertRequest, scope: SchoolRequestScope) = api.createRole(request, scope)
    override suspend fun updateRole(roleId: String, request: RoleUpsertRequest, scope: SchoolRequestScope) = api.updateRole(roleId, request, scope)
    override suspend fun archiveRole(roleId: String, scope: SchoolRequestScope) = api.archiveRole(roleId, scope)
    override suspend fun resourceChoices(type: String, search: String, scope: SchoolRequestScope) = api.resourceChoices(type, search, scope)
    override suspend fun createStaff(request: StaffCreateRequest, scope: SchoolRequestScope) = api.createStaff(request, scope)
}
