package com.empuci.schoolmgt.feature.students.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.feature.students.data.model.StudentPageDto
import com.empuci.schoolmgt.feature.students.data.model.StudentDto
import com.empuci.schoolmgt.feature.students.data.model.StudentCreateRequest
import com.empuci.schoolmgt.feature.students.data.model.StudentUpdateRequest
import com.empuci.schoolmgt.feature.students.data.model.StudentSectionChoice
import com.empuci.schoolmgt.feature.students.data.model.StudentSessionChoice
import com.empuci.schoolmgt.feature.students.data.model.StudentTermChoice
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import com.empuci.schoolmgt.feature.students.domain.StudentSearchCriteria
import io.ktor.client.call.body
import io.ktor.http.HttpMethod
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import com.empuci.schoolmgt.feature.students.data.model.StudentTransferRequest
import com.empuci.schoolmgt.feature.students.data.model.StudentEnrollmentRecord

class StudentApi(
    private val schoolApi: AuthenticatedSchoolApiClient
) {
    suspend fun getDirectory(
        criteria: StudentSearchCriteria,
        page: Int,
        size: Int,
        scope: SchoolRequestScope
    ): StudentPageDto {
        require(page >= 0) { "Page must not be negative." }
        require(size in 1..100) { "Page size must be between 1 and 100." }

        // The controller is @RequestMapping("/students").
        // The authenticated client prefixes /{schoolSlug}/api/v1; verify that
        // this matches your deployed servlet context before using in production.
        return schoolApi.request(
            endpoint = "/students",
            method = HttpMethod.Get,
            scope = scope
        ) {
            url.parameters.append("page", page.toString())
            url.parameters.append("size", size.toString())

            fun addIfPresent(key: String, value: String?) {
                value?.takeIf { it.isNotBlank() }?.let {
                    url.parameters.append(key, it)
                }
            }

            addIfPresent("nameOrId", criteria.nameOrId?.trim())
            addIfPresent("classId", criteria.classId)
            addIfPresent("classSectionId", criteria.classSectionId)
            addIfPresent("enrollmentStatus", criteria.enrollmentStatus)
            addIfPresent("admissionDateFrom", criteria.admissionDateFrom)
            addIfPresent("admissionDateTo", criteria.admissionDateTo)
            criteria.hasLinkedParent?.let { url.parameters.append("hasLinkedParent", it.toString()) }
            addIfPresent("attendanceStatus", criteria.attendanceStatus)
            addIfPresent("financialStatus", criteria.financialStatus)
        }.body()
    }

private fun validId(value: String): String {
    require(Regex("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}").matches(value)) {
        "Invalid student or academic record ID"
    }
    return value
}

/** Student enrollment is always campus-scoped. */
suspend fun enroll(request: StudentCreateRequest): StudentDto = schoolApi.request(
    endpoint = "/students", method = HttpMethod.Post, scope = SchoolRequestScope.ACTIVE_BRANCH
) {
    contentType(ContentType.Application.Json)
    setBody(request)
}.body()

suspend fun update(studentId: String, request: StudentUpdateRequest): StudentDto = schoolApi.request(
    endpoint = "/students/${validId(studentId)}", method = HttpMethod.Put,
    scope = SchoolRequestScope.ACTIVE_BRANCH
) {
    contentType(ContentType.Application.Json)
    setBody(request)
}.body()

suspend fun getStudent(studentId: String): StudentDto = schoolApi.get(
    "/students/${validId(studentId)}", SchoolRequestScope.ACTIVE_BRANCH
).body()

suspend fun sections(): List<StudentSectionChoice> = schoolApi.get(
    "/academics/class-sections", SchoolRequestScope.ACTIVE_BRANCH
).body()

suspend fun sessions(): List<StudentSessionChoice> = schoolApi.get(
    "/academic-sessions", SchoolRequestScope.ACTIVE_BRANCH
).body()

suspend fun terms(sessionId: String): List<StudentTermChoice> = schoolApi.get(
    "/academic-sessions/${validId(sessionId)}/terms", SchoolRequestScope.ACTIVE_BRANCH
).body()

/** Transfers are only submitted under an explicitly selected campus. */
suspend fun transfer(studentId: String, request: StudentTransferRequest): StudentDto = schoolApi.request(
    endpoint = "/students/${validId(studentId)}/transfer",
    method = HttpMethod.Post,
    scope = SchoolRequestScope.ACTIVE_BRANCH
) {
    contentType(ContentType.Application.Json)
    setBody(request)
}.body()

suspend fun archive(studentId: String) {
    schoolApi.request(
        endpoint = "/students/${validId(studentId)}/archive",
        method = HttpMethod.Post,
        scope = SchoolRequestScope.ACTIVE_BRANCH
    )
}

suspend fun restore(studentId: String) {
    schoolApi.request(
        endpoint = "/students/${validId(studentId)}/restore",
        method = HttpMethod.Post,
        scope = SchoolRequestScope.ACTIVE_BRANCH
    )
}

/**
 * OpenAPI describes transferredAt as Instant object, although servers normally serialize
 * an instant as a string. Decode as JSON to accept either without guessing a DTO shape.
 */
suspend fun enrollmentHistory(studentId: String): List<StudentEnrollmentRecord> {
    val response = schoolApi.get(
        "/students/${validId(studentId)}/enrollment-history",
        SchoolRequestScope.ACTIVE_BRANCH
    )
    val array = Json.parseToJsonElement(response.bodyAsText()) as? JsonArray
        ?: error("Unexpected enrollment history response. Expected an array.")
    return array.mapNotNull { element ->
        val record = element as? JsonObject ?: return@mapNotNull null
        val section = record["classSection"] as? JsonObject
        val session = record["academicSession"] as? JsonObject
        val sectionName = section?.get("name").asTextOrNull()
        val sessionName = session?.get("name").asTextOrNull()
        val recordedAt = record["transferredAt"].asTextOrNull()
        StudentEnrollmentRecord(
            sectionName = sectionName,
            sessionName = sessionName,
            transferredAt = recordedAt
        )
    }
}


/** The server generates the canonical import template; never hard-code Excel columns. */
suspend fun bulkTemplate(): com.empuci.schoolmgt.feature.students.data.model.StudentBulkTemplate {
    val response = schoolApi.get(
        "/students/templates/download", SchoolRequestScope.ACTIVE_BRANCH
    )
    val bytes = response.body<ByteArray>()
    require(bytes.isNotEmpty()) { "The server returned an empty template." }
    val cd = response.headers[io.ktor.http.HttpHeaders.ContentDisposition].orEmpty()
    val providedName = Regex("filename=\"?([^\";]+)").find(cd)?.groupValues?.getOrNull(1)
        ?.substringAfterLast('/')?.substringAfterLast('\\')
        ?.takeIf { it.matches(Regex("[A-Za-z0-9_. -]{1,100}")) }
    // The OpenAPI response doesn't promise a file extension. Preserve one supplied
    // by the server, otherwise use its content type or the conventional XLSX default.
    val ct = response.headers[io.ktor.http.HttpHeaders.ContentType].orEmpty().lowercase()
    val defaultName = if ("csv" in ct) "student_enrollment_template.csv"
        else "student_enrollment_template.xlsx"
    return com.empuci.schoolmgt.feature.students.data.model.StudentBulkTemplate(
        fileName = providedName ?: defaultName,
        bytes = bytes
    )
}

/** Upload the bytes as a real multipart file part, not a query-string file value. */
suspend fun bulkUpload(
    classSectionId: String,
    termId: String,
    fileName: String,
    bytes: ByteArray
): String {
    require(bytes.isNotEmpty() && bytes.size <= 8 * 1024 * 1024) {
        "Choose a nonempty spreadsheet smaller than 8 MB."
    }
    val safeName = fileName.substringAfterLast('/').substringAfterLast('\\')
    require(safeName.matches(Regex("[A-Za-z0-9_. -]{1,100}"))) { "Invalid file name." }
    require(listOf(".xlsx", ".xls", ".csv").any { safeName.lowercase().endsWith(it) }) {
        "Choose an Excel or CSV file."
    }
    val response = schoolApi.request(
        endpoint = "/students/upload/bulk",
        method = HttpMethod.Post,
        scope = SchoolRequestScope.ACTIVE_BRANCH
    ) {
        url.parameters.append("classSectionId", validId(classSectionId))
        url.parameters.append("termId", validId(termId))
        setBody(io.ktor.client.request.forms.MultiPartFormDataContent(
            io.ktor.client.request.forms.formData {
                append("file", bytes, io.ktor.http.Headers.build {
                    append(io.ktor.http.HttpHeaders.ContentDisposition, "filename=\"$safeName\"")
                    append(io.ktor.http.HttpHeaders.ContentType, "application/octet-stream")
                })
            }
        ))
    }
    return response.bodyAsText().trim().trim('"').ifBlank { "Upload accepted by server." }
}

/**
 * Profile photo bytes. The backend endpoint produces only image MIME types, so the request MUST
 * carry an image Accept header. Ktor's ContentNegotiation defaults to Accept: application/json,
 * which makes Spring answer 406 Not Acceptable and the photo never reaches the app.
 */
suspend fun getPhoto(studentId: String): ByteArray? {
    suspend fun fetch(scope: SchoolRequestScope): ByteArray? = try {
        schoolApi.request(
            endpoint = "/students/${studentId.trim()}/photo",
            method = HttpMethod.Get,
            scope = scope
        ) {
            headers[HttpHeaders.Accept] = "image/png, image/jpeg, image/webp, */*"
        }.bodyAsBytes().takeIf { it.isNotEmpty() }
    } catch (e: com.empuci.schoolmgt.core.network.SchoolApiHttpException) {
        if (e.statusCode == 404) null else throw e
    }
    return fetch(SchoolRequestScope.ACTIVE_BRANCH)
        ?: fetch(SchoolRequestScope.ORGANIZATION)
}

suspend fun uploadPhoto(studentId: String, fileName: String, bytes: ByteArray) {
    require(bytes.isNotEmpty() && bytes.size <= 5 * 1024 * 1024) { "Choose a nonempty image smaller than 5 MB." }
    val safeName = fileName.substringAfterLast('/').substringAfterLast('\\')
    schoolApi.request(
        endpoint = "/students/${studentId.trim()}/photo",
        method = HttpMethod.Post,
        scope = SchoolRequestScope.ACTIVE_BRANCH
    ) {
        setBody(io.ktor.client.request.forms.MultiPartFormDataContent(
            io.ktor.client.request.forms.formData {
                append("file", bytes, io.ktor.http.Headers.build {
                    append(io.ktor.http.HttpHeaders.ContentDisposition, "filename=\"$safeName\"")
                    append(io.ktor.http.HttpHeaders.ContentType, "application/octet-stream")
                })
            }
        ))
    }
}

suspend fun removePhoto(studentId: String) {
    schoolApi.request(
        endpoint = "/students/${studentId.trim()}/photo",
        method = HttpMethod.Delete,
        scope = SchoolRequestScope.ACTIVE_BRANCH
    )
}

private fun kotlinx.serialization.json.JsonElement?.asTextOrNull(): String? =
    (this as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
}
