package com.empuci.schoolmgt.feature.auth.data

import com.empuci.schoolmgt.core.security.UserSession
import com.empuci.schoolmgt.feature.auth.data.model.AuthResponse
import com.empuci.schoolmgt.feature.auth.data.model.LoginRequest
import com.empuci.schoolmgt.feature.auth.data.model.TwoFactorChallengeResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import io.ktor.client.statement.bodyAsText
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import com.empuci.schoolmgt.core.network.SchoolApiConfig

@Serializable
private data class RefreshTokenRequest(val refreshToken: String)

@Serializable
private data class RefreshTokenResponse(val accessToken: String)

class InvalidSessionException : Exception("Session is no longer valid")

sealed interface LoginApiResult {
    data class Authenticated(val response: AuthResponse) : LoginApiResult
    data class Challenge(val challenge: TwoFactorChallengeResponse) : LoginApiResult
}

class AuthApi(private val client: HttpClient) {
    // DEVELOPMENT ONLY. Replace with platform configuration + HTTPS for production.
    private val baseUrl = SchoolApiConfig.baseUrl

    private fun path(schoolSlug: String, endpoint: String) =
        "$baseUrl/$schoolSlug/api/v1/auth/$endpoint"

    @Serializable
    private data class TwoFactorLoginRequest(val challengeToken: String, val code: String)

    suspend fun login(schoolSlug: String, email: String, password: String, recaptchaToken: String? = null): LoginApiResult {
        val response = client.post(path(schoolSlug, "login")) {
            expectSuccess = false
            contentType(ContentType.Application.Json)
            setBody(LoginRequest(email, password, recaptchaToken))
        }
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            val obj = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()
            val message = obj?.get("message")?.jsonPrimitive?.contentOrNull
            val code = obj?.get("code")?.jsonPrimitive?.contentOrNull
            throw SchoolApiHttpException(response.status.value, message, code)
        }
        val obj = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()
        val requires2fa = obj?.get("requiresTwoFactor")?.jsonPrimitive?.booleanOrNull == true
        return if (requires2fa) {
            val challenge = Json { ignoreUnknownKeys = true }.decodeFromString<TwoFactorChallengeResponse>(body)
            LoginApiResult.Challenge(challenge)
        } else {
            LoginApiResult.Authenticated(Json { ignoreUnknownKeys = true }.decodeFromString<AuthResponse>(body))
        }
    }

    suspend fun completeTwoFactorLogin(schoolSlug: String, challengeToken: String, code: String): AuthResponse {
        val response = client.post(path(schoolSlug, "2fa/login")) {
            expectSuccess = false
            contentType(ContentType.Application.Json)
            setBody(TwoFactorLoginRequest(challengeToken, code.trim()))
        }
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            val obj = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()
            val message = obj?.get("message")?.jsonPrimitive?.contentOrNull
            val code = obj?.get("code")?.jsonPrimitive?.contentOrNull
            throw SchoolApiHttpException(response.status.value, message, code)
        }
        return Json { ignoreUnknownKeys = true }.decodeFromString<AuthResponse>(body)
    }

    /** 401 triggers refresh; other failures remain errors (e.g. 403 is not a logout). */
    suspend fun isAccessTokenValid(session: UserSession): Boolean {
        val response = client.get(path(session.schoolSlug, "me")) {
            expectSuccess = false
            header(HttpHeaders.Authorization, "Bearer ${session.accessToken}")
        }
        return when (response.status.value) {
            in 200..299 -> true
            401 -> false
            else -> error("Unable to validate session (HTTP ${response.status.value})")
        }
    }

    suspend fun refreshAccessToken(session: UserSession): String {
        val response = client.post(path(session.schoolSlug, "refresh-token")) {
            expectSuccess = false
            contentType(ContentType.Application.Json)
            setBody(RefreshTokenRequest(session.refreshToken))
        }
        when (response.status.value) {
            in 200..299 -> return response.body<RefreshTokenResponse>().accessToken
            400, 401 -> throw InvalidSessionException()
            else -> error("Token refresh failed (HTTP ${response.status.value})")
        }
    }

    @Serializable
    private data class ResendVerificationRequest(val email: String, val password: String)

    suspend fun resendVerification(schoolSlug: String, email: String, password: String) {
        val response = client.post(path(schoolSlug, "resend-verification")) {
            expectSuccess = false
            contentType(ContentType.Application.Json)
            setBody(ResendVerificationRequest(email.trim(), password))
        }
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            val obj = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()
            val message = obj?.get("message")?.jsonPrimitive?.contentOrNull
            val code = obj?.get("code")?.jsonPrimitive?.contentOrNull
            throw SchoolApiHttpException(response.status.value, message, code)
        }
    }

    /** Completes only when the server reports success. */
    suspend fun logout(session: UserSession) {
        val response = client.post(path(session.schoolSlug, "logout")) {
            expectSuccess = false
            contentType(ContentType.Application.Json)
            header(HttpHeaders.Authorization, "Bearer ${session.accessToken}")
            setBody(RefreshTokenRequest(session.refreshToken))
        }
        if (response.status.value !in 200..299) {
            error("Server logout failed (HTTP ${response.status.value})")
        }
    }
}
