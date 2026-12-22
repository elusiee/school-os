package com.empuci.schoolmgt.feature.access.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.feature.access.data.model.*
import com.empuci.schoolmgt.feature.forms.data.FormDetailDto
import io.ktor.client.call.body
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.Json
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType

/** Uses the existing authenticated school client; never calls platform-admin APIs. */
class AccessApi(private val client: AuthenticatedSchoolApiClient) {
    private val catalogJson = Json { ignoreUnknownKeys = true }

    private fun uuid(id: String): String {
        // These IDs are used as path segments, so do not accept path/URL syntax.
        require(Regex("[0-9a-fA-F-]{36}").matches(id)) { "A valid UUID is required." }
        return id
    }

    /** Built-in user-registration form used by the web "Additional information" section. */
    suspend fun userRegistrationForm(): FormDetailDto =
        catalogJson.decodeFromString(client.get("/custom-fields/user-registration", SchoolRequestScope.ACTIVE_BRANCH).bodyAsText())

    /** Organization directory without branch header, or active-branch-only directory. */
    suspend fun users(page: Int, search: String, scope: SchoolRequestScope): UsersPageDto {
        require(page >= 0) { "Page cannot be negative." }
        val endpoint = when (scope) {
            SchoolRequestScope.ORGANIZATION -> "/users"
            SchoolRequestScope.ACTIVE_BRANCH -> "/users/branch"
        }
        // SchoolApiConfig intentionally rejects query strings in endpoint paths.
        // Supply query parameters through Ktor's request builder instead.
        return client.request(endpoint, HttpMethod.Get, scope) {
            url.parameters.append("page", page.toString())
            url.parameters.append("size", "20")
            if (scope == SchoolRequestScope.ORGANIZATION && search.isNotBlank()) {
                url.parameters.append("search", search.trim())
            }
        }.body()
    }

    suspend fun user(userId: String, scope: SchoolRequestScope): UserResponseDto =
        client.get(if (scope == SchoolRequestScope.ACTIVE_BRANCH) "/users/${uuid(userId)}/branch" else "/users/${uuid(userId)}", scope).body()

    suspend fun effectiveAssignments(userId: String, scope: SchoolRequestScope): List<UserRoleAssignmentDto> =
        client.get("/users/${uuid(userId)}/roles/effective", scope).body()

    suspend fun createUser(body: UserCreateRequest, scope: SchoolRequestScope): UserResponseDto =
        client.request("/users", HttpMethod.Post, scope) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    /** Existing branch-scoped profile update. Never remove the active branch constraint. */
    suspend fun updateUserInCurrentBranch(userId: String, body: UserUpdateRequest): UserResponseDto =
        client.request("/users/${uuid(userId)}/branch", HttpMethod.Put, SchoolRequestScope.ACTIVE_BRANCH) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    /** Phase 3.5C: separate organization-wide endpoint, guarded by server-side ORGANIZATION USER_UPDATE. */
    suspend fun updateUserInOrganization(userId: String, body: UserUpdateRequest): UserResponseDto = try {
        client.request("/users/${uuid(userId)}/organization", HttpMethod.Put, SchoolRequestScope.ORGANIZATION) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()
    } catch (e: SchoolApiHttpException) {
        // Servers without the /organization variant expose the same update at PUT /users/{userId}.
        if (e.statusCode != 404 && e.statusCode != 405) throw e
        client.request("/users/${uuid(userId)}", HttpMethod.Put, SchoolRequestScope.ORGANIZATION) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()
    }

    suspend fun setUserEnabled(userId: String, enabled: Boolean, scope: SchoolRequestScope): UserResponseDto =
        client.request(
            "/users/${uuid(userId)}/${if (enabled) "enable" else "disable"}",
            HttpMethod.Post, scope
        ).body()

    suspend fun archiveUser(userId: String, scope: SchoolRequestScope = SchoolRequestScope.ORGANIZATION) {
        client.request("/users/${uuid(userId)}/archive", HttpMethod.Post, scope)
    }

    suspend fun restoreUser(userId: String, scope: SchoolRequestScope = SchoolRequestScope.ORGANIZATION) {
        client.request("/users/${uuid(userId)}/restore", HttpMethod.Post, scope)
    }

    /** Never log or persist returned temporaryPassword. */
    suspend fun resetUserPassword(userId: String, scope: SchoolRequestScope): UserResponseDto =
        client.request("/users/${uuid(userId)}/reset-password", HttpMethod.Post, scope).body()

    // Use the selected authorized request context for role and permission catalogs.
    suspend fun roles(scope: SchoolRequestScope): List<RoleDto> =
        client.get("/roles", scope).body()

    /** GET /roles/{roleId}: the current server copy of one role, including its permission codes. */
    suspend fun role(roleId: String, scope: SchoolRequestScope): RoleDto =
        client.get("/roles/${uuid(roleId)}", scope).body()

    suspend fun permissions(scope: SchoolRequestScope): List<PermissionDto> =
        client.get("/roles/permissions", scope).body()

    suspend fun userAssignments(userId: String, scope: SchoolRequestScope): List<UserRoleAssignmentDto> =
        client.get("/users/${uuid(userId)}/roles", scope).body()

    suspend fun assign(
        userId: String,
        body: RoleAssignRequest,
        scope: SchoolRequestScope
    ): UserRoleAssignmentDto = client.request(
        "/users/${uuid(userId)}/roles", HttpMethod.Post, scope
    ) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()

    suspend fun revoke(userId: String, assignmentId: String, scope: SchoolRequestScope) {
        client.request(
            "/users/${uuid(userId)}/roles/${uuid(assignmentId)}",
            HttpMethod.Delete,
            scope
        )
    }

    suspend fun createRole(body: RoleUpsertRequest, scope: SchoolRequestScope): RoleDto =
        client.request("/roles", HttpMethod.Post, scope) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun updateRole(roleId: String, body: RoleUpsertRequest, scope: SchoolRequestScope): RoleDto =
        client.request(
            "/roles/${uuid(roleId)}", HttpMethod.Patch, scope
        ) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    /** DELETE archives a custom role, it does not permanently remove it. */
    suspend fun archiveRole(roleId: String, scope: SchoolRequestScope) {
        client.request("/roles/${uuid(roleId)}", HttpMethod.Delete, scope)
    }

    suspend fun createStaff(body: StaffCreateRequest, scope: SchoolRequestScope): StaffCreatedDto =
        client.request("/staff", HttpMethod.Post, scope) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    /** Load names for optional resource-restricted grants. Data is still server-filtered. */
    suspend fun resourceChoices(type: String, search: String, scope: SchoolRequestScope): List<ResourceChoice> = when (type) {
        "CLASS" -> catalogJson.decodeFromString<List<ClassChoiceDto>>(client.get("/academics/classes", scope).bodyAsText())
            .mapNotNull { it.id?.let { id -> ResourceChoice(id, it.name ?: "Unnamed class") } }
        "CLASS_SECTION" -> catalogJson.decodeFromString<List<ClassSectionChoiceDto>>(client.get("/academics/class-sections", scope).bodyAsText())
            .mapNotNull { item -> item.id?.let { id ->
                ResourceChoice(id, listOfNotNull(item.className, item.name).joinToString(" · ").ifEmpty { "Unnamed section" })
            } }
        "SUBJECT" -> catalogJson.decodeFromString<List<SubjectChoiceDto>>(client.get("/academics/subjects", scope).bodyAsText())
            .mapNotNull { it.id?.let { id -> ResourceChoice(id, it.name ?: "Unnamed subject") } }
        "STUDENT" -> client.request("/students", HttpMethod.Get, scope) {
            url.parameters.append("page", "0")
            url.parameters.append("size", "50")
            if (search.isNotBlank()) url.parameters.append("nameOrId", search.trim())
        }.bodyAsText().let { catalogJson.decodeFromString<StudentChoicePageDto>(it) }.content.mapNotNull { student -> student.id?.let { id ->
            ResourceChoice(id, listOfNotNull(student.firstName, student.lastName).joinToString(" ").ifBlank {
                student.admissionNumber ?: "Unnamed student"
            } + (student.admissionNumber?.let { " · $it" } ?: ""))
        } }
        else -> emptyList() // Other resource types need their own verified listing contracts.
    }

}
