package com.empuci.schoolmgt.feature.assignments.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import io.ktor.client.call.body
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class AssignmentApi(private val client: AuthenticatedSchoolApiClient) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val scope = SchoolRequestScope.ACTIVE_BRANCH

    suspend fun list(status: String?, search: String?, page: Int): PagedDto<AssignmentSummaryDto> {
        val raw = client.request("/assignments", HttpMethod.Get, scope) {
            url.parameters.append("page", page.toString())
            url.parameters.append("size", "20")
            status?.takeIf { it.isNotBlank() }?.let { url.parameters.append("status", it) }
            search?.takeIf { it.isNotBlank() }?.let { url.parameters.append("search", it) }
        }.bodyAsText()
        return json.decodeFromString(raw)
    }

    suspend fun overview(): AssignmentOverviewDto = json.decodeFromString(client.get("/assignments/reports/overview", scope).bodyAsText())
    suspend fun detail(id: String): AssignmentDetailDto = json.decodeFromString(client.get("/assignments/$id", scope).bodyAsText())

    suspend fun create(request: AssignmentWriteRequest): AssignmentDetailDto = json.decodeFromString(
        client.request("/assignments", HttpMethod.Post, scope) {
            contentType(ContentType.Application.Json); setBody(json.encodeToString(request))
        }.bodyAsText()
    )

    suspend fun update(id: String, request: AssignmentWriteRequest): AssignmentDetailDto = json.decodeFromString(
        client.request("/assignments/$id", HttpMethod.Put, scope) {
            contentType(ContentType.Application.Json); setBody(json.encodeToString(request))
        }.bodyAsText()
    )

    suspend fun publish(id: String): AssignmentDetailDto = json.decodeFromString(client.request("/assignments/$id/publish", HttpMethod.Post, scope).bodyAsText())
    suspend fun archive(id: String) { client.request("/assignments/$id/archive", HttpMethod.Post, scope) }

    suspend fun roster(id: String, status: String?, page: Int): PagedDto<RosterEntryDto> = json.decodeFromString(
        client.request("/assignments/$id/roster", HttpMethod.Get, scope) {
            url.parameters.append("page", page.toString()); url.parameters.append("size", "30")
            status?.takeIf { it.isNotBlank() }?.let { url.parameters.append("status", it) }
        }.bodyAsText()
    )

    suspend fun stats(id: String): AssignmentStatsDto = json.decodeFromString(client.get("/assignments/$id/stats", scope).bodyAsText())

    suspend fun recordCompletion(id: String, studentId: String, request: RecordCompletionRequest): RosterEntryDto = json.decodeFromString(
        client.request("/assignments/$id/tracking/$studentId", HttpMethod.Patch, scope) {
            contentType(ContentType.Application.Json); setBody(json.encodeToString(request))
        }.bodyAsText()
    )

    suspend fun attachmentContent(assignmentId: String, assetId: String): ByteArray =
        client.request("/assignments/$assignmentId/attachments/$assetId/content", HttpMethod.Get, scope).body()
}
