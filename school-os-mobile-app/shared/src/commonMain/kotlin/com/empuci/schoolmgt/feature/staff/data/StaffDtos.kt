package com.empuci.schoolmgt.feature.staff.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class StaffMemberDto(
    val id: String? = null,
    val organizationId: String? = null,
    val email: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val otherNames: String? = null,
    val phone: String? = null,
    val active: Boolean? = null,
    val roles: List<String>? = null,
    val createdAt: String? = null
) {
    val displayName: String
        get() = listOfNotNull(firstName, lastName).filter { it.isNotBlank() }
            .joinToString(" ").ifBlank { email ?: "Unnamed staff" }
}

@Serializable
data class StaffCreateRequest(
    val email: String,
    val firstName: String,
    val lastName: String,
    val otherNames: String? = null,
    val phone: String? = null,
    val password: String,
    val customFields: Map<String, JsonElement>? = null
)

@Serializable
data class StaffUpdateRequest(
    val firstName: String,
    val lastName: String,
    val otherNames: String? = null,
    val phone: String? = null
)

@Serializable
data class StaffRoleChoiceDto(
    val id: String? = null,
    val name: String? = null,
    val active: Boolean? = null,
    val systemRole: Boolean? = null
)

@Serializable
data class StaffRoleAssignmentRequest(
    val roleId: String,
    val scopeType: String,
    val branchId: String? = null,
    val resourceScopes: List<String>? = null
)

@Serializable
data class StaffRoleAssignmentResponse(
    val assignmentId: String? = null,
    val userId: String? = null,
    val roleId: String? = null,
    val roleName: String? = null,
    val scopeType: String? = null,
    val branchId: String? = null
)

/** Response from GET /users/{userId}/roles, not the staff role-assignment POST DTO. */
@Serializable
data class StaffAssignedRoleInfoDto(
    val id: String? = null,
    val name: String? = null,
    val systemRole: Boolean? = null
)

@Serializable
data class StaffAssignmentResourceDto(
    val id: String? = null,
    val resourceType: String? = null,
    val resourceId: String? = null,
    val name: String? = null
)

@Serializable
data class StaffUserRoleAssignmentDto(
    val id: String? = null,
    val role: StaffAssignedRoleInfoDto? = null,
    val scopeType: String? = null,
    val branchId: String? = null,
    val branchName: String? = null,
    val resources: List<StaffAssignmentResourceDto>? = null
) {
    val roleName: String get() = role?.name?.takeIf { it.isNotBlank() } ?: "Unnamed role"
    val scopeName: String get() = when (scopeType) {
        "ORGANIZATION" -> "Whole school"
        "BRANCH" -> "Campus: ${branchName?.takeIf { it.isNotBlank() } ?: "Selected campus"}"
        else -> "Unknown scope"
    }
}

data class StaffPage(
    val people: List<StaffMemberDto>,
    val hasMore: Boolean
)
