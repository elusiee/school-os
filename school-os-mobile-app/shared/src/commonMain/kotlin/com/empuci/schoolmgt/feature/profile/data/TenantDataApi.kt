package com.empuci.schoolmgt.feature.profile.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString

class TenantDataApi(private val client: AuthenticatedSchoolApiClient) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    suspend fun listExports(): List<TenantExportDto> = json.decodeFromString(client.get("/organizations/me/exports", SchoolRequestScope.ORGANIZATION).bodyAsText())
    suspend fun requestExport(): TenantExportDto = json.decodeFromString(client.request("/organizations/me/exports", HttpMethod.Post, SchoolRequestScope.ORGANIZATION).bodyAsText())
    suspend fun downloadExport(exportId: String): ByteArray = client.get("/organizations/me/exports/${exportId.trim()}/download", SchoolRequestScope.ORGANIZATION).readRawBytes()
    suspend fun requestDeletion(req: TenantDeletionRequest): String = client.request("/organizations/me/deletion-request", HttpMethod.Post, SchoolRequestScope.ORGANIZATION) { contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText()
    suspend fun cancelDeletion(): String = client.request("/organizations/me/deletion-cancel", HttpMethod.Post, SchoolRequestScope.ORGANIZATION).bodyAsText()
    suspend fun getRecaptcha(): RecaptchaSettingsDto = json.decodeFromString(client.get("/organizations/recaptcha", SchoolRequestScope.ORGANIZATION).bodyAsText())
    suspend fun updateRecaptcha(enabled:Boolean): RecaptchaSettingsDto = json.decodeFromString(client.request("/organizations/recaptcha", HttpMethod.Put, SchoolRequestScope.ORGANIZATION) { contentType(ContentType.Application.Json); setBody(json.encodeToString(RecaptchaUpdateRequest(enabled))) }.bodyAsText())
}
