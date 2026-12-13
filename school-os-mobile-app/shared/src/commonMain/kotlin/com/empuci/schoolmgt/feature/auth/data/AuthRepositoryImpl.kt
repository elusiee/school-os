
package com.empuci.schoolmgt.feature.auth.data

import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.UserSession
import com.empuci.schoolmgt.feature.auth.data.model.LoginOutcome
import com.empuci.schoolmgt.feature.auth.domain.AuthRepository
import kotlinx.coroutines.CancellationException

class AuthRepositoryImpl(
    private val api: AuthApi,
    private val sessionManager: SessionManager
) : AuthRepository {

    override suspend fun login(
        schoolSlug: String,
        email: String,
        password: String,
        recaptchaToken: String?
    ): Result<LoginOutcome> {

        return try {
            val slug = schoolSlug.trim().lowercase()
            when (val result = api.login(slug, email.trim(), password, recaptchaToken)) {
                is LoginApiResult.Authenticated -> {
                    val response = result.response
                    sessionManager.openSession(
                        UserSession(
                            schoolSlug = slug,
                            accessToken = response.accessToken,
                            refreshToken = response.refreshToken,
                            user = response.user
                        )
                    )
                    Result.success(LoginOutcome.Authenticated)
                }
                is LoginApiResult.Challenge -> Result.success(
                    LoginOutcome.TwoFactorRequired(result.challenge.challengeToken, result.challenge.expiresIn)
                )
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    override suspend fun completeTwoFactorLogin(schoolSlug: String, challengeToken: String, code: String): Result<Unit> {
        return try {
            val slug = schoolSlug.trim().lowercase()
            val response = api.completeTwoFactorLogin(slug, challengeToken, code)
            sessionManager.openSession(
                UserSession(
                    schoolSlug = slug,
                    accessToken = response.accessToken,
                    refreshToken = response.refreshToken,
                    user = response.user
                )
            )
            Result.success(Unit)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    override suspend fun resendVerification(schoolSlug: String, email: String, password: String): Result<Unit> {
        return try {
            api.resendVerification(schoolSlug.trim().lowercase(), email, password)
            Result.success(Unit)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    override suspend fun logout() {
        sessionManager.logout()
    }
}
