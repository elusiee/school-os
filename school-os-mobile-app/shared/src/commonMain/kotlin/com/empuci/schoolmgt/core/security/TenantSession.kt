package com.empuci.schoolmgt.core.security


data class TenantSession(
    val schoolSlug: String,
    val accessToken: String,
    val refreshToken: String
)