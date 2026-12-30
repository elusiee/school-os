package com.empuci.schoolmgt.feature.assessmentscheduling.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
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

class AssessmentSchedulingApi(private val client: AuthenticatedSchoolApiClient) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val scope = SchoolRequestScope.ACTIVE_BRANCH

    suspend fun list(termId:String?=null): List<AssessmentSummaryDto> = json.decodeFromString(client.request("/assessments", HttpMethod.Get, scope){ termId?.let{url.parameters.append("termId",it)} }.bodyAsText())
    suspend fun create(req:CreateAssessmentRequest): AssessmentSummaryDto = json.decodeFromString(client.request("/assessments", HttpMethod.Post, scope){ contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText())
    suspend fun get(id:String): AssessmentSummaryDto = json.decodeFromString(client.get("/assessments/$id", scope).bodyAsText())
    suspend fun update(id:String, req:UpdateAssessmentRequest): AssessmentSummaryDto = json.decodeFromString(client.request("/assessments/$id", HttpMethod.Patch, scope){ contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText())
    suspend fun delete(id:String) { client.request("/assessments/$id", HttpMethod.Delete, scope) }
    suspend fun versions(id:String): List<VersionDto> = json.decodeFromString(client.get("/assessments/$id/versions", scope).bodyAsText())
    suspend fun createVersion(id:String): VersionDto = json.decodeFromString(client.request("/assessments/$id/versions", HttpMethod.Post, scope).bodyAsText())
    suspend fun versionDetail(id:String, versionId:String): VersionDetailDto = json.decodeFromString(client.get("/assessments/$id/versions/$versionId", scope).bodyAsText())
    suspend fun validateVersion(id:String, versionId:String): VersionDto = json.decodeFromString(client.request("/assessments/$id/versions/$versionId/validate", HttpMethod.Post, scope).bodyAsText())
    suspend fun publishVersion(id:String, versionId:String): VersionDto = json.decodeFromString(client.request("/assessments/$id/versions/$versionId/publish", HttpMethod.Post, scope).bodyAsText())
    suspend fun sessions(id:String, versionId:String): List<SessionDto> = json.decodeFromString(client.request("/assessments/$id/sessions", HttpMethod.Get, scope){ url.parameters.append("versionId", versionId) }.bodyAsText())
    suspend fun createSession(id:String, versionId:String, req:SessionRequest): SessionDto = json.decodeFromString(client.request("/assessments/$id/sessions", HttpMethod.Post, scope){ url.parameters.append("versionId",versionId); contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText())
    suspend fun createSessionsBulk(id:String, versionId:String, reqs:List<SessionRequest>): List<SessionDto> = json.decodeFromString(client.request("/assessments/$id/sessions/bulk", HttpMethod.Post, scope){ url.parameters.append("versionId",versionId); contentType(ContentType.Application.Json); setBody(json.encodeToString(reqs)) }.bodyAsText())
    suspend fun updateSession(id:String, sessionId:String, req:SessionRequest): SessionDto = json.decodeFromString(client.request("/assessments/$id/sessions/$sessionId", HttpMethod.Put, scope){ contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText())
    suspend fun deleteSession(id:String, sessionId:String) { client.request("/assessments/$id/sessions/$sessionId", HttpMethod.Delete, scope) }
    suspend fun changes(id:String): List<ChangeDto> = json.decodeFromString(client.get("/assessments/$id/changes", scope).bodyAsText())
    suspend fun candidates(id:String, sessionId:String): List<CandidateDto> = json.decodeFromString(client.get("/assessments/$id/sessions/$sessionId/candidates", scope).bodyAsText())
    suspend fun addCandidate(id:String, sessionId:String, req:CandidateRequest): CandidateDto = json.decodeFromString(client.request("/assessments/$id/sessions/$sessionId/candidates", HttpMethod.Post, scope){ contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText())
    suspend fun removeCandidate(id:String, sessionId:String, candidateId:String) { client.request("/assessments/$id/sessions/$sessionId/candidates/$candidateId", HttpMethod.Delete, scope) }
    suspend fun invigilators(id:String, sessionId:String): List<InvigilatorDto> = json.decodeFromString(client.get("/assessments/$id/sessions/$sessionId/invigilators", scope).bodyAsText())
    suspend fun addInvigilator(id:String, sessionId:String, req:InvigilatorRequest): InvigilatorDto = json.decodeFromString(client.request("/assessments/$id/sessions/$sessionId/invigilators", HttpMethod.Post, scope){ contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText())
    suspend fun removeInvigilator(id:String, sessionId:String, invigilatorId:String) { client.request("/assessments/$id/sessions/$sessionId/invigilators/$invigilatorId", HttpMethod.Delete, scope) }

    suspend fun previewCandidateIdentity(
        assessmentId: String,
        sessionId: String,
        studentCardToken: String,
    ): AssessmentIdentityPreviewDto = json.decodeFromString(
        mutate(
            "/assessments/$assessmentId/sessions/$sessionId/check-ins/identity-preview",
            HttpMethod.Post,
            json.encodeToString(AssessmentIdentityPreviewRequest(studentCardToken)),
        )
    )

    suspend fun candidateIdentityPhoto(
        assessmentId: String,
        sessionId: String,
        candidateId: String,
    ): ByteArray? = try {
        client.request(
            "/assessments/$assessmentId/sessions/$sessionId/check-ins/identity-preview/$candidateId/photo",
            HttpMethod.Get,
            scope,
        ).readRawBytes().takeIf { it.isNotEmpty() }
    } catch (exception: SchoolApiHttpException) {
        if (exception.statusCode == 404) null else throw exception
    }

    suspend fun rejectCandidateIdentity(assessmentId: String, sessionId: String, candidateId: String) {
        mutate(
            "/assessments/$assessmentId/sessions/$sessionId/check-ins/identity-preview/rejections",
            HttpMethod.Post,
            json.encodeToString(AssessmentIdentityRejectRequest(candidateId)),
        )
    }

    suspend fun confirmCandidateCheckIn(
        assessmentId: String,
        sessionId: String,
        studentCardToken: String,
    ) {
        mutate(
            "/assessments/$assessmentId/sessions/$sessionId/check-ins",
            HttpMethod.Post,
            json.encodeToString(AssessmentCandidateCheckInRequest(studentCardToken, visualConfirmed = true)),
        )
    }

    private suspend fun mutate(path: String, method: HttpMethod, body: String): String =
        client.request(path, method, scope) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.bodyAsText()
}
