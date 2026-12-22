package com.empuci.schoolmgt.feature.profile.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Uses [AuthenticatedSchoolApiClient] so password/2FA endpoints get idempotency keys,
 * 401 token refresh (for non-challenge calls), and stale-context guards.
 * Wrong TOTP codes on confirm/disable/recovery-codes return HTTP 401 and must NOT log the user out.
 */
class SecurityApi(private val client: AuthenticatedSchoolApiClient) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    suspend fun status(): TwoFactorStatusDto =
        json.decodeFromString(client.get("/auth/2fa/status", SchoolRequestScope.ORGANIZATION).bodyAsText())

    suspend fun setup(): TwoFactorSetupDto =
        json.decodeFromString(
            client.request("/auth/2fa/setup", HttpMethod.Post, SchoolRequestScope.ORGANIZATION).bodyAsText()
        )

    suspend fun confirm(code: String): TwoFactorRecoveryCodesDto =
        json.decodeFromString(
            client.request(
                "/auth/2fa/confirm",
                HttpMethod.Post,
                SchoolRequestScope.ORGANIZATION,
                signOutOnUnauthorized = false
            ) {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(TwoFactorCodeRequest(code.trim())))
            }.bodyAsText()
        )

    suspend fun disable(password: String, code: String) {
        client.request(
            "/auth/2fa/disable",
            HttpMethod.Post,
            SchoolRequestScope.ORGANIZATION,
            signOutOnUnauthorized = false
        ) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(TwoFactorDisableRequest(password, code.trim())))
        }
    }

    suspend fun regenerateRecoveryCodes(code: String): TwoFactorRecoveryCodesDto =
        json.decodeFromString(
            client.request(
                "/auth/2fa/recovery-codes",
                HttpMethod.Post,
                SchoolRequestScope.ORGANIZATION,
                signOutOnUnauthorized = false
            ) {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(TwoFactorCodeRequest(code.trim())))
            }.bodyAsText()
        )

    suspend fun changePassword(currentPassword: String, newPassword: String) {
        client.request(
            "/auth/change-password",
            HttpMethod.Post,
            SchoolRequestScope.ORGANIZATION,
            signOutOnUnauthorized = false
        ) {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(ChangePasswordRequest(currentPassword, newPassword)))
        }
    }
}
