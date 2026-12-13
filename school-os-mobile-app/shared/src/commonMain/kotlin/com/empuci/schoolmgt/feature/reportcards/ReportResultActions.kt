package com.empuci.schoolmgt.feature.reportcards

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.*

private fun resultUuid(value: String): String = value.also {
    require(Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}").matches(it)) { "Invalid result selection." }
}
internal fun generationPayload(sectionId: String, termId: String): JsonObject = buildJsonObject {
    put("classSectionId", resultUuid(sectionId))
    put("termId", resultUuid(termId))
}
internal fun finalizationPayload(sectionId: String): JsonPrimitive = JsonPrimitive(resultUuid(sectionId))
internal fun canFinalizeSelection(currentSession: Boolean?, termStatus: String?): Boolean =
    currentSession == true && termStatus == "ACTIVE"

/** PATCH /report-card/results/{id}/override body. Scores are required; remarks and position are optional. */
internal fun resultOverrideBody(total: Double?, average: Double?, position: Int?, teacherRemark: String?,
    principalRemark: String?, reason: String): JsonObject {
    require(total != null && average != null) { "Enter a valid total and average score" }
    require(reason.isNotBlank()) { "Explain why this result is being corrected" }
    return buildJsonObject {
        put("totalScore", total)
        put("averageScore", average)
        if (position != null) put("position", position)
        teacherRemark?.takeIf { it.isNotBlank() }?.let { put("teacherRemark", it.trim()) }
        principalRemark?.takeIf { it.isNotBlank() }?.let { put("principalRemark", it.trim()) }
        put("reason", reason.trim())
    }
}

/** PATCH /report-card/results/{id}/status body. */
internal fun resultStatusBody(status: String): JsonObject {
    require(status == "DRAFT" || status == "FINALIZED") { "Choose Draft or Finalized" }
    return buildJsonObject { put("status", status) }
}

/** All calculations and parent notifications stay on the existing backend. */
internal class ReportResultActions(private val client: AuthenticatedSchoolApiClient) {
    suspend fun generate(sectionId: String, termId: String) {
        client.request("/report-card/results/generate", HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json)
            setBody(generationPayload(sectionId, termId))
        }.bodyAsText()
        // The supplied YAML says string while the Java controller returns {message}.
        // Success depends on the confirmed HTTP response, never an assumed body schema.
    }
    /** Staff preview first; if the staff route is not allowed or not found, fall back to the student route. */
    suspend fun previewReport(studentId: String, termId: String): String {
        val student = resultUuid(studentId); val term = resultUuid(termId)
        return try {
            client.get("/report-card/results/staff/student/$student/term/$term", SchoolRequestScope.ACTIVE_BRANCH).bodyAsText()
        } catch (e: SchoolApiHttpException) {
            if (e.statusCode != 403 && e.statusCode != 404) throw e
            client.get("/report-card/results/student/$student/term/$term", SchoolRequestScope.ACTIVE_BRANCH).bodyAsText()
        }
    }

    suspend fun overrideResult(resultId: String, body: JsonObject) {
        client.request("/report-card/results/${resultUuid(resultId)}/override", HttpMethod.Patch, SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json); setBody(body.toString())
        }.bodyAsText()
    }

    suspend fun updateStatus(resultId: String, body: JsonObject) {
        client.request("/report-card/results/${resultUuid(resultId)}/status", HttpMethod.Patch, SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json); setBody(body.toString())
        }.bodyAsText()
    }

    suspend fun finalizeCurrentTerm(sectionId: String) {
        client.request("/report-card/results/finalize", HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json)
            setBody(finalizationPayload(sectionId)) // JSON UUID string, NOT an object or term ID.
        }
        // 200 has an empty body. Never deserialize it as a result/report.
    }
}

@kotlinx.serialization.Serializable
internal data class ReportCardTemplateSummaryDto(
    val id: String? = null,
    val name: String? = null,
    val description: String? = null,
    val builtInKey: String? = null,
    val baseKey: String? = null,
    val active: Boolean = false,
    val draftVersionNumber: Int? = null,
    val activeVersionNumber: Int? = null,
)

@kotlinx.serialization.Serializable
internal data class ReportCardAssignmentDto(
    val id: String? = null,
    val scopeType: String? = null,
    val branchId: String? = null,
    val classId: String? = null,
    val classSectionId: String? = null,
    val templateId: String? = null,
    val templateName: String? = null,
    val priority: Int = 0,
    val active: Boolean = true,
)

internal class ReportCardTemplateActions(private val client: AuthenticatedSchoolApiClient) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    suspend fun templates(): List<ReportCardTemplateSummaryDto> {
        val raw = client.get("/report-card/templates", SchoolRequestScope.ORGANIZATION).bodyAsText()
        return json.decodeFromString(raw)
    }

    suspend fun activate(templateId: String): ReportCardTemplateSummaryDto {
        val raw = client.request("/report-card/templates/${resultUuid(templateId)}/activate", HttpMethod.Post, SchoolRequestScope.ORGANIZATION).bodyAsText()
        val obj = json.parseToJsonElement(raw).jsonObject
        val template = obj["template"]?.jsonObject
        return if (template != null) json.decodeFromJsonElement(ReportCardTemplateSummaryDto.serializer(), template) else json.decodeFromString(raw)
    }

    suspend fun deactivate(templateId: String): ReportCardTemplateSummaryDto {
        val raw = client.request("/report-card/templates/${resultUuid(templateId)}/deactivate", HttpMethod.Post, SchoolRequestScope.ORGANIZATION).bodyAsText()
        val obj = json.parseToJsonElement(raw).jsonObject
        val template = obj["template"]?.jsonObject
        return if (template != null) json.decodeFromJsonElement(ReportCardTemplateSummaryDto.serializer(), template) else json.decodeFromString(raw)
    }

    suspend fun assignments(): List<ReportCardAssignmentDto> {
        val raw = client.get("/report-card/assignments", SchoolRequestScope.ORGANIZATION).bodyAsText()
        return json.decodeFromString(raw)
    }

    suspend fun saveAssignment(body: JsonObject): ReportCardAssignmentDto {
        val raw = client.request("/report-card/assignments", HttpMethod.Post, SchoolRequestScope.ORGANIZATION) {
            contentType(ContentType.Application.Json); setBody(body.toString())
        }.bodyAsText()
        return json.decodeFromString(raw)
    }

    suspend fun deleteAssignment(assignmentId: String) {
        client.request("/report-card/assignments/${resultUuid(assignmentId)}", HttpMethod.Delete, SchoolRequestScope.ORGANIZATION)
    }
}
