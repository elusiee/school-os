package com.empuci.schoolmgt.feature.timetables.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import io.ktor.client.call.body
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class TimetableApi(private val client: AuthenticatedSchoolApiClient) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val scope = SchoolRequestScope.ACTIVE_BRANCH

    suspend fun venues(): List<VenueDto> = json.decodeFromString(client.get("/venues", scope).bodyAsText())
    suspend fun createVenue(req: VenueRequest): VenueDto = json.decodeFromString(client.request("/venues", HttpMethod.Post, scope) { contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText())
    suspend fun updateVenue(id: String, req: VenueRequest): VenueDto = json.decodeFromString(client.request("/venues/$id", HttpMethod.Put, scope) { contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText())
    suspend fun deactivateVenue(id: String): VenueDto = json.decodeFromString(client.request("/venues/$id/deactivate", HttpMethod.Post, scope).bodyAsText())
    suspend fun reactivateVenue(id: String): VenueDto = json.decodeFromString(client.request("/venues/$id/reactivate", HttpMethod.Post, scope).bodyAsText())

    suspend fun periods(): List<PeriodDto> = json.decodeFromString(client.get("/timetable-periods", scope).bodyAsText())
    suspend fun createPeriod(req: PeriodRequest): PeriodDto = json.decodeFromString(client.request("/timetable-periods", HttpMethod.Post, scope) { contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText())
    suspend fun updatePeriod(id: String, req: PeriodRequest): PeriodDto = json.decodeFromString(client.request("/timetable-periods/$id", HttpMethod.Put, scope) { contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText())
    suspend fun deactivatePeriod(id: String): PeriodDto = json.decodeFromString(client.request("/timetable-periods/$id/deactivate", HttpMethod.Post, scope).bodyAsText())
    suspend fun reactivatePeriod(id: String): PeriodDto = json.decodeFromString(client.request("/timetable-periods/$id/reactivate", HttpMethod.Post, scope).bodyAsText())

    suspend fun timetables(termId: String? = null): List<TimetableSummaryDto> = json.decodeFromString(client.request("/timetables", HttpMethod.Get, scope) { termId?.let { url.parameters.append("termId", it) } }.bodyAsText())
    suspend fun createTimetable(req: CreateTimetableRequest): TimetableSummaryDto = json.decodeFromString(client.request("/timetables", HttpMethod.Post, scope) { contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText())
    suspend fun timetableDetail(id: String): TimetableDetailDto = json.decodeFromString(client.get("/timetables/$id", scope).bodyAsText())
    suspend fun updateTimetable(id: String, req: UpdateTimetableRequest): TimetableSummaryDto = json.decodeFromString(client.request("/timetables/$id", HttpMethod.Patch, scope) { contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText())
    suspend fun versions(timetableId: String): List<TimetableVersionDto> = json.decodeFromString(client.get("/timetables/$timetableId/versions", scope).bodyAsText())
    suspend fun createVersion(timetableId: String): TimetableVersionDto = json.decodeFromString(client.request("/timetables/$timetableId/versions", HttpMethod.Post, scope).bodyAsText())
    suspend fun versionDetail(timetableId: String, versionId: String): VersionDetailDto = json.decodeFromString(client.get("/timetables/$timetableId/versions/$versionId", scope).bodyAsText())
    suspend fun validateVersion(timetableId: String, versionId: String): TimetableVersionDto = json.decodeFromString(client.request("/timetables/$timetableId/versions/$versionId/validate", HttpMethod.Post, scope).bodyAsText())
    suspend fun publishVersion(timetableId: String, versionId: String): TimetableVersionDto = json.decodeFromString(client.request("/timetables/$timetableId/versions/$versionId/publish", HttpMethod.Post, scope).bodyAsText())
    suspend fun entries(timetableId: String, versionId: String): List<TimetableEntryDto> = json.decodeFromString(client.request("/timetables/$timetableId/entries", HttpMethod.Get, scope) { url.parameters.append("versionId", versionId) }.bodyAsText())
    suspend fun createEntry(timetableId: String, versionId: String, req: TimetableEntryRequest): TimetableEntryDto = json.decodeFromString(client.request("/timetables/$timetableId/entries", HttpMethod.Post, scope) { url.parameters.append("versionId", versionId); contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText())
    suspend fun createEntriesBulk(timetableId: String, versionId: String, reqs: List<TimetableEntryRequest>): List<TimetableEntryDto> = json.decodeFromString(client.request("/timetables/$timetableId/entries/bulk", HttpMethod.Post, scope) { url.parameters.append("versionId", versionId); contentType(ContentType.Application.Json); setBody(json.encodeToString(reqs)) }.bodyAsText())
    suspend fun updateEntry(timetableId: String, versionId: String, entryId: String, req: TimetableEntryRequest): TimetableEntryDto = json.decodeFromString(client.request("/timetables/$timetableId/entries/$entryId", HttpMethod.Put, scope) { url.parameters.append("versionId", versionId); contentType(ContentType.Application.Json); setBody(json.encodeToString(req)) }.bodyAsText())
    suspend fun deleteEntry(timetableId: String, versionId: String, entryId: String) { client.request("/timetables/$timetableId/entries/$entryId", HttpMethod.Delete, scope) { url.parameters.append("versionId", versionId) } }
    suspend fun deleteTimetable(id: String) { client.request("/timetables/$id", HttpMethod.Delete, scope) }
}
