package com.empuci.schoolmgt.feature.profile.data

import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.core.network.SchoolApiConfig
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import io.ktor.client.HttpClient
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString

class SecurityApi(private val client: HttpClient, private val sessionManager: SessionManager) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val base = SchoolApiConfig.baseUrl
    private fun session() = (sessionManager.state.value as? SessionState.SignedIn)?.session ?: error("Not signed in")
    private fun auth(path: String) = "$base/${session().schoolSlug}/api/v1$path"

    private suspend fun <T> parse(response: io.ktor.client.statement.HttpResponse, decode: (String)->T): T {
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            val msg = runCatching {
                val obj = Json.parseToJsonElement(body) as? kotlinx.serialization.json.JsonObject
                obj?.get("message")?.let { el -> (el as? kotlinx.serialization.json.JsonPrimitive)?.content }
            }.getOrNull()
            throw SchoolApiHttpException(response.status.value, msg)
        }
        return decode(body)
    }

    suspend fun status(): TwoFactorStatusDto {
        val s = session()
        val r = client.get(auth("/auth/2fa/status")) { expectSuccess = false; header(HttpHeaders.Authorization, "Bearer ${s.accessToken}") }
        return parse(r) { json.decodeFromString(it) }
    }
    suspend fun setup(): TwoFactorSetupDto {
        val s = session(); val r = client.post(auth("/auth/2fa/setup")) { expectSuccess = false; header(HttpHeaders.Authorization, "Bearer ${s.accessToken}") }
        return parse(r) { json.decodeFromString(it) }
    }
    suspend fun confirm(code:String): TwoFactorRecoveryCodesDto {
        val s = session(); val r = client.post(auth("/auth/2fa/confirm")) { expectSuccess = false; header(HttpHeaders.Authorization, "Bearer ${s.accessToken}"); contentType(ContentType.Application.Json); setBody(json.encodeToString(TwoFactorCodeRequest(code.trim()))) }
        return parse(r) { json.decodeFromString(it) }
    }
    suspend fun disable(password:String, code:String) {
        val s = session(); val r = client.post(auth("/auth/2fa/disable")) { expectSuccess = false; header(HttpHeaders.Authorization, "Bearer ${s.accessToken}"); contentType(ContentType.Application.Json); setBody(json.encodeToString(TwoFactorDisableRequest(password, code.trim()))) }
        parse(r) { }
    }
    suspend fun regenerateRecoveryCodes(code:String): TwoFactorRecoveryCodesDto {
        val s = session(); val r = client.post(auth("/auth/2fa/recovery-codes")) { expectSuccess = false; header(HttpHeaders.Authorization, "Bearer ${s.accessToken}"); contentType(ContentType.Application.Json); setBody(json.encodeToString(TwoFactorCodeRequest(code.trim()))) }
        return parse(r) { json.decodeFromString(it) }
    }
    suspend fun changePassword(currentPassword:String, newPassword:String) {
        val s = session(); val r = client.post(auth("/auth/change-password")) { expectSuccess = false; header(HttpHeaders.Authorization, "Bearer ${s.accessToken}"); contentType(ContentType.Application.Json); setBody(json.encodeToString(ChangePasswordRequest(currentPassword, newPassword))) }
        parse(r) { }
    }
}
