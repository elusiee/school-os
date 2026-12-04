package com.empuci.schoolmgt.feature.auth.data.model

import kotlinx.serialization.Serializable

@Serializable
data class AuthResponse(
    val accessToken: String,
    val refreshToken: String,
    val user: UserDto
)

@Serializable
data class UserDto(
    val id: String,
    val email: String,
    val firstName: String,
    val lastName: String,
    val otherNames: String? = null,
    val organizationId: String,
    val assignments: List<RoleAssignmentDto> = emptyList()
)

@Serializable
data class RoleAssignmentDto(
    val assignmentId: String,
    val role: RoleDto,
    val scope: ScopeDto,
    val permissions: List<String> = emptyList()
)

@Serializable
data class RoleDto(
    val id: String,
    val name: String,
    val description: String? = null,
    val systemRole: Boolean = false
)

@Serializable
data class ScopeDto(
    val type: String,
    val organization: ScopedEntityDto? = null,
    val branch: ScopedEntityDto? = null,
    val classInfo: ScopedEntityDto? = null,
    val classSection: ScopedEntityDto? = null,
    val subject: ScopedEntityDto? = null,
    val resources: List<ResourceScopeDto>? = null
)

@Serializable
data class ScopedEntityDto(
    val id: String,
    val name: String? = null
)

@Serializable
data class ResourceScopeDto(
    val id: String? = null,
    val type: String? = null,
    val resourceId: String? = null
)

@Serializable
data class TwoFactorChallengeResponse(
    val requiresTwoFactor: Boolean = false,
    val challengeToken: String = "",
    val expiresIn: Long = 0
)

sealed interface LoginOutcome {
    data object Authenticated : LoginOutcome
    data class TwoFactorRequired(val challengeToken: String, val expiresIn: Long) : LoginOutcome
}

