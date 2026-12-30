package com.empuci.schoolmgt.feature.assessmentscheduling.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolApiConfig
import com.empuci.schoolmgt.core.security.EndpointAccess
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionStore
import com.empuci.schoolmgt.core.security.UserSession
import com.empuci.schoolmgt.feature.auth.data.AuthApi
import com.empuci.schoolmgt.feature.auth.data.model.RoleAssignmentDto
import com.empuci.schoolmgt.feature.auth.data.model.RoleDto
import com.empuci.schoolmgt.feature.auth.data.model.ScopeDto
import com.empuci.schoolmgt.feature.auth.data.model.ScopedEntityDto
import com.empuci.schoolmgt.feature.auth.data.model.UserDto
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AssessmentSchedulingIdentityApiTest {
    @Test
    fun identityPreviewPhotoRejectAndConfirmUseSittingScopedRoutes() = runBlocking {
        SchoolApiConfig.configure("https://api.school.test")
        val requests = mutableListOf<Triple<String, String, String>>()
        val http = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            engine {
                addHandler { request ->
                    val url = request.url.toString()
                    val body = (request.body as? io.ktor.http.content.TextContent)?.text.orEmpty()
                    requests += Triple(request.method.value, url, body)
                    when {
                        url.endsWith("/check-ins/identity-preview") ->
                            respond(
                                """{"candidateId":"candidate-1","studentProfileId":"student-1","studentName":"Ada Student","admissionNumber":"A-1","assessmentName":"Mathematics","idCard":{"cardVersion":3,"schoolName":"Greenfield Academy","schoolLogoAssetId":"logo-1","config":{"layout":"CLASSIC","primaryColor":"#123456","accentColor":"#ABCDEF","showBranch":true,"showClass":true,"returnInstructions":"Return to office"}}}""",
                                HttpStatusCode.OK,
                                headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                            )
                        url.endsWith("/candidate-1/photo") ->
                            respond(
                                byteArrayOf(1, 2, 3),
                                HttpStatusCode.OK,
                                headersOf(HttpHeaders.ContentType, "image/jpeg"),
                            )
                        url.endsWith("/missing/photo") ->
                            respond("", HttpStatusCode.NotFound)
                        url.endsWith("/rejections") ->
                            respond("", HttpStatusCode.NoContent)
                        url.endsWith("/check-ins") ->
                            respond("", HttpStatusCode.Created)
                        else -> error("Unexpected assessment identity API request: $url")
                    }
                }
            }
        }
        val branchId = "20000000-0000-4000-8000-000000000001"
        val session = UserSession(
            schoolSlug = "greenfield-academy",
            accessToken = "test-access",
            refreshToken = "test-refresh",
            user = UserDto(
                id = "invigilator",
                email = "invigilator@example.test",
                firstName = "Ada",
                lastName = "Invigilator",
                organizationId = "org",
                assignments = listOf(
                    RoleAssignmentDto(
                        assignmentId = "assignment",
                        role = RoleDto(id = "role", name = "INVIGILATOR"),
                        scope = ScopeDto(
                            type = "BRANCH",
                            organization = ScopedEntityDto("org"),
                            branch = ScopedEntityDto(branchId),
                        ),
                        permissions = listOf("ASSESSMENT_SCHEDULE_VIEW"),
                    ),
                ),
            ),
        )
        val store = object : SessionStore {
            private var saved: UserSession? = null
            override suspend fun save(session: UserSession) { saved = session }
            override suspend fun load(): UserSession? = saved
            override suspend fun clear() { saved = null }
        }
        val manager = SessionManager(store, AuthApi(http))
        manager.openSession(session)
        manager.selectBranch(branchId)
        val api = AssessmentSchedulingApi(AuthenticatedSchoolApiClient(http, manager))

        val preview = api.previewCandidateIdentity("assessment-1", "sitting-1", "opaque-card-token")
        val photo = api.candidateIdentityPhoto("assessment-1", "sitting-1", preview.candidateId)
        val missingPhoto = api.candidateIdentityPhoto("assessment-1", "sitting-1", "missing")
        api.rejectCandidateIdentity("assessment-1", "sitting-1", preview.candidateId)
        api.confirmCandidateCheckIn("assessment-1", "sitting-1", "opaque-card-token")

        assertEquals("Ada Student", preview.studentName)
        assertEquals("#123456", preview.idCard?.config?.primaryColor)
        assertContentEquals(byteArrayOf(1, 2, 3), photo)
        assertEquals(null, missingPhoto)
        assertEquals(5, requests.size)
        assertTrue(requests.all { it.second.startsWith("https://api.school.test/greenfield-academy/api/v1/assessments/assessment-1/sessions/sitting-1") })
        assertTrue(requests[0].third.contains("\"studentCardToken\":\"opaque-card-token\""))
        assertTrue(requests[3].third.contains("\"candidateId\":\"candidate-1\""))
        assertTrue(requests[4].third.contains("\"visualConfirmed\":true"))
        assertEquals(
            setOf("ASSESSMENT_SCHEDULE_VIEW", "ASSESSMENT_MANAGE_INVIGILATORS"),
            EndpointAccess.rule(
                "POST",
                "/assessments/{assessmentId}/sessions/{sessionId}/check-ins",
            )!!.any.toSet(),
        )
    }
}
