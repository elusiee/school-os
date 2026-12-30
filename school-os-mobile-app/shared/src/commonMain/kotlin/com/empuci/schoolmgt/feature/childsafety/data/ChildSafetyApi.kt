package com.empuci.schoolmgt.feature.childsafety.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.feature.gate.data.ParentDismissalUpdateRequest
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Parent child-safety API. These routes are relationship-scoped and deliberately use
 * ORGANIZATION scope: the active branch header must not narrow a parent to one campus,
 * because a parent can have children on different branches.
 */
class ChildSafetyApi(private val client: AuthenticatedSchoolApiClient) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val scope = SchoolRequestScope.ORGANIZATION

    private suspend fun get(path: String, block: (io.ktor.client.request.HttpRequestBuilder.() -> Unit)? = null): String =
        client.request(path, HttpMethod.Get, scope) { block?.invoke(this) }.bodyAsText()

    private suspend fun post(path: String, body: String? = null): String =
        client.request(path, HttpMethod.Post, scope) {
            if (body != null) {
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }.bodyAsText()

    private suspend fun put(path: String, body: String): String =
        client.request(path, HttpMethod.Put, scope) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.bodyAsText()

    suspend fun children(): List<ChildSummaryDto> = json.decodeFromString(get("/parents/me/children/summary"))

    suspend fun summary(studentId: String): ParentGateSummaryDto =
        json.decodeFromString(get("/parents/me/gate/children/$studentId/summary"))

    suspend fun timeline(studentId: String, from: String? = null, to: String? = null): List<ParentGateTimelineItemDto> =
        json.decodeFromString(get("/parents/me/gate/children/$studentId/timeline") {
            from?.let { url.parameters.append("from", it) }
            to?.let { url.parameters.append("to", it) }
        })

    suspend fun authorizations(studentId: String): List<ParentGateAuthorizationDto> =
        json.decodeFromString(get("/parents/me/gate/children/$studentId/authorizations"))

    suspend fun dismissalState(studentId: String): ParentDismissalStateDto =
        json.decodeFromString(get("/parents/me/gate/children/$studentId/dismissal-authorization"))

    suspend fun updateDismissalState(
        studentId: String,
        request: ParentDismissalUpdateRequest,
    ): ParentDismissalStateDto = json.decodeFromString(
        put("/parents/me/gate/children/$studentId/dismissal-authorization", json.encodeToString(request))
    )

    suspend fun updatePickupPreferences(request: ParentPickupPreferenceRequest): String =
        json.decodeFromString(put("/parents/me/gate/pickup-preferences", json.encodeToString(request)))

    suspend fun pickupPreferences(): ParentPickupPreferencesDto =
        json.decodeFromString(get("/parents/me/gate/pickup-preferences"))

    suspend fun authorize(studentId: String, request: PickupAuthorizeRequest): PickupAuthorizationDto =
        json.decodeFromString(post("/parents/me/gate/children/$studentId/authorizations", json.encodeToString(request)))

    suspend fun childPhoto(studentId: String): ByteArray? = try {
        client.request("/parents/me/gate/children/${studentId.trim()}/photo", HttpMethod.Get, scope) {
            headers[io.ktor.http.HttpHeaders.Accept] = "image/png, image/jpeg, image/webp, */*"
        }.readRawBytes().takeIf { it.isNotEmpty() }
    } catch (e: com.empuci.schoolmgt.core.network.SchoolApiHttpException) {
        if (e.statusCode == 404) null else throw e
    }

    suspend fun cancel(authorizationId: String, reason: String? = null) {
        post("/parents/me/gate/authorizations/$authorizationId/cancel", json.encodeToString(PickupCancelRequest(reason)))
    }
}
