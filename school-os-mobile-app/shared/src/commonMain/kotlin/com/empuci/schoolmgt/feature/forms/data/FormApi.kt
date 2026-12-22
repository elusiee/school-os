package com.empuci.schoolmgt.feature.forms.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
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
    suspend fun audienceRoles(): List<String> = audienceRoleSummaries().map { it.name }.distinct()
    suspend fun audienceRoleSummaries(): List<FormRoleSummaryDto> =
        runCatching { json.decodeFromString<List<FormRoleSummaryDto>>(client.get("/forms/audience-roles", scope).bodyAsText()) }
            .getOrDefault(emptyList())
    suspend fun get(id: String): FormDetailDto = json.decodeFromString(client.get("/forms/$id", scope).bodyAsText())
    suspend fun fill(id: String): FormDetailDto = json.decodeFromString(client.get("/forms/$id/fill", scope).bodyAsText())

    suspend fun create(req: CreateFormRequest): FormDetailDto = json.decodeFromString(
        client.request("/forms", HttpMethod.Post, scope) { contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText()
    )

    suspend fun update(id: String, req: UpdateFormRequest): FormDetailDto = json.decodeFromString(
        client.request("/forms/$id", HttpMethod.Put, scope) { contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText()
    )

    suspend fun delete(id: String) { client.request("/forms/$id", HttpMethod.Delete, scope) }
    suspend fun publish(id: String): FormDetailDto = json.decodeFromString(client.request("/forms/$id/publish", HttpMethod.Post, scope).bodyAsText())
    suspend fun close(id: String): FormDetailDto = json.decodeFromString(client.request("/forms/$id/close", HttpMethod.Post, scope).bodyAsText())

    suspend fun addField(formId: String, req: CreateFieldRequest): FieldDto = json.decodeFromString(
        client.request("/forms/$formId/fields", HttpMethod.Post, scope) { contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText()
    )

    suspend fun updateField(formId: String, fieldId: String, req: UpdateFieldRequest): FieldDto = json.decodeFromString(
        client.request("/forms/$formId/fields/$fieldId", HttpMethod.Put, scope) { contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText()
    )

    suspend fun activateField(formId: String, fieldId: String): FieldDto =
        json.decodeFromString(client.request("/forms/$formId/fields/$fieldId/activate", HttpMethod.Post, scope).bodyAsText())

    suspend fun deactivateField(formId: String, fieldId: String): FieldDto =
        json.decodeFromString(client.request("/forms/$formId/fields/$fieldId/deactivate", HttpMethod.Post, scope).bodyAsText())

    suspend fun reorderFields(formId: String, req: FieldOrderRequest): FormDetailDto = json.decodeFromString(
        client.request("/forms/$formId/field-order", HttpMethod.Put, scope) { contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText()
    )

    suspend fun submit(id: String, req: SubmissionRequest): SubmissionDto = json.decodeFromString(
        client.request("/forms/$id/submissions", HttpMethod.Post, scope) { contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText()
    )

    suspend fun submissions(id: String, page: Int = 0, size: Int = 20): SubmissionPageDto = json.decodeFromString(
        client.request("/forms/$id/submissions", HttpMethod.Get, scope) {
            url.parameters.append("page", page.toString())
            url.parameters.append("size", size.toString())
        }.bodyAsText()
    )

    suspend fun submission(formId: String, submissionId: String): SubmissionDto =
        json.decodeFromString(client.get("/forms/$formId/submissions/$submissionId", scope).bodyAsText())

    suspend fun exportSubmissions(formId: String): ByteArray =
        client.get("/forms/$formId/submissions/export", scope).readRawBytes()

    /** Built-in forms are returned as a full form, not a flat field list. */
    suspend fun userRegistrationForm(): FormDetailDto = json.decodeFromString(client.get("/custom-fields/user-registration", scope).bodyAsText())
    suspend fun studentOnboardingForm(): FormDetailDto = json.decodeFromString(client.get("/custom-fields/student-onboarding", scope).bodyAsText())
}
