package com.empuci.schoolmgt.feature.auth.data

import com.empuci.schoolmgt.core.security.UserSession
import com.empuci.schoolmgt.feature.auth.data.model.AuthResponse
import com.empuci.schoolmgt.feature.auth.data.model.LoginRequest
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

class AuthApi(private val client: HttpClient) {
    // DEVELOPMENT ONLY. Replace with platform configuration + HTTPS for production.
    private val baseUrl = SchoolApiConfig.BASE_URL

    private fun path(schoolSlug: String, endpoint: String) =
        "$baseUrl/$schoolSlug/api/v1/auth/$endpoint"

    suspend fun login(schoolSlug: String, email: String, password: String, recaptchaToken: String? = null): AuthResponse {
        val response = client.post(path(schoolSlug, "login")) {
            expectSuccess = false
            contentType(ContentType.Application.Json)
            setBody(LoginRequest(email, password, recaptchaToken))
        }
        if (response.status.value !in 200..299) {
            val body = response.bodyAsText()
            val message = runCatching { Json.parseToJsonElement(body).jsonObject["message"]?.jsonPrimitive?.contentOrNull }.getOrNull()
            throw SchoolApiHttpException(response.status.value, message)
        }
        return response.body()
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
