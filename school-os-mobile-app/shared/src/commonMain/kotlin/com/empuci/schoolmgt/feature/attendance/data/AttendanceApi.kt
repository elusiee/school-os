package com.empuci.schoolmgt.feature.attendance.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.decodeFromString

/** Keeps all existing class roster endpoints; sync uses the new idempotent API. */
class AttendanceApi(private val client: AuthenticatedSchoolApiClient) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun sections(): List<AttendanceSectionDto> = json.decodeFromString(
        client.get("/academics/class-sections", SchoolRequestScope.ACTIVE_BRANCH).bodyAsText()
    )

    suspend fun students(sectionId: String): List<AttendanceStudentDto> {
        require(Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}").matches(sectionId)) {
            "Invalid class section ID"
        }
        val result = mutableListOf<AttendanceStudentDto>()
        val size = 100
        for (page in 0 until 50) {
            val raw = client.request("/students", HttpMethod.Get, SchoolRequestScope.ACTIVE_BRANCH) {
                url.parameters.append("classSectionId", sectionId)
                url.parameters.append("page", page.toString())
                url.parameters.append("size", size.toString())
            }.bodyAsText()
            val parsed = json.parseToJsonElement(raw)
            val entries = when (parsed) {
                is JsonArray -> parsed
                is JsonObject -> parsed["content"] as? JsonArray
                    ?: error("Student list response has an unexpected format.")
                else -> error("Student list response has an unexpected format.")
            }
            result.addAll(entries.map { json.decodeFromString<AttendanceStudentDto>(it.toString()) })
            val more = if (parsed is JsonObject) {
                val last = parsed["last"]?.jsonPrimitive?.booleanOrNull
                val total = parsed["totalPages"]?.jsonPrimitive?.intOrNull
                when {
                    last != null -> !last
                    total != null -> page + 1 < total
                    else -> entries.size == size
                }
            } else false
            if (!more) return result.filter { it.id != null && it.enrollmentStatus != "WITHDRAWN" &&
                it.enrollmentStatus != "GRADUATED" && it.enrollmentStatus != "EXPELLED" }
                .distinctBy { it.id }.sortedWith(compareBy({ it.lastName ?: "" }, { it.firstName ?: "" }))
        }
        error("This class roster is too large to load safely. No attendance has been submitted.")
    }

    suspend fun submitSync(request: AttendanceSyncRequest): AttendanceSyncReceipt {
        val raw = client.request("/attendance/sync", HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.bodyAsText()
        return json.decodeFromString(raw)
    }

    /**
     * Online-only subject register endpoint (POST /attendance/subject). It is NOT idempotent, so the offline UI keeps
     * using submitSync with a subjectId; use this only for a single deliberate online submission.
     */
    suspend fun submitSubject(request: AttendanceSubjectBatchRequest) {
        require(request.records.isNotEmpty()) { "Choose at least one student" }
        client.request("/attendance/subject", HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    /** Legacy online endpoint retained for any older caller. Offline UI does not use this. */
    suspend fun submitDaily(request: AttendanceDailyBatchRequest) {
        client.request("/attendance/daily", HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    suspend fun resolveStudentCard(request: AttendanceStudentCardScanRequest): AttendanceStudentCardScanResponse {
        val raw = client.request("/attendance/student-card/scan", HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.bodyAsText()
        return json.decodeFromString(raw)
    }
}
