package com.empuci.schoolmgt.core.network

import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SignInRequiredException
import com.empuci.schoolmgt.core.security.UserSession
import io.ktor.client.HttpClient
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.random.Random
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod

/** Request context must be explicit; a selected branch alone never grants permission. */
enum class SchoolRequestScope {
    ORGANIZATION,
    ACTIVE_BRANCH
}

/** Recruitment scope header for school-side recruitment endpoints. */
enum class RecruitmentScope {
    CURRENT_BRANCH,
    ALL_CAMPUSES
}

class BranchSelectionRequiredException : IllegalStateException(
    "Select a branch before opening this feature."
)

class BranchContextChangedException : IllegalStateException(
    "The active branch changed. Please reload this screen."
)

private fun friendlyMessage(statusCode: Int, serverMessage: String?, code: String?): String = when (code) {
    "SUBSCRIPTION_INACTIVE" -> serverMessage?.takeIf { it.isNotBlank() }
        ?: "Your school's subscription is inactive. Ask your school owner to renew or upgrade the plan."
    "FEATURE_NOT_ENTITLED" -> serverMessage?.takeIf { it.isNotBlank() }
        ?: "This feature is not included in your school's current plan."
    "PLAN_LIMIT_REACHED" -> serverMessage?.takeIf { it.isNotBlank() }
        ?: "Your school has reached the plan limit for this resource."
    else -> serverMessage?.takeIf { it.isNotBlank() } ?: when (statusCode) {
        400 -> "Please check the fields and try again."
        401 -> "Please sign in again."
        403 -> "You do not have permission to do this."
        404 -> "The requested resource was not found."
        409 -> "The operation conflicts with the current saved record. Review the server."
        413 -> "That file is too large."
        422 -> "This action is blocked by a school rule."
        in 500..599 -> "An unexpected server error occurred. Please try again later."
        else -> "Request failed (HTTP $statusCode)."
    }
}

class SchoolApiHttpException(
    val statusCode: Int,
    serverMessage: String? = null,
    val code: String? = null,
) : Exception(friendlyMessage(statusCode, serverMessage, code)) {
    val isSubscriptionError: Boolean
        get() = code == "SUBSCRIPTION_INACTIVE" || code == "FEATURE_NOT_ENTITLED" || code == "PLAN_LIMIT_REACHED"
}

private fun newIdempotencyKey(): String {
    val bytes = Random.nextBytes(16)
    bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x40).toByte()
    bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte()
    val hex = bytes.joinToString("") { byte ->
        val unsigned = byte.toInt() and 0xFF
        "0123456789abcdef"[unsigned ushr 4].toString() + "0123456789abcdef"[unsigned and 15]
    }
    return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-" +
        "${hex.substring(16, 20)}-${hex.substring(20)}"
}

private fun errorMessage(body: String): String? = try {
    val objectBody = Json.parseToJsonElement(body) as? JsonObject
    sequenceOf("message", "detail", "title")
        .mapNotNull { field ->
            (objectBody?.get(field) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        }
        .firstOrNull()
} catch (_: Exception) { null }

private fun errorCode(body: String): String? = try {
    val objectBody = Json.parseToJsonElement(body) as? JsonObject
    (objectBody?.get("code") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
} catch (_: Exception) { null }

/**
 * Reuses the app's existing Ktor client and authenticated school session.
 * Only use with school-scoped endpoints whose actual routes have been verified.
 * For retry support, configure only replayable request bodies (e.g. JSON DTOs).
 */
class AuthenticatedSchoolApiClient(
    private val client: HttpClient,
    private val sessionManager: SessionManager
) {
    suspend fun get(
        endpoint: String,
        scope: SchoolRequestScope
    ): HttpResponse = request(endpoint, HttpMethod.Get, scope)

    suspend fun request(
        endpoint: String,
        method: HttpMethod,
        scope: SchoolRequestScope,
        signOutOnUnauthorized: Boolean = true,
        recruitmentScope: RecruitmentScope? = null,
        configure: HttpRequestBuilder.() -> Unit = {}
    ): HttpResponse {
        val original = (sessionManager.state.value as? SessionState.SignedIn)?.session
            ?: throw SignInRequiredException()
        // A branch-only user must carry their selected, explicitly authorized campus
        // even if an older feature labels a read request ORGANIZATION. This never
        // invents or elevates permissions: the backend still checks the branch/role.
        val organizationGrant = original.user.assignments.any { assignment ->
            assignment.scope.type == "ORGANIZATION" &&
                assignment.scope.organization?.id == original.user.organizationId
        }
        val branchId = when {
            // Backend RecruitmentScopeInterceptor rejects ALL_CAMPUSES when X-Active-Branch is also sent.
            recruitmentScope == RecruitmentScope.ALL_CAMPUSES -> null
            scope == SchoolRequestScope.ACTIVE_BRANCH -> sessionManager.activeBranchId.value
                ?: throw BranchSelectionRequiredException()
            organizationGrant -> null
            else -> sessionManager.activeBranchId.value?.takeIf { selected ->
                PermissionEvaluator.explicitBranches(original).any { it.first == selected }
            }
        }
        val url = SchoolApiConfig.schoolApiUrl(original.schoolSlug, endpoint)
        // One key per logical mutation, stable even if the bearer token needs refreshing.
        val idempotencyKey = if (method == HttpMethod.Post || method == HttpMethod.Put ||
            method == HttpMethod.Patch) newIdempotencyKey() else null

        suspend fun send(accessToken: String): HttpResponse = client.request(url) {
            this.method = method
            expectSuccess = false
            header(HttpHeaders.Authorization, "Bearer $accessToken")
            if (idempotencyKey != null) header("X-Idempotency-Key", idempotencyKey)
            if (recruitmentScope != null) header("X-Recruitment-Scope", recruitmentScope.name)
            if (branchId != null) header("X-Active-Branch", branchId)
            configure()
        }

        var response = send(original.accessToken)
        if (response.status.value == 401 && signOutOnUnauthorized) {
            val updatedToken = sessionManager.refreshAfterUnauthorized(original)
            response = send(updatedToken)
            if (response.status.value == 401) {
                sessionManager.invalidateIfCurrentToken(updatedToken)
                throw SignInRequiredException()
            }
        }

        // Do not surface an old branch's response after the user switches contexts.
        ensureStillCurrent(original, scope, branchId)

        if (response.status.value !in 200..299) {
            val status = response.status.value
            // 500 responses use a safe generic retry message; other API errors surface
            // the backend's readable `message` field, including 400/403/404/409/413/422.
            val body = response.bodyAsText()
            val message = if (status == 500) null else errorMessage(body)
            val code = if (status == 500) null else errorCode(body)
            throw SchoolApiHttpException(status, message, code)
        }
        return response
    }

    private fun ensureStillCurrent(
        original: UserSession,
        scope: SchoolRequestScope,
        branchId: String?
    ) {
        val current = (sessionManager.state.value as? SessionState.SignedIn)?.session
            ?: throw SignInRequiredException()

        if (current.schoolSlug != original.schoolSlug ||
            current.user.id != original.user.id ||
            current.refreshToken != original.refreshToken
        ) throw SignInRequiredException()

        // An ORGANIZATION-labelled request from a branch-only user is also tied
        // to a campus, so stale responses must be discarded on campus changes.
        if (branchId != null && sessionManager.activeBranchId.value != branchId) {
            throw BranchContextChangedException()
        }
    }
}
