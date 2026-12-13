package com.empuci.schoolmgt.feature.auth.data

import com.empuci.schoolmgt.core.network.SchoolApiConfig
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import io.ktor.client.HttpClient
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

@Serializable data class DiscoveryStartRequest(val email: String, val recaptchaToken: String? = null)
@Serializable data class DiscoveryStartResponse(val message: String = "", val expiresIn: Int = 0)
@Serializable data class DiscoveryVerifyRequest(val email: String, val code: String)
@Serializable data class DiscoveryVerifyResponse(val discoveryToken: String = "", val expiresIn: Int = 0)
@Serializable data class DiscoverySchoolsRequest(val email: String)
@Serializable data class DiscoveredSchoolDto(
    val schoolId: String = "",
    val schoolName: String = "",
    val schoolSlug: String = "",
    val logoUrl: String = "",
    val selectionToken: String = "",
)
@Serializable data class DiscoverySchoolsResponse(val schools: List<DiscoveredSchoolDto> = emptyList())
@Serializable data class DiscoverySelectRequest(val email: String, val schoolId: String, val selectionToken: String)
@Serializable data class DiscoverySelectResponse(val schoolSlug: String = "", val schoolName: String = "")

class SchoolDiscoveryApi(private val client: HttpClient) {
    private val json = Json { ignoreUnknownKeys = true }
    private fun url(path: String) = "${SchoolApiConfig.baseUrl}/api/v1/auth/school-discovery/$path"

    suspend fun start(email: String, recaptchaToken: String?): DiscoveryStartResponse =
        post(url("start"), DiscoveryStartRequest(email = email.trim(), recaptchaToken = recaptchaToken))

    suspend fun verify(email: String, code: String): DiscoveryVerifyResponse =
        post(url("verify"), DiscoveryVerifyRequest(email = email.trim(), code = code.trim()))

    suspend fun schools(email: String, discoveryToken: String): DiscoverySchoolsResponse {
        val response = client.post(url("schools")) {
            expectSuccess = false
            contentType(ContentType.Application.Json)
            header("X-Discovery-Token", discoveryToken)
            setBody(DiscoverySchoolsRequest(email = email.trim()))
        }
        val body = response.bodyAsText()
        check(response.status.value, body)
        return json.decodeFromString(body)
    }

    suspend fun select(email: String, schoolId: String, selectionToken: String): DiscoverySelectResponse =
        post(url("select"), DiscoverySelectRequest(email = email.trim(), schoolId = schoolId, selectionToken = selectionToken))

    private suspend inline fun <reified Req, reified Res> post(endpoint: String, payload: Req): Res {
        val response = client.post(endpoint) {
            expectSuccess = false
            contentType(ContentType.Application.Json)
            setBody(payload)
        }
        val body = response.bodyAsText()
        check(response.status.value, body)
        return json.decodeFromString(body)
    }

    private fun check(status: Int, body: String) {
        if (status !in 200..299) {
            val message = runCatching {
                (Json.parseToJsonElement(body) as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull
            }.getOrNull()
            throw SchoolApiHttpException(status, message)
        }
    }
}
