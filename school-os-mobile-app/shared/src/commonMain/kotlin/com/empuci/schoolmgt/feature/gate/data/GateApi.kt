package com.empuci.schoolmgt.feature.gate.data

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

/**
 * Staff gate API. Every operation is branch-scoped through X-Active-Branch; the backend
 * re-checks the permission against the active branch before returning data.
 */
class GateApi(private val client: AuthenticatedSchoolApiClient) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val scope = SchoolRequestScope.ACTIVE_BRANCH

    private suspend fun get(path: String, block: (io.ktor.client.request.HttpRequestBuilder.() -> Unit)? = null): String =
        client.request(path, HttpMethod.Get, scope) { block?.invoke(this) }.bodyAsText()

    private suspend fun mutate(path: String, method: HttpMethod, body: String? = null): String =
        client.request(path, method, scope) {
            if (body != null) {
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }.bodyAsText()

    // Gate movements -------------------------------------------------------

    suspend fun dashboard(date: String? = null): GateDashboardDto = json.decodeFromString(
        get("/gate/dashboard") { date?.let { url.parameters.append("date", it) } }
    )

    suspend fun campus(
        page: Int = 0,
        size: Int = 20,
        search: String? = null,
        classSectionId: String? = null,
        date: String? = null
    ): List<GateCampusEntryDto> = json.decodeFromString(
        get("/gate/campus") {
            url.parameters.append("page", page.toString())
            url.parameters.append("size", size.toString())
            search?.let { url.parameters.append("search", it) }
            classSectionId?.let { url.parameters.append("classSectionId", it) }
            date?.let { url.parameters.append("date", it) }
        }
    )

    suspend fun campusStudentPhoto(studentId: String): ByteArray? = try {
        client.request("/gate/campus/${studentId.trim()}/photo", HttpMethod.Get, scope) {
            headers[io.ktor.http.HttpHeaders.Accept] = "image/png, image/jpeg, image/webp, */*"
        }.readRawBytes().takeIf { it.isNotEmpty() }
    } catch (e: com.empuci.schoolmgt.core.network.SchoolApiHttpException) {
        if (e.statusCode == 404) null else throw e
    }

    suspend fun dismissalStudentPhoto(studentId: String): ByteArray? = try {
        client.request("/gate/dismissals/students/${studentId.trim()}/photo", HttpMethod.Get, scope) {
            headers[io.ktor.http.HttpHeaders.Accept] = "image/png, image/jpeg, image/webp, */*"
            headers[io.ktor.http.HttpHeaders.CacheControl] = "no-cache"
        }.readRawBytes().takeIf { it.isNotEmpty() }
    } catch (e: com.empuci.schoolmgt.core.network.SchoolApiHttpException) {
        if (e.statusCode == 404) null else throw e
    }

    suspend fun recordArrival(request: GateMovementRequest): GateEventDto =
        json.decodeFromString(mutate("/gate/arrivals", HttpMethod.Post, json.encodeToString(request)))

    suspend fun previewDismissal(request: GateDismissalPreviewRequest): GateDismissalPreviewDto =
        json.decodeFromString(mutate("/gate/dismissals/preview", HttpMethod.Post, json.encodeToString(request)))

    suspend fun confirmDismissal(request: GateDismissalConfirmRequest): GateEventDto =
        json.decodeFromString(mutate("/gate/dismissals/confirm", HttpMethod.Post, json.encodeToString(request)))

    suspend fun activity(
        page: Int = 0,
        size: Int = 20,
        search: String? = null,
        eventType: String? = null,
        method: String? = null,
        classification: String? = null,
        from: String? = null,
        to: String? = null
    ): GateActivityPageDto = json.decodeFromString(
        get("/gate/activity") {
            url.parameters.append("page", page.toString())
            url.parameters.append("size", size.toString())
            search?.let { url.parameters.append("search", it) }
            eventType?.let { url.parameters.append("eventType", it) }
            method?.let { url.parameters.append("method", it) }
            classification?.let { url.parameters.append("classification", it) }
            from?.let { url.parameters.append("from", it) }
            to?.let { url.parameters.append("to", it) }
        }
    )

    suspend fun lateArrivals(date: String? = null): List<GateEventDto> = json.decodeFromString(
        get("/gate/late-arrivals") { date?.let { url.parameters.append("date", it) } }
    )

    suspend fun pickupReport(
        page: Int = 0,
        size: Int = 20,
        search: String? = null,
        status: String? = null,
        fromDate: String? = null,
        toDate: String? = null
    ): GatePickupReportPageDto = json.decodeFromString(
        get("/gate/reports/pickups") {
            url.parameters.append("page", page.toString())
            url.parameters.append("size", size.toString())
            search?.let { url.parameters.append("search", it) }
            status?.let { url.parameters.append("status", it) }
            fromDate?.let { url.parameters.append("fromDate", it) }
            toDate?.let { url.parameters.append("toDate", it) }
        }
    )

    suspend fun reconciliation(
        page: Int = 0,
        size: Int = 20,
        search: String? = null,
        date: String? = null
    ): GateReconciliationPageDto = json.decodeFromString(
        get("/gate/reports/reconciliation") {
            url.parameters.append("page", page.toString())
            url.parameters.append("size", size.toString())
            search?.let { url.parameters.append("search", it) }
            date?.let { url.parameters.append("date", it) }
        }
    )

    // Settings -------------------------------------------------------------

    suspend fun settings(): GateSettingsDto = json.decodeFromString(get("/gate/settings"))

    suspend fun updateSettings(branchId: String, request: GateSettingsUpdateRequest): GateSettingsDto =
        json.decodeFromString(mutate("/gate/settings/$branchId", HttpMethod.Patch, json.encodeToString(request)))

    suspend fun dismissalPolicy(branchId: String): DismissalPolicyDto =
        json.decodeFromString(get("/gate/settings/$branchId/dismissal-policy"))

    suspend fun updateDismissalPolicy(
        branchId: String,
        request: GateDismissalPolicyUpdateRequest
    ): DismissalPolicyDto = json.decodeFromString(
        mutate("/gate/settings/$branchId/dismissal-policy", HttpMethod.Put, json.encodeToString(request))
    )

    suspend fun studentDismissalState(studentId: String): StudentDismissalStateDto =
        json.decodeFromString(get("/gate/students/$studentId/dismissal-authorization"))

    suspend fun updateStudentDismissal(
        studentId: String,
        request: SchoolDismissalUpdateRequest
    ): StudentDismissalStateDto = json.decodeFromString(
        mutate("/gate/students/$studentId/dismissal-authorization", HttpMethod.Put, json.encodeToString(request))
    )

    suspend fun studentPickupRequirement(studentId: String): StudentPickupRequirementDto =
        json.decodeFromString(get("/gate/students/$studentId/pickup-requirement"))

    suspend fun updateStudentPickupRequirement(
        studentId: String,
        request: StudentPickupRequirementRequest,
    ): String? {
        val body = mutate(
            "/gate/students/$studentId/pickup-requirement",
            HttpMethod.Put,
            json.encodeToString(request),
        )
        return body.takeIf { it.isNotBlank() }?.let { json.decodeFromString<String?>(it) }
    }

    suspend fun suspendStudentDismissal(
        studentId: String,
        request: StudentDismissalSuspensionRequest
    ): StudentDismissalStateDto = json.decodeFromString(
        mutate("/gate/students/$studentId/dismissal-authorization/suspend", HttpMethod.Post, json.encodeToString(request))
    )

    suspend fun reinstateStudentDismissal(
        studentId: String,
        request: StudentDismissalReinstatementRequest
    ): StudentDismissalStateDto = json.decodeFromString(
        mutate("/gate/students/$studentId/dismissal-authorization/reinstate", HttpMethod.Post, json.encodeToString(request))
    )

    // Pickup workflow ------------------------------------------------------

    suspend fun verifyPickup(request: PickupVerifyRequest): PickupCredentialDto =
        json.decodeFromString(mutate("/gate/pickups/verify", HttpMethod.Post, json.encodeToString(request)))

    suspend fun releasePickup(request: PickupReleaseRequest): PickupReleaseDto =
        json.decodeFromString(mutate("/gate/pickups/release", HttpMethod.Post, json.encodeToString(request)))

    suspend fun exceptionalRelease(request: PickupExceptionalReleaseRequest): PickupReleaseDto =
        json.decodeFromString(mutate("/gate/pickups/exceptional-release", HttpMethod.Post, json.encodeToString(request)))

    // Student ID cards -----------------------------------------------------

    suspend fun scanCard(request: StudentIdCardScanRequest): StudentIdCardScanDto =
        json.decodeFromString(mutate("/gate/student-cards/scan", HttpMethod.Post, json.encodeToString(request)))

    suspend fun cardSettings(): StudentIdCardConfigDto =
        json.decodeFromString(get("/gate/student-cards/settings"))

    suspend fun saveCardSettings(request: StudentIdCardConfigRequest): StudentIdCardConfigDto =
        json.decodeFromString(mutate("/gate/student-cards/settings", HttpMethod.Put, json.encodeToString(request)))

    suspend fun issueCard(studentId: String): StudentIdCardIssueDto =
        json.decodeFromString(mutate("/gate/student-cards/students/$studentId/issue", HttpMethod.Post))

    suspend fun viewCard(studentId: String): StudentIdCardIssueDto =
        json.decodeFromString(get("/gate/student-cards/students/$studentId/view"))

    suspend fun revokeCard(studentId: String): RevokedDto =
        json.decodeFromString(mutate("/gate/student-cards/students/$studentId/revoke", HttpMethod.Post))

    suspend fun getCardAsset(studentId: String, assetId: String): ByteArray? {
        return runCatching {
            val response = client.request(
                "/gate/student-cards/students/${studentId.trim()}/assets/${assetId.trim()}",
                HttpMethod.Get,
                scope
            )
            response.readRawBytes().takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    suspend fun cardStatus(studentId: String): StudentIdCardStatusDto =
        json.decodeFromString(get("/gate/student-cards/students/$studentId"))
}

