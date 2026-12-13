package com.empuci.schoolmgt.feature.access.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class RoleDto(
    val id: String? = null,
    val organizationId: String? = null,
    val name: String? = null,
    val description: String? = null,
    val systemRole: Boolean? = null,
    val active: Boolean? = null,
    val permissionCodes: List<String>? = null
)

@Serializable
data class PermissionDto(
    val id: String? = null,
    val code: String? = null,
    val name: String? = null,
    val description: String? = null,
    val module: String? = null
)

@Serializable
data class AssignedRoleInfoDto(
    val id: String? = null,
    val name: String? = null,
    val description: String? = null,
    val systemRole: Boolean? = null
)

@Serializable
data class AssignmentResourceDto(
    val id: String? = null,
    val resourceType: String? = null,
    val resourceId: String? = null,
    val name: String? = null
)

@Serializable
data class UserRoleAssignmentDto(
    val id: String? = null,
    val role: AssignedRoleInfoDto? = null,
    val scopeType: String? = null,
    val branchId: String? = null,
    val branchName: String? = null,
    val resources: List<AssignmentResourceDto>? = null,
    val createdAt: String? = null
)

@Serializable
data class ResourceScopeRequest(
    val resourceType: String,
    val resourceId: String
)

@Serializable
data class RoleAssignRequest(
    val roleId: String,
    val scopeType: String,
    val branchId: String? = null,
    val temporaryPassword: String? = null,
    val resourceScopes: List<ResourceScopeRequest> = emptyList()
)

@Serializable
data class RoleUpsertRequest(
    val name: String,
    val description: String? = null,
    val permissionCodes: List<String>
)

@Serializable
data class StaffCreateRequest(
    val email: String,
    val firstName: String,
    val lastName: String,
    val otherNames: String? = null,
    val phone: String? = null,
    val password: String? = null
)

@Serializable
data class StaffCreatedDto(
    val id: String? = null,
    val email: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val organizationId: String? = null
)

/** POST /users: targetRole is not currently applied by UserService.createUser(). */
@Serializable
data class UserCreateRequest(
    val email: String,
    val password: String,
    val firstName: String,
    val lastName: String,
    val otherNames: String? = null,
    val phone: String? = null,
    val targetRole: String? = null,
    val customFields: Map<String, JsonElement>? = null,
)

/** Never log/print this DTO; backend can include a temporaryPassword property. */
@Serializable
data class UserResponseDto(
    val id: String,
    val organizationId: String,
    val email: String,
    val firstName: String,
    val lastName: String,
    val otherNames: String? = null,
    val phone: String? = null,
    val temporaryPassword: String? = null,
    val isActive: Boolean? = null,
    val createdAt: String? = null,
    val customFields: Map<String, JsonElement>? = null,
)

/** Current-branch user edit only. Account enable/disable use dedicated endpoints. */
@Serializable
data class UserUpdateRequest(
    val firstName: String,
    val lastName: String,
    val otherNames: String? = null,
    val phone: String? = null,
    val email: String,
    val customFields: Map<String, JsonElement>? = null,
)

/** Spring Data may serialize paging fields under `page` (current backend). */
@Serializable
data class UsersPageMetadataDto(
    val size: Int = 20,
    val number: Int = 0,
    val totalElements: Long = 0,
    val totalPages: Int = 0
)

@Serializable
data class UsersPageDto(
    val content: List<UserResponseDto> = emptyList(),
    val page: UsersPageMetadataDto? = null,
    // Preserve compatibility if another endpoint returns the older flat format.
    val number: Int = 0,
    val size: Int = 20,
    val totalElements: Long = 0,
    val totalPages: Int = 0,
    val first: Boolean? = null,
    val last: Boolean? = null
) {
    val effectivePage: Int get() = page?.number ?: number
    val effectiveTotal: Long get() = page?.totalElements ?: totalElements
    val effectiveTotalPages: Int get() = page?.totalPages ?: totalPages
    val effectiveLast: Boolean get() = last ?: (effectivePage + 1 >= effectiveTotalPages)
}


/** UI labels mapped to server UUIDs; UUIDs must never be typed by end users. */
data class ResourceChoice(val id: String, val label: String)

@Serializable
internal data class ClassChoiceDto(val id: String? = null, val name: String? = null)

@Serializable
internal data class ClassSectionChoiceDto(
    val id: String? = null,
    val name: String? = null,
    val className: String? = null
)

@Serializable
internal data class SubjectChoiceDto(val id: String? = null, val name: String? = null)

@Serializable
internal data class StudentChoiceDto(
    val id: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val admissionNumber: String? = null
)

@Serializable
internal data class StudentChoicePageDto(val content: List<StudentChoiceDto> = emptyList())
