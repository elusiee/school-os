package com.empuci.schoolmgt.core.network

import io.ktor.client.HttpClient
import io.ktor.client.plugins.DefaultRequest
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

actual fun createHttpClient(): HttpClient {

    return HttpClient(Darwin) {

        install(DefaultRequest) { header(HttpHeaders.Origin, SchoolApiConfig.MOBILE_ORIGIN) }

        installSchoolResponseCompression()

        install(ContentNegotiation) {

            json(
                Json {
                    ignoreUnknownKeys = true
                    prettyPrint = false
                }
            )
        }
    }
}