package com.empuci.schoolmgt.feature.auth.data

import com.empuci.schoolmgt.core.network.SchoolApiConfig
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AuthApiContractTest {

    @AfterTest
    fun reset() {
        SchoolApiConfig.configure("https://empuci.duckdns.org")
    }

    @Test
    fun loginUsesConfiguredTenantOrigin() {
        SchoolApiConfig.configure("https://api.school.test")
        var requestedUrl = ""
        val client = HttpClient(MockEngine) {
            install(ContentNegotiation) {
                json(kotlinx.serialization.json.Json { ignoreUnknownKeys = true })
            }
            engine {
                addHandler { request ->
                    requestedUrl = request.url.toString()
                    respond(
                        """
                        {"accessToken":"a","refreshToken":"r","user":{"id":"u","email":"x@y.z",
                        "firstName":"X","lastName":"Y","organizationId":"o"}}
                        """.trimIndent(),
                        HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentType, "application/json")
                    )
                }
            }
        }

        val api = AuthApi(client)
        kotlinx.coroutines.runBlocking {
            api.login("greenfield-academy", "x@y.z", "secret")
        }

        assertEquals("https://api.school.test/greenfield-academy/api/v1/auth/login", requestedUrl)
        client.close()
    }
}
