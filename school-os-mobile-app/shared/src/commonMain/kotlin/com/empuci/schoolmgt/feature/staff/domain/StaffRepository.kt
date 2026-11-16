package com.empuci.schoolmgt.feature.staff.domain

import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.feature.staff.data.*

interface StaffRepository {
    suspend fun list(scope: SchoolRequestScope, page: Int): StaffPage
    suspend fun userAssignments(scope: SchoolRequestScope, userId: String): List<StaffUserRoleAssignmentDto>
    suspend fun revokeUserRole(scope: SchoolRequestScope, userId: String, assignmentId: String)
    suspend fun roles(scope: SchoolRequestScope): List<StaffRoleChoiceDto>
    suspend fun create(scope: SchoolRequestScope, request: StaffCreateRequest): StaffMemberDto
    suspend fun update(scope: SchoolRequestScope, id: String, request: StaffUpdateRequest): StaffMemberDto
    suspend fun deactivate(scope: SchoolRequestScope, id: String): StaffMemberDto
    suspend fun assignRole(scope: SchoolRequestScope, id: String, request: StaffRoleAssignmentRequest): StaffRoleAssignmentResponse
}

class StaffRepositoryImpl(private val api: StaffApi) : StaffRepository {
    override suspend fun list(scope: SchoolRequestScope, page: Int) = api.list(scope, page)
    override suspend fun userAssignments(scope: SchoolRequestScope, userId: String) = api.userAssignments(scope, userId)
    override suspend fun revokeUserRole(scope: SchoolRequestScope, userId: String, assignmentId: String) =
        api.revokeUserRole(scope, userId, assignmentId)
    override suspend fun roles(scope: SchoolRequestScope) = api.roles(scope)
    override suspend fun create(scope: SchoolRequestScope, request: StaffCreateRequest) = api.create(scope, request)
    override suspend fun update(scope: SchoolRequestScope, id: String, request: StaffUpdateRequest) = api.update(scope, id, request)
    override suspend fun deactivate(scope: SchoolRequestScope, id: String) = api.deactivate(scope, id)
    override suspend fun assignRole(scope: SchoolRequestScope, id: String, request: StaffRoleAssignmentRequest) = api.assignRole(scope, id, request)
}
