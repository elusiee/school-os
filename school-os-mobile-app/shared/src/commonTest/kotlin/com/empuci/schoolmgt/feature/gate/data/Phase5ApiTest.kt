package com.empuci.schoolmgt.feature.gate.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolApiConfig
import com.empuci.schoolmgt.core.security.*
import com.empuci.schoolmgt.feature.auth.data.AuthApi
import com.empuci.schoolmgt.feature.auth.data.model.*
import com.empuci.schoolmgt.feature.childsafety.data.ChildSafetyApi
import com.empuci.schoolmgt.feature.childsafety.data.PickupAuthorizeRequest
import com.empuci.schoolmgt.feature.childsafety.data.ParentPickupPreferenceRequest
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.test.*

class Phase5ApiTest {

    private data class Call(
        val method: String,
        val url: String,
        val body: String,
        val branchHeader: String?,
        val cacheControl: String?,
        val accept: String?,
    )

    private fun harness(handler: (String, String, String) -> String = { _, _, _ -> "{}" }): Triple<GateApi, ChildSafetyApi, MutableList<Call>> {
        SchoolApiConfig.configure("https://api.school.test")
        val calls = mutableListOf<Call>()
        val http = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            engine {
                addHandler { request ->
                    val url = request.url.toString()
                    calls += Call(
                        request.method.value,
                        url,
                        "",
                        request.headers["X-Active-Branch"],
                        request.headers[HttpHeaders.CacheControl],
                        request.headers[HttpHeaders.Accept],
                    )
                    respond(handler(request.method.value, url, ""), HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentType, "application/json"))
                }
            }
        }
        val session = UserSession("greenfield-academy", "token", "refresh",
            UserDto("u", "a@b.c", "A", "B", organizationId = "org",
                assignments = listOf(RoleAssignmentDto("a", RoleDto("r", "SCHOOL_OWNER"),
                    ScopeDto("BRANCH", organization = ScopedEntityDto("org"), branch = ScopedEntityDto(BRANCH))))))
        val store = object : SessionStore {
            var saved: UserSession? = null
            override suspend fun save(s: UserSession) { saved = s }
            override suspend fun load(): UserSession? = saved
            override suspend fun clear() { saved = null }
        }
        val manager = SessionManager(store, AuthApi(http))
        runBlocking { manager.openSession(session) }
        manager.selectBranch(BRANCH)
        val client = AuthenticatedSchoolApiClient(http, manager)
        return Triple(GateApi(client), ChildSafetyApi(client), calls)
    }

    @Test
    fun gateReadsUseBranchScopeAndQueryFilters() = runBlocking {
        val (api, _, calls) = harness { method, url, _ -> when {
            method == "GET" && url.contains("/gate/dashboard") -> """{"eligibleStudents":10,"arrived":7,"currentlyOnCampus":4}"""
            method == "GET" && url.contains("/gate/campus") -> """[]"""
            method == "GET" && url.contains("/gate/activity") -> """{"content":[],"page":{"size":20,"number":0,"totalElements":0,"totalPages":0}}"""
            else -> "{}"
        } }

        val stats = api.dashboard("2026-12-05")
        val campus = api.campus(page = 1, size = 50, search = "Ada", date = "2026-12-05")
        val activity = api.activity(page = 2, eventType = "ARRIVAL", search = "John")

        assertEquals(10L, stats.eligibleStudents)
        assertTrue(campus.isEmpty())
        assertTrue(activity.content.isEmpty())
        assertTrue(calls.all { it.method == "GET" })
        assertTrue(calls.all { it.url.contains("/greenfield-academy/api/v1/gate/") })
        assertTrue(calls.all { it.branchHeader == BRANCH })
        assertTrue(calls[0].url.contains("date=2026-12-05"))
        assertTrue(calls[1].url.contains("page=1") && calls[1].url.contains("size=50") && calls[1].url.contains("search=Ada"))
        assertTrue(calls[2].url.contains("eventType=ARRIVAL") && calls[2].url.contains("page=2"))
    }

    @Test
    fun gateMutationsPostExpectedPathsAndBodies() = runBlocking {
        val (api, _, calls) = harness { method, _, _ -> when (method) {
            "POST" -> """{"id":"evt-1","studentProfileId":"$STUDENT","eventType":"ARRIVAL"}"""
            else -> "{}"
        } }

        val arrival = api.recordArrival(GateMovementRequest(STUDENT, method = "QR"))
        api.settings()
        api.updateSettings(BRANCH, GateSettingsUpdateRequest(pickupVerificationRequired = false, gracePeriodMinutes = 10))

        assertEquals("evt-1", arrival.id)
        assertEquals("POST", calls[0].method)
        assertTrue(calls[0].url.endsWith("/gate/arrivals"))
        assertTrue(calls.none { it.url.endsWith("/gate/departures") })
        assertEquals("PATCH", calls[2].method)
        assertTrue(calls[2].url.endsWith("/gate/settings/$BRANCH"))
    }

    @Test
    fun selfDismissalUsesPreviewAndExplicitConfirmEndpoints() = runBlocking {
        val token = "t".repeat(43)
        val (api, _, calls) = harness { method, url, _ -> when {
            method == "POST" && url.endsWith("/gate/dismissals/preview") ->
                """{"qrType":"STUDENT_ID","studentProfileId":"$STUDENT","studentName":"Ada Student","admissionNumber":"A-1","branchId":"$BRANCH","branchName":"Main","className":"Grade 4","classSectionName":"Blue","cardVersion":2,"currentlyOnCampus":true,"decision":{"allowed":true,"code":"ALLOWED","explanation":"Dismissal requirements are satisfied."}}"""
            method == "POST" && url.endsWith("/gate/dismissals/confirm") ->
                """{"id":"dismissal-1","studentProfileId":"$STUDENT","eventType":"DEPARTURE"}"""
            else -> "{}"
        } }

        val preview = api.previewDismissal(GateDismissalPreviewRequest(token))
        val confirmed = api.confirmDismissal(GateDismissalConfirmRequest(token, notes = "Staff confirmed"))

        assertTrue(preview.decision.allowed)
        assertEquals("Ada Student", preview.studentName)
        assertEquals("DEPARTURE", confirmed.eventType)
        assertEquals(listOf("POST", "POST"), calls.map { it.method })
        assertTrue(calls[0].url.endsWith("/gate/dismissals/preview"))
        assertTrue(calls[1].url.endsWith("/gate/dismissals/confirm"))
        assertTrue(calls.all { it.branchHeader == BRANCH })
    }

    @Test
    fun legacyGateQrIsSubmittedVerbatimToPreview() = runBlocking {
        val (api, _, calls) = harness { method, url, _ -> when {
            method == "POST" && url.endsWith("/gate/dismissals/preview") ->
                """{"qrType":"LEGACY_STUDENT_LOOKUP","studentProfileId":"$STUDENT","studentName":"Ada Student","decision":{"allowed":false,"code":"STUDENT_CARD_REQUIRED","explanation":"Use an active student card."}}"""
            else -> "{}"
        } }

        val result = api.previewDismissal(GateDismissalPreviewRequest("GATE:$STUDENT"))

        assertEquals("LEGACY_STUDENT_LOOKUP", result.qrType)
        assertEquals("STUDENT_CARD_REQUIRED", result.decision.code)
        assertEquals(1, calls.size)
        assertTrue(calls.single().url.endsWith("/gate/dismissals/preview"))
    }

    @Test
    fun dismissalPhotoUsesPrivateBranchPhotoRouteWithoutCache() = runBlocking {
        val (api, _, calls) = harness { _, _, _ -> "image-bytes" }

        assertTrue(api.dismissalStudentPhoto(STUDENT)?.isNotEmpty() == true)

        assertEquals("GET", calls.single().method)
        assertTrue(calls.single().url.endsWith("/gate/dismissals/students/$STUDENT/photo"))
        assertEquals("no-cache", calls.single().cacheControl)
        assertTrue(calls.single().accept.orEmpty().contains("image/png"))
        assertEquals(BRANCH, calls.single().branchHeader)
    }

    @Test
    fun dismissalManagementUsesParentAndSchoolEndpoints() = runBlocking {
        val (gate, childSafety, calls) = harness { method, url, _ -> when {
            method == "GET" && url.endsWith("/gate/settings/$BRANCH/dismissal-policy") ->
                """{"branchId":"$BRANCH","branchName":"Main","pickupVerificationRequired":false,"selfDismissalEnabled":false,"parentManagementEnabled":true,"schoolManagementEnabled":true,"eligibleClassIds":[],"eligibleClasses":[],"windows":[{"dayOfWeek":1,"startTime":"14:00:00","endTime":"16:00:00"}]}"""
            method == "PUT" && url.endsWith("/gate/settings/$BRANCH/dismissal-policy") ->
                """{"branchId":"$BRANCH","pickupVerificationRequired":false,"selfDismissalEnabled":true,"parentManagementEnabled":true,"schoolManagementEnabled":true,"eligibleClassIds":[],"eligibleClasses":[],"windows":[]}"""
            method == "GET" && url.endsWith("/gate/students/$STUDENT/dismissal-authorization") ||
                method == "PUT" && url.endsWith("/gate/students/$STUDENT/dismissal-authorization") ||
                method == "POST" && url.endsWith("/suspend") ||
                method == "POST" && url.endsWith("/reinstate") ->
                """{"studentProfileId":"$STUDENT","studentName":"Ada Student","effectiveDecision":{"allowed":false,"code":"SUSPENDED","explanation":"Suspended"},"history":[{"id":"h1","source":"SCHOOL","action":"SCHOOL_DISABLED","reason":"Review","beforeState":{},"afterState":{},"recordedAt":"2026-12-01T10:00:00Z"}]}"""
            method == "GET" && url.endsWith("/parents/me/gate/children/$STUDENT/dismissal-authorization") ||
                method == "PUT" && url.endsWith("/parents/me/gate/children/$STUDENT/dismissal-authorization") ->
                """{"studentProfileId":"$STUDENT","studentName":"Ada Student","className":"Grade 4","branchPolicy":{"branchId":"$BRANCH","pickupVerificationRequired":false,"selfDismissalEnabled":false,"parentManagementEnabled":true,"schoolManagementEnabled":true,"eligibleClassIds":[],"eligibleClasses":[],"windows":[]},"parentDecision":{"source":"PARENT","status":"ENABLED","windows":[{"dayOfWeek":1,"startTime":"14:00:00","endTime":"16:00:00"}],"reason":"Enabled"},"effectiveDecision":{"allowed":false,"code":"SELF_DISMISSAL_DISABLED","explanation":"Disabled by policy"},"history":[{"id":"h2","source":"PARENT","action":"PARENT_ENABLED","reason":"Enabled","beforeState":{},"afterState":{},"recordedAt":"2026-12-01T10:00:00Z"}]}"""
            else -> "{}"
        } }

        assertFalse(gate.dismissalPolicy(BRANCH).pickupVerificationRequired)
        assertFalse(gate.updateDismissalPolicy(BRANCH, GateDismissalPolicyUpdateRequest(
            selfDismissalEnabled = true, parentManagementEnabled = true, schoolManagementEnabled = true,
            windows = listOf(DismissalTimeWindowRequest(1, "14:00", "16:00")),
        )).pickupVerificationRequired)
        assertEquals(1, gate.studentDismissalState(STUDENT).history.size)
        assertEquals(1, gate.updateStudentDismissal(STUDENT, SchoolDismissalUpdateRequest(
            status = "DISABLED", reason = "Review",
        )).history.size)
        assertEquals(1, gate.suspendStudentDismissal(STUDENT, StudentDismissalSuspensionRequest("Review")).history.size)
        assertEquals(1, gate.reinstateStudentDismissal(STUDENT, StudentDismissalReinstatementRequest("Reviewed")).history.size)
        val parentState = childSafety.dismissalState(STUDENT)
        assertEquals("SELF_DISMISSAL_DISABLED", parentState.effectiveDecision?.code)
        assertEquals("PARENT_ENABLED", parentState.history.single().action)
        assertEquals("16:00:00", parentState.parentDecision?.windows?.single()?.endTime)
        assertEquals(1, childSafety.updateDismissalState(STUDENT, ParentDismissalUpdateRequest(
            enabled = false,
        )).history.size)

        assertEquals(listOf("GET", "PUT", "GET", "PUT", "POST", "POST", "GET", "PUT"), calls.map { it.method })
        assertTrue(calls[0].url.endsWith("/gate/settings/$BRANCH/dismissal-policy"))
        assertTrue(calls[1].url.endsWith("/gate/settings/$BRANCH/dismissal-policy"))
        assertTrue(calls[2].url.endsWith("/gate/students/$STUDENT/dismissal-authorization"))
        assertTrue(calls[3].url.endsWith("/gate/students/$STUDENT/dismissal-authorization"))
        assertTrue(calls[4].url.endsWith("/gate/students/$STUDENT/dismissal-authorization/suspend"))
        assertTrue(calls[5].url.endsWith("/gate/students/$STUDENT/dismissal-authorization/reinstate"))
        assertTrue(calls[6].url.endsWith("/parents/me/gate/children/$STUDENT/dismissal-authorization"))
        assertTrue(calls[7].url.endsWith("/parents/me/gate/children/$STUDENT/dismissal-authorization"))
        assertEquals(BRANCH, calls[0].branchHeader)
        assertEquals(BRANCH, calls[6].branchHeader)
    }

    @Test
    fun pickupAndCardWorkflowsUseExactEndpoints() = runBlocking {
        val (api, _, calls) = harness { method, url, _ -> when {
            method == "POST" && url.endsWith("/gate/pickups/verify") -> """{"credentialId":"GC-1","status":"VALID","studentName":"Ada"}"""
            method == "POST" && url.endsWith("/gate/pickups/release") -> """{"releaseId":"r1","status":"COMPLETED","releaseMethod":"PICKUP_QR"}"""
            method == "POST" && url.endsWith("/gate/pickups/exceptional-release") -> """{"releaseId":"r2","status":"EXCEPTIONAL"}"""
            method == "POST" && url.endsWith("/gate/student-cards/scan") -> """{"studentProfileId":"$STUDENT","currentlyOnCampus":true}"""
            method == "POST" && url.endsWith("/issue") -> """{"studentProfileId":"$STUDENT","token":"abc","cardVersion":2}"""
            method == "GET" && url.endsWith("/gate/student-cards/settings") -> """{"layout":"CLASSIC","primaryColor":"#164E63"}"""
            else -> "{}"
        } }

        val verified = api.verifyPickup(PickupVerifyRequest("GC-1", "secret"))
        val released = api.releasePickup(PickupReleaseRequest("GC-1", "secret", "PICKUP_QR", COLLECTOR))
        val exceptional = api.exceptionalRelease(PickupExceptionalReleaseRequest("auth-1", COLLECTOR, "Collector", "VISUAL_ID_CHECK", "Late"))
        val scanned = api.scanCard(StudentIdCardScanRequest("t".repeat(43)))
        val issued = api.issueCard(STUDENT)
        val config = api.cardSettings()

        assertEquals("VALID", verified.status)
        assertEquals("COMPLETED", released.status)
        assertEquals("EXCEPTIONAL", exceptional.status)
        assertTrue(scanned.currentlyOnCampus)
        assertEquals("SCHOOL-OS-ID:abc", issued.qrPayload)
        assertEquals("CLASSIC", config.layout)
        assertEquals(listOf("POST", "POST", "POST", "POST", "POST", "GET"), calls.map { it.method })
        assertTrue(calls[0].url.endsWith("/gate/pickups/verify"))
        assertTrue(calls[1].url.endsWith("/gate/pickups/release"))
        assertTrue(calls[2].url.endsWith("/gate/pickups/exceptional-release"))
        assertTrue(calls[3].url.endsWith("/gate/student-cards/scan"))
        assertTrue(calls[4].url.endsWith("/gate/student-cards/students/$STUDENT/issue"))
    }

    @Test
    fun currentPickupRequirementAndParentPreferenceEndpointsAreUsed() = runBlocking {
        val (gate, childSafety, calls) = harness { method, url, _ -> when {
            method == "GET" && url.endsWith("/gate/students/$STUDENT/pickup-requirement") ->
                """{"required":true,"ruleId":"rule-1","effectivePickupRequired":true,"policyEvaluationAvailable":true,"ordinaryReleaseBlocked":false,"policyExplanation":"Pickup is required."}"""
            method == "PUT" && url.endsWith("/gate/students/$STUDENT/pickup-requirement") ->
                """"rule-2""""
            method == "GET" && url.endsWith("/parents/me/gate/pickup-preferences") ->
                """{"children":[{"studentProfileId":"$STUDENT","pickupRequired":true,"canManage":true,"rules":[{"ruleId":"rule-2","reason":"Family preference","expression":{"schemaVersion":2,"root":{"op":"AND","children":[{"type":"WEEKDAY","values":[1,2,3,4,5]}]}}}],"effectivePickupRequired":true,"policyEvaluationAvailable":true,"ordinaryReleaseBlocked":false,"policyExplanation":"Pickup is required."}]}"""
            method == "PUT" && url.endsWith("/parents/me/gate/pickup-preferences") ->
                """"receipt-1""""
            else -> "{}"
        } }

        val current = gate.studentPickupRequirement(STUDENT)
        val updatedRuleId = gate.updateStudentPickupRequirement(
            STUDENT,
            StudentPickupRequirementRequest(required = true, reason = "School safety"),
        )
        val preferences = childSafety.pickupPreferences()
        val receipt = childSafety.updatePickupPreferences(
            ParentPickupPreferenceRequest(
                operationId = "d6f4ec78-0831-4e50-a216-fdc52fbd2780",
                enabled = true,
                studentIds = listOf(STUDENT),
                reason = "Parent preference",
                expression = emptyMap(),
            ),
        )

        assertTrue(current.required)
        assertEquals("rule-2", updatedRuleId)
        assertEquals(true, preferences.children.single().effectivePickupRequired)
        assertEquals("receipt-1", receipt)
        assertEquals(
            listOf("GET", "PUT", "GET", "PUT"),
            calls.map { it.method },
        )
        assertTrue(calls[0].url.endsWith("/gate/students/$STUDENT/pickup-requirement"))
        assertTrue(calls[1].url.endsWith("/gate/students/$STUDENT/pickup-requirement"))
        assertTrue(calls[2].url.endsWith("/parents/me/gate/pickup-preferences"))
        assertTrue(calls[3].url.endsWith("/parents/me/gate/pickup-preferences"))
    }

    @Test
    fun childSafetyUsesParentPathsAndCreatesAuthorizations() = runBlocking {
        val secret = "s".repeat(64)
        val (_, api, calls) = harness { method, url, _ -> when {
            method == "GET" && url.endsWith("/parents/me/children/summary") -> """[{"studentProfileId":"$STUDENT","firstName":"Ada","lastName":"Student","branchName":"Main Campus"}]"""
            method == "GET" && url.endsWith("/summary") -> """{"studentProfileId":"$STUDENT","presenceStatus":"INSIDE"}"""
            method == "GET" && url.endsWith("/timeline") -> """[{"eventType":"ARRIVAL"}]"""
            method == "GET" && url.endsWith("/authorizations") -> """[]"""
            method == "POST" -> """{"authorizationId":"a1","credentialCode":"GC-ABCD","credentialSecret":"$secret"}"""
            else -> "{}"
        } }

        val children = api.children()
        val summary = api.summary(STUDENT)
        val timeline = api.timeline(STUDENT)
        val authorizations = api.authorizations(STUDENT)
        val created = api.authorize(STUDENT, PickupAuthorizeRequest(STUDENT, "SELF", validDays = 7))
        api.cancel("a1", "No longer needed")

        assertEquals("Ada Student · Main Campus", children.single().displayLabel)
        assertEquals("INSIDE", summary.presenceStatus)
        assertEquals("ARRIVAL", timeline.single().eventType)
        assertTrue(authorizations.isEmpty())
        assertEquals("PICKUP:GC-ABCD:$secret", created.qrPayload)
        assertTrue(calls[0].url.endsWith("/parents/me/children/summary"))
        assertTrue(calls[1].url.endsWith("/parents/me/gate/children/$STUDENT/summary"))
        assertTrue(calls[3].url.endsWith("/parents/me/gate/children/$STUDENT/authorizations"))
        assertEquals("POST", calls[4].method)
        assertTrue(calls[5].url.endsWith("/parents/me/gate/authorizations/a1/cancel"))
    }

    @Test
    fun qrPayloadHelpersHandleCardAndPickupFormats() {
        assertEquals("TOKEN", normalizeScannedValue("SCHOOL-OS-ID:TOKEN"))
        assertTrue(isPickupQr("PICKUP:GC-1:secret"))
        assertFalse(isPickupQr("PICKUP:GC-1"))
        assertFalse(isPickupQr("SCHOOL-OS-ID:TOKEN"))

        val token = "t".repeat(43)
        assertEquals(
            GateQrPayload.StudentCard(token),
            dispatchGateQr("SCHOOL-OS-ID:$token", GateQrContext.MOVEMENT),
        )
        assertEquals(
            GateQrPayload.PickupCredential("GC-1", "one-time-secret"),
            dispatchGateQr("PICKUP:GC-1:one-time-secret", GateQrContext.PICKUP),
        )
        assertEquals(
            GateQrPayload.LegacyStudentLookup(STUDENT),
            dispatchGateQr("GATE:$STUDENT", GateQrContext.MOVEMENT),
        )
        assertEquals(GateQrPayload.Invalid, dispatchGateQr("GATE:$STUDENT", GateQrContext.PICKUP))
        assertEquals(GateQrPayload.Invalid, dispatchGateQr("SCHOOL-OS-ID:$token", GateQrContext.PICKUP))
        assertEquals(GateQrPayload.Invalid, dispatchGateQr("PICKUP:GC-1", GateQrContext.PICKUP))
    }

    @Test
    fun requestBodiesSerializeWithBackendFieldNames() {
        val json = Json { explicitNulls = false }
        val movement = json.encodeToString(GateMovementRequest(STUDENT, method = "QR", notes = "Scanned"))
        assertTrue(movement.contains("\"studentProfileId\"") && movement.contains("\"method\":\"QR\""))
        val release = json.encodeToString(PickupReleaseRequest("GC-1", "secret", "PICKUP_QR", COLLECTOR))
        assertTrue(release.contains("\"releaseMethod\":\"PICKUP_QR\"") && release.contains("\"collectorId\""))
        val settings = json.encodeToString(GateSettingsUpdateRequest(gracePeriodMinutes = 10, pickupVerificationRequired = false))
        assertTrue(settings.contains("\"gracePeriodMinutes\":10") && !settings.contains("dismissalTime"))
        val preview = json.encodeToString(GateDismissalPreviewRequest("card-token"))
        assertEquals("""{"token":"card-token"}""", preview)
        val legacyPreview = json.encodeToString(GateDismissalPreviewRequest("GATE:$STUDENT"))
        assertEquals("""{"token":"GATE:$STUDENT"}""", legacyPreview)
        val confirm = json.encodeToString(GateDismissalConfirmRequest("card-token", notes = "Staff confirmed"))
        assertTrue(confirm.contains("\"token\":\"card-token\"") && confirm.contains("\"notes\":\"Staff confirmed\""))
        val branchPolicy = json.encodeToString(GateDismissalPolicyUpdateRequest(
            selfDismissalEnabled = true,
            parentManagementEnabled = true,
            schoolManagementEnabled = false,
            minimumAge = 10,
            eligibleClassIds = setOf(STUDENT),
            windows = listOf(DismissalTimeWindowRequest(1, "14:00", "16:00")),
        ))
        assertTrue(branchPolicy.contains("\"pickupVerificationRequired\"").not())
        assertTrue(branchPolicy.contains("\"selfDismissalEnabled\":true") && branchPolicy.contains("\"eligibleClassIds\""))
        val parentDecision = json.encodeToString(ParentDismissalUpdateRequest(
            enabled = true,
            windows = listOf(DismissalTimeWindowRequest(1, "14:00", "16:00")),
        ))
        assertTrue(parentDecision.contains("\"enabled\":true") && parentDecision.contains("\"dayOfWeek\":1"))
        val authorize = json.encodeToString(PickupAuthorizeRequest(STUDENT, "DELEGATED", "Collector", "Parent", validDays = 7))
        assertTrue(authorize.contains("\"authorizationType\":\"DELEGATED\"") && authorize.contains("\"validDays\":7"))
    }

    private companion object {
        const val BRANCH = "20000000-0000-4000-8000-000000000001"
        const val STUDENT = "30000000-0000-4000-8000-000000000001"
        const val COLLECTOR = "40000000-0000-4000-8000-000000000001"
    }
}
