package com.empuci.schoolmgt.feature.academics.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import io.ktor.client.call.body
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType

/** School APIs only, with authenticated tenant prefix handled by the existing client. */
class AcademicApi(private val client: AuthenticatedSchoolApiClient) {
    private fun uuid(value: String): String {
        require(Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}").matches(value)) {
            "Invalid record ID"
        }
        return value
    }

    suspend fun sessions(scope: SchoolRequestScope): List<AcademicSessionDto> =
        client.get("/academic-sessions", scope).body()

    suspend fun session(id: String, scope: SchoolRequestScope): AcademicSessionDto =
        client.get("/academic-sessions/${uuid(id)}", scope).body()

    suspend fun createSession(request: CreateAcademicSessionRequest): AcademicSessionDto =
        client.request("/academic-sessions", HttpMethod.Post, SchoolRequestScope.ORGANIZATION) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    suspend fun updateSession(id: String, request: kotlinx.serialization.json.JsonObject): AcademicSessionDto =
        client.request("/academic-sessions/${uuid(id)}", HttpMethod.Patch, SchoolRequestScope.ORGANIZATION) {
            contentType(ContentType.Application.Json)
            setBody(request.toString())
        }.body()

    suspend fun activateSession(id: String): AcademicSessionDto =
        client.request("/academic-sessions/${uuid(id)}/activate", HttpMethod.Post, SchoolRequestScope.ORGANIZATION).body()

    suspend fun reactivateSession(id: String): AcademicSessionDto =
        client.request("/academic-sessions/${uuid(id)}/reactivate", HttpMethod.Post, SchoolRequestScope.ORGANIZATION).body()

    suspend fun deleteSession(id: String) {
        client.request("/academic-sessions/${uuid(id)}", HttpMethod.Delete, SchoolRequestScope.ORGANIZATION)
    }

    suspend fun terms(sessionId: String, scope: SchoolRequestScope): List<TermDto> =
        client.get("/academic-sessions/${uuid(sessionId)}/terms", scope).body()

    suspend fun createTerm(sessionId: String, request: CreateTermRequest): TermDto =
        client.request("/academic-sessions/${uuid(sessionId)}/terms", HttpMethod.Post, SchoolRequestScope.ORGANIZATION) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    suspend fun updateTerm(termId: String, request: kotlinx.serialization.json.JsonObject): TermDto =
        client.request("/academic-sessions/terms/${uuid(termId)}", HttpMethod.Patch, SchoolRequestScope.ORGANIZATION) {
            contentType(ContentType.Application.Json)
            setBody(request.toString())
        }.body()

    suspend fun activateTerm(termId: String): TermDto =
        client.request("/academic-sessions/terms/${uuid(termId)}/activate", HttpMethod.Post, SchoolRequestScope.ORGANIZATION).body()

    suspend fun restoreTerm(termId: String): TermDto =
        client.request("/academic-sessions/terms/${uuid(termId)}/restore", HttpMethod.Post, SchoolRequestScope.ORGANIZATION).body()

    suspend fun updateTermStatus(termId: String, status: String): TermDto =
        client.request("/academic-sessions/terms/${uuid(termId)}/status", HttpMethod.Patch, SchoolRequestScope.ORGANIZATION) {
            contentType(ContentType.Application.Json)
            setBody(UpdateTermStatusRequest(status))
        }.body()

    suspend fun deleteTerm(id: String) {
        client.request("/academic-sessions/terms/${uuid(id)}", HttpMethod.Delete, SchoolRequestScope.ORGANIZATION)
    }
}
