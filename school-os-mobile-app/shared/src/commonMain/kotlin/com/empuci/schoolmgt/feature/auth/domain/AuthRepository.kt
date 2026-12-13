package com.empuci.schoolmgt.feature.auth.domain


import com.empuci.schoolmgt.feature.auth.data.model.LoginOutcome

interface AuthRepository {

    suspend fun login(

        schoolSlug:String,

        email:String,

        password:String,
        recaptchaToken: String? = null

    ):Result<LoginOutcome>

    suspend fun completeTwoFactorLogin(
        schoolSlug: String,
        challengeToken: String,
        code: String,
    ): Result<Unit>

    suspend fun resendVerification(schoolSlug: String, email: String, password: String): Result<Unit>

    suspend fun logout()

}