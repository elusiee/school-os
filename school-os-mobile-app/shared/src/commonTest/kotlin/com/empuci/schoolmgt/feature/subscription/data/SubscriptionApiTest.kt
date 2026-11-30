package com.empuci.schoolmgt.feature.subscription.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolApiConfig
import com.empuci.schoolmgt.core.security.*
import com.empuci.schoolmgt.feature.auth.data.model.*
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import kotlin.test.*

class SubscriptionApiTest {

    private fun client(handler: suspend (String, String) -> Pair<String, String>): Pair<SubscriptionApi, MutableList<Pair<String, String>>> {
        SchoolApiConfig.configure("https://api.school.test")
        val calls = mutableListOf<Pair<String, String>>()
        val http = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            engine {
                addHandler { request ->
                    val url = request.url.toString()
                    val body = if (request.method.value == "GET") "" else request.body.toString()
                    calls += request.method.value to url
                    val (payload, contentType) = handler(request.method.value, url)
                    respond(payload, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, contentType))
                }
            }
        }
        val session = UserSession(
            schoolSlug = "greenfield-academy",
            accessToken = "token",
            refreshToken = "refresh",
            user = UserDto("u", "a@b.c", "A", "B", organizationId = "org",
                assignments = listOf(RoleAssignmentDto("a", RoleDto("r", "SCHOOL_OWNER"),
                    ScopeDto("BRANCH", organization = ScopedEntityDto("org"), branch = ScopedEntityDto("20000000-0000-4000-8000-000000000001")))))
        )
        val store = object : SessionStore {
            var saved: UserSession? = null
            override suspend fun save(session: UserSession) { saved = session }
            override suspend fun load(): UserSession? = saved
            override suspend fun clear() { saved = null }
        }
        val manager = SessionManager(store, com.empuci.schoolmgt.feature.auth.data.AuthApi(http))
        kotlinx.coroutines.runBlocking { manager.openSession(session) }
        manager.selectBranch("20000000-0000-4000-8000-000000000001")
        return SubscriptionApi(AuthenticatedSchoolApiClient(http, manager)) to calls
    }

    @Test
    fun loadsSubscriptionAndPayments() = kotlinx.coroutines.runBlocking {
        val (api, calls) = client { _, url -> when {
            url.endsWith("/subscription/current") -> Pair("{\"id\":\"s1\",\"status\":\"ACTIVE\",\"active\":true,\"planName\":\"Pro\"}", "application/json")
            url.endsWith("/subscription/payments") -> Pair("[{\"id\":\"p1\",\"reference\":\"SUB-1\",\"provider\":\"PAYSTACK\",\"status\":\"PENDING\",\"amount\":\"1000\",\"currency\":\"NGN\"}]", "application/json")
            url.endsWith("/subscription/plans") -> Pair("[]", "application/json")
            url.endsWith("/subscription/resources") -> Pair("[]", "application/json")
            url.endsWith("/subscription/providers") -> Pair("{\"PAYSTACK\":\"Paystack\"}", "application/json")
            else -> Pair("{}", "application/json")
        } }

        val current = api.current()
        val payments = api.payments()
        val plans = api.plans()
        val providers = api.providers()

        assertEquals("Pro", current?.planName)
        assertTrue(current?.active == true)
        assertEquals("SUB-1", payments.single().reference)
        assertTrue(plans.isEmpty())
        assertEquals("Paystack", providers["PAYSTACK"])
        assertTrue(calls.all { it.second.startsWith("https://api.school.test/greenfield-academy/api/v1/subscription") })
    }

    @Test
    fun checkoutAndVerifyUseTenantRoutes() = kotlinx.coroutines.runBlocking {
        val (api, calls) = client { _, url -> when {
            url.endsWith("/subscription/checkout") -> Pair("{\"paymentId\":\"p2\",\"reference\":\"SUB-2\",\"provider\":\"PAYSTACK\",\"status\":\"PENDING\",\"checkoutUrl\":\"https://checkout.paystack.com/x\",\"amount\":\"1000\",\"currency\":\"NGN\"}", "application/json")
            url.endsWith("/verify") -> Pair("{}", "application/json")
            else -> Pair("{}", "application/json")
        } }

        val session = api.checkout("plan-1", 2, "PAYSTACK", "a@b.c")
        api.verify("SUB-2")

        assertEquals("SUB-2", session.reference)
        assertTrue(calls.any { it.first == "POST" && it.second.endsWith("/subscription/checkout") })
        assertTrue(calls.any { it.first == "POST" && it.second.endsWith("/subscription/payments/SUB-2/verify") })
    }
}
