package com.empuci.schoolmgt.feature.access.domain

import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.feature.access.data.model.*
import com.empuci.schoolmgt.feature.forms.data.FormDetailDto

interface AccessRepository {
    suspend fun user(userId: String, scope: SchoolRequestScope): UserResponseDto
    suspend fun userRegistrationForm(): FormDetailDto
    suspend fun effectiveAssignments(userId: String, scope: SchoolRequestScope): List<UserRoleAssignmentDto>
    suspend fun users(page: Int, search: String, scope: SchoolRequestScope): UsersPageDto
    suspend fun createUser(request: UserCreateRequest, scope: SchoolRequestScope): UserResponseDto
    suspend fun updateUserInCurrentBranch(userId: String, request: UserUpdateRequest): UserResponseDto
    suspend fun updateUserInOrganization(userId: String, request: UserUpdateRequest): UserResponseDto
    suspend fun setUserEnabled(userId: String, enabled: Boolean, scope: SchoolRequestScope): UserResponseDto
    suspend fun archiveUser(userId: String, scope: SchoolRequestScope)
    suspend fun restoreUser(userId: String, scope: SchoolRequestScope)
    suspend fun resetUserPassword(userId: String, scope: SchoolRequestScope): UserResponseDto
    suspend fun roles(scope: SchoolRequestScope): List<RoleDto>
    suspend fun role(roleId: String, scope: SchoolRequestScope): RoleDto
    suspend fun permissions(scope: SchoolRequestScope): List<PermissionDto>
    suspend fun userAssignments(userId: String, scope: SchoolRequestScope): List<UserRoleAssignmentDto>
    suspend fun assign(userId: String, request: RoleAssignRequest, scope: SchoolRequestScope): UserRoleAssignmentDto
    suspend fun revoke(userId: String, assignmentId: String, scope: SchoolRequestScope)
    suspend fun createRole(request: RoleUpsertRequest, scope: SchoolRequestScope): RoleDto
    suspend fun updateRole(roleId: String, request: RoleUpsertRequest, scope: SchoolRequestScope): RoleDto
    suspend fun archiveRole(roleId: String, scope: SchoolRequestScope)
    suspend fun resourceChoices(type: String, search: String, scope: SchoolRequestScope): List<ResourceChoice>
    suspend fun createStaff(request: StaffCreateRequest, scope: SchoolRequestScope): StaffCreatedDto
}
