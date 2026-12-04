package com.empuci.schoolmgt.feature.forms.data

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

class FormApi(private val client: AuthenticatedSchoolApiClient) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val scope = SchoolRequestScope.ACTIVE_BRANCH
    suspend fun list(): List<FormSummaryDto> = json.decodeFromString(client.get("/forms", scope).bodyAsText())
    suspend fun available(): List<FormSummaryDto> = json.decodeFromString(client.get("/forms/available", scope).bodyAsText())
    suspend fun get(id:String): FormDetailDto = json.decodeFromString(client.get("/forms/$id", scope).bodyAsText())
    suspend fun fill(id:String): FormDetailDto = json.decodeFromString(client.get("/forms/$id/fill", scope).bodyAsText())
    suspend fun submit(id:String, req: SubmissionRequest): SubmissionDto = json.decodeFromString(client.request("/forms/$id/submissions", HttpMethod.Post, scope){ contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText())
    suspend fun submissions(id:String): List<SubmissionDto> = json.decodeFromString(client.request("/forms/$id/submissions", HttpMethod.Get, scope).bodyAsText())
    suspend fun publish(id:String): FormDetailDto = json.decodeFromString(client.request("/forms/$id/publish", HttpMethod.Post, scope).bodyAsText())
    suspend fun close(id:String): FormDetailDto = json.decodeFromString(client.request("/forms/$id/close", HttpMethod.Post, scope).bodyAsText())
    suspend fun userRegistrationFields(): List<CustomFieldDto> = json.decodeFromString(client.get("/custom-fields/user-registration", scope).bodyAsText())
    suspend fun studentOnboardingFields(): List<CustomFieldDto> = json.decodeFromString(client.get("/custom-fields/student-onboarding", scope).bodyAsText())
}
