
package com.empuci.schoolmgt.core.security

import com.empuci.schoolmgt.feature.auth.data.model.UserDto
import kotlinx.serialization.Serializable

@Serializable
data class UserSession(
    val schoolSlug: String,
    val accessToken: String,
    val refreshToken: String,
    val user: UserDto
)
