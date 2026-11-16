package com.empuci.schoolmgt.feature.staff.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import io.ktor.client.call.body
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Uses tenant endpoints only, never platform-admin endpoints. */
class StaffApi(private val client: AuthenticatedSchoolApiClient) {
    private val json = Json { ignoreUnknownKeys = true }

    private fun id(value: String): String {
        require(Regex("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}").matches(value)) {
            "Invalid staff or role identifier"
        }
        return value
    }

    suspend fun list(scope: SchoolRequestScope, page: Int, size: Int = 20): StaffPage {
        val raw = client.request("/staff", HttpMethod.Get, scope) {
            url.parameters.append("page", page.toString())
            url.parameters.append("size", size.toString())
        }.bodyAsText()
        val parsed = json.parseToJsonElement(raw)
        val array = when (parsed) {
            is JsonArray -> parsed
            is JsonObject -> parsed["content"] as? JsonArray
                ?: error("Unexpected /staff response. Please send the response JSON from Postman.")
            else -> error("Unexpected /staff response. Please send the response JSON from Postman.")
        }
        val people = array.map { json.decodeFromJsonElement<StaffMemberDto>(it) }
        val more = if (parsed is JsonObject) {
            val last = parsed["last"]?.jsonPrimitive?.booleanOrNull
            val totalPages = parsed["totalPages"]?.jsonPrimitive?.intOrNull
            when {
                last != null -> !last && people.isNotEmpty()
                totalPages != null -> page + 1 < totalPages
                else -> people.size == size
            }
        } else false
        return StaffPage(people, more)
    }

    /** StaffResponse.id is expected to reference the same User ID used by the /users API. */
    suspend fun userAssignments(scope: SchoolRequestScope, staffUserId: String): List<StaffUserRoleAssignmentDto> =
        json.decodeFromString(client.get("/users/${id(staffUserId)}/roles", scope).bodyAsText())

    suspend fun revokeUserRole(
        scope: SchoolRequestScope,
        staffUserId: String,
        assignmentId: String
    ) {
        client.request(
            "/users/${id(staffUserId)}/roles/${id(assignmentId)}",
            HttpMethod.Delete,
            scope
        )
    }

    suspend fun roles(scope: SchoolRequestScope): List<StaffRoleChoiceDto> =
        json.decodeFromString(client.get("/roles", scope).bodyAsText())

    suspend fun create(scope: SchoolRequestScope, request: StaffCreateRequest): StaffMemberDto =
        client.request("/staff", HttpMethod.Post, scope) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    suspend fun update(scope: SchoolRequestScope, staffId: String, request: StaffUpdateRequest): StaffMemberDto =
        client.request("/staff/${id(staffId)}", HttpMethod.Put, scope) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    suspend fun deactivate(scope: SchoolRequestScope, staffId: String): StaffMemberDto =
        client.request("/staff/${id(staffId)}/deactivate", HttpMethod.Post, scope).body()

    suspend fun assignRole(
        scope: SchoolRequestScope,
        staffId: String,
        request: StaffRoleAssignmentRequest
    ): StaffRoleAssignmentResponse =
        client.request("/staff/${id(staffId)}/roles", HttpMethod.Post, scope) {
            contentType(ContentType.Application.Json)
            setBody(request.copy(roleId = id(request.roleId), branchId = request.branchId?.let(::id)))
        }.body()
}
