package com.empuci.schoolmgt.feature.finance.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolApiConfig
import com.empuci.schoolmgt.core.security.*
import com.empuci.schoolmgt.feature.auth.data.AuthApi
import com.empuci.schoolmgt.feature.auth.data.model.*
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlin.test.*

class FinanceSettingsApiTest {

    private fun api(handler: (String, String, String) -> String): Pair<FinanceApi, MutableList<Triple<String, String, String>>> {
        SchoolApiConfig.configure("https://api.school.test")
        val calls = mutableListOf<Triple<String, String, String>>()
        val http = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            engine {
                addHandler { request ->
                    val url = request.url.toString()
                    calls += Triple(request.method.value, url,
                        request.headers[HttpHeaders.ContentType] ?: "")
                    respond(handler(request.method.value, url, ""), HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentType, "application/json"))
                }
            }
        }
        val session = UserSession("greenfield-academy", "token", "refresh",
            UserDto("u", "a@b.c", "A", "B", organizationId = "org",
                assignments = listOf(RoleAssignmentDto("a", RoleDto("r", "SCHOOL_OWNER"),
                    ScopeDto("BRANCH", organization = ScopedEntityDto("org"), branch = ScopedEntityDto("20000000-0000-4000-8000-000000000001"))))))
        val store = object : SessionStore {
            var saved: UserSession? = null
            override suspend fun save(s: UserSession) { saved = s }
            override suspend fun load(): UserSession? = saved
            override suspend fun clear() { saved = null }
        }
        val manager = SessionManager(store, AuthApi(http))
        kotlinx.coroutines.runBlocking { manager.openSession(session) }
        manager.selectBranch("20000000-0000-4000-8000-000000000001")
        return FinanceApi(AuthenticatedSchoolApiClient(http, manager)) to calls
    }

    @Test
    fun loadsPaymentSettingsCurrencyAndInstructions() = kotlinx.coroutines.runBlocking {
        val (api, calls) = api { _, url, _ -> when {
            url.endsWith("/finance/payment-settings") -> """{"manualPaymentEnabled":true,"bankDetails":"Bank: ABC\nAccount: 123","paymentInstructions":"Quote student name","paymentProvider":"PAYSTACK","paystackPublicKey":"pk_test","paystackSecretConfigured":true}"""
            url.endsWith("/finance/school-currency") -> """{"currency":"USD","symbol":"$","locale":"en-US"}"""
            url.endsWith("/finance/payment-instructions") -> """{"manualPaymentEnabled":true,"bankDetails":"Bank: ABC","paymentInstructions":"Quote student name","onlineCheckoutEnabled":true}"""
            else -> "{}"
        } }

        val settings = api.paymentSettings("USD")
        val currency = api.currency()
        val instructions = api.paymentInstructions()

        assertTrue(settings.manualPaymentEnabled)
        assertTrue(settings.paystackSecretConfigured)
        assertEquals("USD", settings.currency)
        assertEquals("USD", currency.code)
        assertTrue(instructions.onlineCheckoutEnabled)
        assertEquals(setOf("GET"), calls.map { it.first }.toSet())
    }

    @Test
    fun transactionListCarriesStatusAndSort() = kotlinx.coroutines.runBlocking {
        val (api, calls) = api { _, _, _ -> """{"content":[],"number":0,"totalPages":0,"last":true}""" }
        api.transactions("TRF-1", null, 0, "PENDING", "amount", "desc")
        val url = calls.single().second
        assertTrue(url.contains("status=PENDING"))
        assertTrue(url.contains("sortBy=amount"))
        assertTrue(url.contains("direction=desc"))
    }

    @Test
    fun manualReceiptUploadSendsMultipartReference() = kotlinx.coroutines.runBlocking {
        val (api, calls) = api { _, _, _ -> """{"id":"tx1","paymentReference":"TRF-9","amount":"100","status":"PENDING","paymentMethod":"BANK_TRANSFER"}""" }
        val tx = api.submitManual("20000000-0000-4000-8000-000000000001", "30000000-0000-4000-8000-000000000001", "100", "TRF-9", "receipt.pdf", "%PDF-1.4 test".encodeToByteArray())
        val call = calls.single()
        assertEquals("POST", call.first)
        assertTrue(call.second.endsWith("/finance/manual-payments"))
        assertEquals("TRF-9", tx.reference)
    }
}
