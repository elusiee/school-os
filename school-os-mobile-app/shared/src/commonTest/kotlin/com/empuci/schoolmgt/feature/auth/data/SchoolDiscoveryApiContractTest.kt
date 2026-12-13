package com.empuci.schoolmgt.feature.auth.data

import com.empuci.schoolmgt.core.network.SchoolApiConfig
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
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
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class SchoolDiscoveryApiContractTest {

    @AfterTest
    fun reset() {
        SchoolApiConfig.configure("https://empuci.duckdns.org")
    }

    @Test
    fun startIsTenantlessAndSendsEmailAndCaptcha() = runBlocking {
        SchoolApiConfig.configure("https://api.school.test")
        var url = ""; var body = ""; var auth: String? = "present"
        val client = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            engine {
                addHandler { request ->
                    url = request.url.toString(); body = (request.body as? io.ktor.http.content.TextContent)?.text ?: ""; auth = request.headers[HttpHeaders.Authorization]
                    respond("""{"message":"ok","expiresIn":600}""", HttpStatusCode.Accepted, headersOf(HttpHeaders.ContentType, "application/json"))
                }
            }
        }
        SchoolDiscoveryApi(client).start("person@example.com", "captcha-token")
        assertEquals("https://api.school.test/api/v1/auth/school-discovery/start", url)
        assertEquals(true, body.contains("\"email\":\"person@example.com\""))
        assertEquals(true, body.contains("\"recaptchaToken\":\"captcha-token\""))
        assertNull(auth)
        client.close()
    }

    @Test
    fun verifyIsTenantless() = runBlocking {
        SchoolApiConfig.configure("https://api.school.test")
        var url = ""; var body = ""
        val client = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            engine {
                addHandler { request ->
                    url = request.url.toString(); body = (request.body as? io.ktor.http.content.TextContent)?.text ?: ""
                    respond("""{"discoveryToken":"disc-1","expiresIn":600}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }
            }
        }
        val res = SchoolDiscoveryApi(client).verify("person@example.com", "123456")
        assertEquals("https://api.school.test/api/v1/auth/school-discovery/verify", url)
        assertEquals(true, body.contains("\"code\":\"123456\""))
        assertEquals("disc-1", res.discoveryToken)
        client.close()
    }

    @Test
    fun schoolsSendsDiscoveryTokenHeaderAndNeverAuthorization() = runBlocking {
        SchoolApiConfig.configure("https://api.school.test")
        var url = ""; var token: String? = null; var auth: String? = "present"; var body = ""
        val client = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            engine {
                addHandler { request ->
                    url = request.url.toString(); token = request.headers["X-Discovery-Token"]; auth = request.headers[HttpHeaders.Authorization]; body = (request.body as? io.ktor.http.content.TextContent)?.text ?: ""
                    respond("""{"schools":[{"schoolId":"s1","schoolName":"Greenfield","schoolSlug":"greenfield","logoUrl":"/logo","selectionToken":"sel-1"}]}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }
            }
        }
        val res = SchoolDiscoveryApi(client).schools("person@example.com", "disc-secret")
        assertEquals("https://api.school.test/api/v1/auth/school-discovery/schools", url)
        assertEquals("disc-secret", token)
        assertNull(auth)
        assertEquals(true, body.contains("\"email\":\"person@example.com\""))
        assertEquals("greenfield", res.schools.first().schoolSlug)
        assertEquals("sel-1", res.schools.first().selectionToken)
        client.close()
    }

    @Test
    fun selectIsTenantlessAndUsesBodySelectionToken() = runBlocking {
        SchoolApiConfig.configure("https://api.school.test")
        var url = ""; var body = ""; var auth: String? = "present"
        val client = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            engine {
                addHandler { request ->
                    url = request.url.toString(); body = (request.body as? io.ktor.http.content.TextContent)?.text ?: ""; auth = request.headers[HttpHeaders.Authorization]
                    respond("""{"schoolSlug":"greenfield","schoolName":"Greenfield"}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }
            }
        }
        val res = SchoolDiscoveryApi(client).select("person@example.com", "s1", "sel-1")
        assertEquals("https://api.school.test/api/v1/auth/school-discovery/select", url)
        assertEquals(true, body.contains("\"schoolId\":\"s1\""))
        assertEquals(true, body.contains("\"selectionToken\":\"sel-1\""))
        assertNull(auth)
        assertEquals("greenfield", res.schoolSlug)
        client.close()
    }

    @Test
    fun expiredOrConsumedTokenSurfacesAsHttp401() = runBlocking {
        SchoolApiConfig.configure("https://api.school.test")
        val client = HttpClient(MockEngine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            engine {
                addHandler {
                    respond("""{"message":"Invalid or expired verification details.","code":"UNAUTHORIZED"}""", HttpStatusCode.Unauthorized, headersOf(HttpHeaders.ContentType, "application/json"))
                }
            }
        }
        val err = assertFailsWith<SchoolApiHttpException> { SchoolDiscoveryApi(client).schools("person@example.com", "bad") }
        assertEquals(401, err.statusCode)
        client.close()
    }
}
