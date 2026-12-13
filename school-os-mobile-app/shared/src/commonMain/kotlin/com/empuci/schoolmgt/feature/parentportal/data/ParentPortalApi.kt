package com.empuci.schoolmgt.feature.parentportal.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import io.ktor.client.call.body
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Parent and staff personal schedules. Personal schedule routes are campus-scoped and require
 * X-Active-Branch even for organization users; child and assignment routes are relationship-scoped
 * and must be sent without a branch header.
 */
class ParentPortalApi(private val client: AuthenticatedSchoolApiClient) {
    private val json = Json { ignoreUnknownKeys = true }
    private val uuid = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
    private val branch = SchoolRequestScope.ACTIVE_BRANCH
    private val relationship = SchoolRequestScope.ORGANIZATION

    private fun id(value: String): String {
        require(uuid.matches(value)) { "Invalid identifier" }
        return value
    }

    private inline fun <reified T> decode(raw: String): T = json.decodeFromString<T>(raw)

    private fun date(value: String): String {
        require(Regex("\\d{4}-\\d{2}-\\d{2}").matches(value)) { "Use an ISO date (yyyy-MM-dd)" }
        return value
    }

    suspend fun myTimetable(termId: String? = null): List<PersonalTimetableDto> = decode(
        client.request("/me/timetable", HttpMethod.Get, branch) {
            termId?.let { url.parameters.append("termId", id(it)) }
        }.bodyAsText()
    )

    suspend fun myAssessments(termId: String?, from: String?, to: String?): List<AssessmentSessionDto> = decode(
        client.request("/me/assessments", HttpMethod.Get, branch) {
            termId?.let { url.parameters.append("termId", id(it)) }
            from?.let { url.parameters.append("from", date(it)) }
            to?.let { url.parameters.append("to", date(it)) }
        }.bodyAsText()
    )

    suspend fun myInvigilation(from: String?, to: String?): List<AssessmentSessionDto> = decode(
        client.request("/me/invigilation", HttpMethod.Get, branch) {
            from?.let { url.parameters.append("from", date(it)) }
            to?.let { url.parameters.append("to", date(it)) }
        }.bodyAsText()
    )

    suspend fun childTimetable(childId: String, termId: String? = null): List<PersonalTimetableDto> = decode(
        client.request("/children/${id(childId)}/timetable", HttpMethod.Get, relationship) {
            termId?.let { url.parameters.append("termId", id(it)) }
        }.bodyAsText()
    )

    suspend fun childAssessments(childId: String, from: String?, to: String?): StudentAssessmentScheduleDto = decode(
        client.request("/children/${id(childId)}/assessments", HttpMethod.Get, relationship) {
            from?.let { url.parameters.append("from", date(it)) }
            to?.let { url.parameters.append("to", date(it)) }
        }.bodyAsText()
    )

    suspend fun assignments(childId: String): List<ParentAssignmentDto> = decode(
        client.request("/parents/me/assignments", HttpMethod.Get, relationship) {
            url.parameters.append("childStudentProfileId", id(childId))
        }.bodyAsText()
    )

    suspend fun assignmentDetail(childId: String, assignmentId: String): ParentAssignmentDto = decode(
        client.request("/parents/me/assignments/${id(assignmentId)}", HttpMethod.Get, relationship) {
            url.parameters.append("childStudentProfileId", id(childId))
        }.bodyAsText()
    )

    suspend fun attachment(childId: String, assignmentId: String, assetId: String): ByteArray =
        client.request("/parents/me/assignments/${id(assignmentId)}/attachments/${id(assetId)}/content", HttpMethod.Get, relationship) {
            url.parameters.append("childStudentProfileId", id(childId))
        }.body()

    suspend fun publicSettings(): PublicScheduleSettingsDto = decode(
        client.get("/schedule-public-settings", branch).bodyAsText()
    )

    suspend fun updateTimetableSettings(
        enabled: Boolean, showTeachers: Boolean, showRooms: Boolean, indexing: Boolean
    ): PublicScheduleSettingsDto = updateSettings("/schedule-public-settings/timetable", buildJsonObject {
        put("publicTimetableEnabled", enabled)
        put("publicShowTeacherNames", showTeachers)
        put("publicShowRoomNames", showRooms)
        put("publicTimetableSearchEngineIndexing", indexing)
    })

    suspend fun updateAssessmentSettings(
        enabled: Boolean, showInvigilators: Boolean, showVenues: Boolean, indexing: Boolean
    ): PublicScheduleSettingsDto = updateSettings("/schedule-public-settings/assessments", buildJsonObject {
        put("publicAssessmentsEnabled", enabled)
        put("publicAssessmentsShowInvigilatorNames", showInvigilators)
        put("publicAssessmentsShowVenues", showVenues)
        put("publicAssessmentsSearchEngineIndexing", indexing)
    })

    suspend fun updateFormSettings(enabled: Boolean): PublicScheduleSettingsDto = updateSettings("/schedule-public-settings/forms", buildJsonObject {
        put("publicFormsEnabled", enabled)
    })

    private suspend fun updateSettings(path: String, body: JsonObject): PublicScheduleSettingsDto = decode(
        client.request(path, HttpMethod.Put, branch) {
            contentType(ContentType.Application.Json)
            setBody(body.toString())
        }.bodyAsText()
    )
}
