package com.empuci.schoolmgt.feature.academicsetup.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.feature.academics.data.AcademicSessionDto
import io.ktor.client.call.body
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType

/** All paths are in the supplied school OpenAPI. No platform-admin routes. */
class AcademicSetupApi(private val client: AuthenticatedSchoolApiClient) {
    private val responseJson = Json { ignoreUnknownKeys = true }

    private fun uuid(value: String): String {
        require(Regex("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}").matches(value)) {
            "Invalid academic record identifier"
        }
        return value
    }

    suspend fun classes(scope: SchoolRequestScope): List<SchoolClassDto> =
        client.get("/academics/classes", scope).body()

    suspend fun subjects(scope: SchoolRequestScope): List<SchoolSubjectDto> =
        client.get("/academics/subjects", scope).body()

    suspend fun classSections(): List<SchoolClassSectionDto> =
        client.get("/academics/class-sections", SchoolRequestScope.ACTIVE_BRANCH).body()

    suspend fun sessions(scope: SchoolRequestScope): List<AcademicSessionDto> =
        client.get("/academic-sessions", scope).body()

    suspend fun createClass(body: CreateClassRequest): SchoolClassDto =
        client.request("/academics/classes", HttpMethod.Post, SchoolRequestScope.ORGANIZATION) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun updateClass(id: String, body: UpdateClassRequest): SchoolClassDto =
        client.request("/academics/classes/${uuid(id)}", HttpMethod.Patch, SchoolRequestScope.ORGANIZATION) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun reactivateClass(id: String): SchoolClassDto =
        client.request("/academics/classes/${uuid(id)}/reactivate", HttpMethod.Post, SchoolRequestScope.ORGANIZATION).body()

    suspend fun reactivateSubject(id: String): SchoolSubjectDto =
        client.request("/academics/subjects/${uuid(id)}/reactivate", HttpMethod.Post, SchoolRequestScope.ORGANIZATION).body()

    suspend fun reactivateClassSection(id: String): SchoolClassSectionDto =
        client.request("/academics/class-sections/${uuid(id)}/reactivate", HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH).body()

    suspend fun deleteClass(id: String) {
        client.request("/academics/classes/${uuid(id)}", HttpMethod.Delete, SchoolRequestScope.ORGANIZATION)
    }

    suspend fun createSubject(body: CreateSubjectRequest): SchoolSubjectDto =
        client.request("/academics/subjects", HttpMethod.Post, SchoolRequestScope.ORGANIZATION) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun updateSubject(id: String, body: UpdateSubjectRequest): SchoolSubjectDto =
        client.request("/academics/subjects/${uuid(id)}", HttpMethod.Patch, SchoolRequestScope.ORGANIZATION) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun deleteSubject(id: String) {
        client.request("/academics/subjects/${uuid(id)}", HttpMethod.Delete, SchoolRequestScope.ORGANIZATION)
    }

    suspend fun createClassSection(body: CreateClassSectionRequest): SchoolClassSectionDto =
        client.request("/academics/class-sections", HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun updateClassSection(id: String, body: UpdateClassSectionRequest): SchoolClassSectionDto =
        client.request("/academics/class-sections/${uuid(id)}", HttpMethod.Patch, SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun deleteClassSection(id: String) {
        client.request("/academics/class-sections/${uuid(id)}", HttpMethod.Delete, SchoolRequestScope.ACTIVE_BRANCH)
    }


/** Server response may be Page<StaffResponse> or an array (the OpenAPI is imprecise here). */
suspend fun staffInCampus(): List<SchoolStaffDto> {
    val result = mutableListOf<SchoolStaffDto>()
    val pageSize = 100
    for (page in 0 until 10) {
        val text = client.request("/staff", HttpMethod.Get, SchoolRequestScope.ACTIVE_BRANCH) {
            url.parameters.append("page", page.toString())
            url.parameters.append("size", pageSize.toString())
        }.bodyAsText()
        val response = responseJson.parseToJsonElement(text)
        val entries = when (response) {
            is JsonArray -> response
            is JsonObject -> response["content"] as? JsonArray
                ?: error("Unexpected /staff response; send the JSON structure.")
            else -> error("Unexpected /staff response; send the JSON structure.")
        }
        result += entries.map { responseJson.decodeFromJsonElement<SchoolStaffDto>(it) }
        if (response is JsonArray || entries.isEmpty()) break
        val obj = response as JsonObject
        val last = obj["last"]?.jsonPrimitive?.booleanOrNull
        val totalPages = obj["totalPages"]?.jsonPrimitive?.intOrNull
        if (last == true || (totalPages != null && page + 1 >= totalPages) ||
            (last == null && totalPages == null && entries.size < pageSize)) break
    }
    return result.filter { it.id != null && it.active != false }
        .distinctBy { it.id }.sortedBy { it.displayName }
}

suspend fun sectionSubjectAssignments(sectionId: String): List<SectionSubjectMappingDto> =
    responseJson.decodeFromString(
        client.get("/academics/class-sections/${uuid(sectionId)}/subjects", SchoolRequestScope.ACTIVE_BRANCH)
            .bodyAsText()
    )

/** Adds a subject-teacher mapping on a class section (DELETE mapping route is also available on the backend). */
suspend fun addSectionSubject(sectionId: String, subjectId: String, teacherId: String?) {
    client.request(
        "/academics/class-sections/${uuid(sectionId)}/subjects",
        HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH
    ) {
        contentType(ContentType.Application.Json)
        setBody(AssignSectionSubjectRequest(uuid(subjectId), teacherId?.let(::uuid)))
    }
}

suspend fun removeSectionSubject(sectionId: String, subjectId: String) {
    client.request(
        "/academics/class-sections/${uuid(sectionId)}/subjects/${uuid(subjectId)}",
        HttpMethod.Delete, SchoolRequestScope.ACTIVE_BRANCH
    )
}

/** PATCH class section contains classTeacherId in the documented request schema. */
suspend fun assignClassTeacher(sectionId: String, body: AssignClassTeacherRequest): SchoolClassSectionDto =
    client.request(
        "/academics/class-sections/${uuid(sectionId)}", HttpMethod.Patch,
        SchoolRequestScope.ACTIVE_BRANCH
    ) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()

}
