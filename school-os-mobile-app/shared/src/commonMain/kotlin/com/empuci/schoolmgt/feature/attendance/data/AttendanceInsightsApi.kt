package com.empuci.schoolmgt.feature.attendance.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Read-only history/report APIs and the school-assigned subjects catalog.
 * Subject WRITES use AttendanceSyncCoordinator, not the non-idempotent /attendance/subject endpoint.
 */
class AttendanceInsightsApi(private val client: AuthenticatedSchoolApiClient) {
    private val json = Json { ignoreUnknownKeys = true }
    private val uuid = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
    private fun id(value: String): String = value.also { require(uuid.matches(value)) { "Invalid record identifier" } }
    private fun date(value: String?): String? = value?.also {
        require(Regex("\\d{4}-\\d{2}-\\d{2}").matches(it)) { "Invalid date" }
    }

    /** GET /attendance/subject-allocations: V98-V99 teacher/subject attendance allocations. */
    suspend fun subjectAllocations(): List<AttendanceAssignedSubject> {
        val raw = client.get("/attendance/subject-allocations", SchoolRequestScope.ACTIVE_BRANCH).bodyAsText()
        val arr = json.parseToJsonElement(raw) as? JsonArray ?: return emptyList()
        fun JsonObject.value(key: String): String? =
            (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        return arr.mapNotNull { el ->
            val node = el as? JsonObject ?: return@mapNotNull null
            val sid = node.value("subjectId") ?: (node["subject"] as? JsonObject)?.value("id") ?: return@mapNotNull null
            val name = node.value("subjectName") ?: (node["subject"] as? JsonObject)?.value("name") ?: "Unnamed subject"
            AttendanceAssignedSubject(
                id = sid,
                name = name,
                teacher = node.value("teacherName"),
                teacherId = node.value("teacherId")
            )
        }.distinctBy { it.id }.sortedBy { it.name }
    }

    /** GET section subjects returns flat ClassSectionSubjectResponse in the live backend. */
    suspend fun assignedSubjects(sectionId: String): List<AttendanceAssignedSubject> {
        val raw = client.get(
            "/academics/class-sections/${id(sectionId)}/subjects", SchoolRequestScope.ACTIVE_BRANCH
        ).bodyAsText()
        val source = json.parseToJsonElement(raw) as? JsonArray
            ?: error("Unexpected section subjects response; expected an array")
        fun JsonObject.value(key: String): String? =
            (this[key] as? kotlinx.serialization.json.JsonPrimitive)
                ?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        val parsed = source.map { element ->
            val node = element as? JsonObject ?: error("Unexpected item in section subjects response")
            val nested = node["subject"] as? JsonObject
            val sid = node.value("subjectId") ?: nested?.value("id")
            if (sid == null || !uuid.matches(sid)) {
                error("A subject assignment has no valid subjectId. Please refresh or check the API response.")
            }
            val teacherNode = node["teacher"] as? JsonObject
            val teacherId = node.value("teacherId") ?: teacherNode?.value("id")
            val nestedTeacherName = listOfNotNull(
                teacherNode?.value("firstName"), teacherNode?.value("lastName")
            ).joinToString(" ").takeIf { it.isNotBlank() }
            AttendanceAssignedSubject(
                id = sid,
                name = node.value("subjectName") ?: nested?.value("name") ?: "Unnamed subject",
                teacher = node.value("teacherName") ?: nestedTeacherName,
                teacherId = teacherId
            )
        }
        return parsed.distinctBy { it.id }.sortedBy { it.name }
    }

    suspend fun report(from: String?, to: String?): AttendanceOverview {
        val raw = client.request("/attendance/report", HttpMethod.Get, SchoolRequestScope.ACTIVE_BRANCH) {
            date(from)?.let { url.parameters.append("from", it) }
            date(to)?.let { url.parameters.append("to", it) }
        }.bodyAsText()
        return json.decodeFromString(raw)
    }

    suspend fun studentHistory(studentId: String, from: String?, to: String?): AttendanceStudentHistory {
        val raw = client.request("/attendance/student/${id(studentId)}", HttpMethod.Get, SchoolRequestScope.ACTIVE_BRANCH) {
            date(from)?.let { url.parameters.append("from", it) }
            date(to)?.let { url.parameters.append("to", it) }
        }.bodyAsText()
        // Nested AttendanceRecord JPA graphs can vary; extract only the documented fields.
        val root = json.parseToJsonElement(raw) as? JsonObject ?: error("Invalid student history response")
        val entries = (root["records"] as? JsonArray).orEmpty().mapNotNull { e ->
            val record = e as? JsonObject ?: return@mapNotNull null
            AttendanceHistoryLine(
                id = record["id"]?.jsonPrimitive?.content,
                date = record["date"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                status = record["status"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                subjectId = (record["subject"] as? JsonObject)?.get("id")?.jsonPrimitive?.content,
                subjectName = (record["subject"] as? JsonObject)?.get("name")?.jsonPrimitive?.content
            )
        }
        fun count(key: String): Long = root[key]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
        return AttendanceStudentHistory(count("presentCount"), count("absentCount"),
            count("lateCount"), count("excusedCount"), entries.sortedByDescending { it.date })
    }

    /** GET /attendance/missed: students with missed attendance, newest first (paged). */
    suspend fun missed(page: Int): MissedAttendancePage {
        require(page >= 0) { "Invalid page" }
        val raw = client.request("/attendance/missed", HttpMethod.Get, SchoolRequestScope.ACTIVE_BRANCH) {
            url.parameters.append("page", page.toString()); url.parameters.append("size", "20")
        }.bodyAsText()
        return decodeMissedAttendancePage(raw, page)
    }

    /** PATCH /attendance/{recordId}: correct the status (and optionally the date) of one record. */
    suspend fun updateRecord(recordId: String, status: String, newDate: String? = null) {
        val body = attendanceUpdateBody(status, date(newDate))
        client.request("/attendance/${id(recordId)}", HttpMethod.Patch, SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json); setBody(body.toString())
        }
    }

    /** DELETE /attendance/{recordId}. */
    suspend fun deleteRecord(recordId: String) {
        client.request("/attendance/${id(recordId)}", HttpMethod.Delete, SchoolRequestScope.ACTIVE_BRANCH)
    }

    suspend fun exportCsv(from: String?, to: String?): String =
        client.request("/attendance/report/export", HttpMethod.Get, SchoolRequestScope.ACTIVE_BRANCH) {
            date(from)?.let { url.parameters.append("from", it) }
            date(to)?.let { url.parameters.append("to", it) }
        }.bodyAsText()
}

@Serializable
data class AttendanceAssignedSubject(val id: String, val name: String, val teacher: String? = null, val teacherId: String? = null)

@Serializable
data class AttendanceHistoryLine(
    val id: String? = null,
    val date: String,
    val status: String,
    val subjectId: String? = null,
    val studentId: String? = null,
    val subjectName: String? = null
)

@Serializable
data class AttendanceOverview(
    val from: String? = null,
    val to: String? = null,
    val present: Long = 0,
    val absent: Long = 0,
    val late: Long = 0,
    val excused: Long = 0,
    val records: List<AttendanceHistoryLine> = emptyList()
)

data class AttendanceStudentHistory(
    val present: Long, val absent: Long, val late: Long, val excused: Long,
    val records: List<AttendanceHistoryLine>
)


data class MissedAttendance(
    val studentProfileId: String, val studentName: String, val admissionNumber: String? = null,
    val classSectionName: String? = null, val date: String? = null, val status: String? = null
)

data class MissedAttendancePage(val rows: List<MissedAttendance>, val page: Int, val more: Boolean)

internal val attendanceStatuses = setOf("PRESENT", "ABSENT", "LATE", "EXCUSED")

internal fun attendanceUpdateBody(status: String, date: String?): JsonObject {
    require(status in attendanceStatuses) { "Choose Present, Absent, Late or Excused" }
    return buildJsonObject {
        put("status", status)
        if (date != null) put("date", date)
    }
}

internal fun decodeMissedAttendancePage(raw: String, requested: Int): MissedAttendancePage {
    val root = Json.parseToJsonElement(raw) as? JsonObject ?: error("Unexpected missed attendance response")
    val content = root["content"] as? JsonArray ?: error("Unexpected missed attendance list")
    fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    val rows = content.map { element ->
        val o = element as? JsonObject ?: error("Unexpected missed attendance item")
        MissedAttendance(
            studentProfileId = o.text("studentProfileId") ?: error("A missed attendance row has no student"),
            studentName = o.text("studentName") ?: o.text("admissionNumber") ?: "Unnamed student",
            admissionNumber = o.text("admissionNumber"), classSectionName = o.text("classSectionName"),
            date = o.text("date"), status = o.text("status")
        )
    }
    val meta = root["page"] as? JsonObject
    val number = (meta?.get("number") as? JsonPrimitive)?.intOrNull ?: requested
    val pages = (meta?.get("totalPages") as? JsonPrimitive)?.intOrNull
    return MissedAttendancePage(rows, number, pages != null && rows.isNotEmpty() && number + 1 < pages)
}
