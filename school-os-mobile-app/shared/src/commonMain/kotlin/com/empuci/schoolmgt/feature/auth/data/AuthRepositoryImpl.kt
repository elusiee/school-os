
package com.empuci.schoolmgt.feature.auth.data

import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.UserSession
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
    ): Result<Unit> {

        return try {
            val slug = schoolSlug.trim().lowercase()

            val response = api.login(
                schoolSlug = slug,
                email = email.trim(),
                password = password,
                recaptchaToken = recaptchaToken
            )

            val session = UserSession(
                schoolSlug = slug,
                accessToken = response.accessToken,
                refreshToken = response.refreshToken,
                user = response.user
            )

            sessionManager.openSession(session)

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
