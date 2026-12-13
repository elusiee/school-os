package com.empuci.schoolmgt.feature.parents.data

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

class ParentApi(private val client: AuthenticatedSchoolApiClient) {
    private val json = Json { ignoreUnknownKeys = true }
    private val uuid = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")

    private fun id(value: String): String {
        require(uuid.matches(value)) { "Invalid identifier" }
        return value
    }

    // The contract types some pageable endpoints as a single object, but the live
    // Spring endpoint may return a Page wrapper. Accept both shapes explicitly.
    private fun extractPage(raw: String, page: Int, size: Int): ChoicePage<kotlinx.serialization.json.JsonElement> {
        val parsed = json.parseToJsonElement(raw)
        val list = when (parsed) {
            is JsonArray -> parsed
            is JsonObject -> parsed["content"] as? JsonArray
                ?: error("Unexpected list response; please send the redacted Postman JSON.")
            else -> error("Unexpected list response; please send the redacted Postman JSON.")
        }
        val hasMore = if (parsed is JsonObject) {
            val last = parsed["last"]?.jsonPrimitive?.booleanOrNull
            val total = parsed["totalPages"]?.jsonPrimitive?.intOrNull
            when {
                last != null -> !last && list.isNotEmpty()
                total != null -> page + 1 < total
                else -> list.size == size
            }
        } else false
        return ChoicePage(list.toList(), hasMore)
    }

    suspend fun parents(page: Int, size: Int = 20): ChoicePage<ParentChoiceDto> {
        val raw = client.request("/users/branch/parents", HttpMethod.Get, SchoolRequestScope.ACTIVE_BRANCH) {
            url.parameters.append("page", page.toString())
            url.parameters.append("size", size.toString())
        }.bodyAsText()
        val result = extractPage(raw, page, size)
        return ChoicePage(result.records.map { json.decodeFromString<ParentChoiceDto>(it.toString()) }, result.hasMore)
    }

    suspend fun students(search: String, page: Int, size: Int = 20): ChoicePage<ParentStudentChoiceDto> {
        val raw = client.request("/students", HttpMethod.Get, SchoolRequestScope.ACTIVE_BRANCH) {
            url.parameters.append("page", page.toString())
            url.parameters.append("size", size.toString())
            if (search.isNotBlank()) url.parameters.append("nameOrId", search.trim())
        }.bodyAsText()
        val result = extractPage(raw, page, size)
        return ChoicePage(result.records.map { json.decodeFromString<ParentStudentChoiceDto>(it.toString()) }, result.hasMore)
    }

    suspend fun linkedChildren(parentId: String): List<LinkedChildDto> = json.decodeFromString(
        client.get("/parents/${id(parentId)}/students", SchoolRequestScope.ACTIVE_BRANCH).bodyAsText()
    )

    /** GET /parents/{id}/has-children returns a bare JSON boolean. */
    suspend fun hasChildren(parentId: String): Boolean =
        client.get("/parents/${id(parentId)}/has-children", SchoolRequestScope.ACTIVE_BRANCH).bodyAsText().trim()
            .toBooleanStrictOrNull() ?: error("Unexpected has-children response")

    suspend fun myChildren(scope: SchoolRequestScope): List<LinkedChildDto> = json.decodeFromString(
        client.get("/parents/me/children", scope).bodyAsText()
    )

    suspend fun myChildrenSummary(scope: SchoolRequestScope): List<ParentChildSummaryDto> = json.decodeFromString(
        client.get("/parents/me/children/summary", scope).bodyAsText()
    )

    suspend fun link(request: ParentStudentMapRequest) {
        require(request.relationship in listOf("FATHER", "MOTHER", "GUARDIAN"))
        client.request("/parents/map-student", HttpMethod.Post, SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json)
            setBody(request.copy(parentUserId = id(request.parentUserId), studentProfileId = id(request.studentProfileId)))
        }
    }

    suspend fun unlink(parentId: String, studentId: String) {
        client.request(
            "/parents/${id(parentId)}/students/${id(studentId)}",
            HttpMethod.Delete,
            SchoolRequestScope.ACTIVE_BRANCH
        )
    }
}
