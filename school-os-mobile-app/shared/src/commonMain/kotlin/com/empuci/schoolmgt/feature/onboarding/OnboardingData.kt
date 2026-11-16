package com.empuci.schoolmgt.feature.onboarding

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.russhwolf.settings.Settings
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*

/** Items of a list response, whether the server returns a bare array or a page with "content". */
internal fun parseItems(raw: String): List<JsonObject> {
    val root = Json.parseToJsonElement(raw)
    val array = when (root) {
        is JsonArray -> root
        is JsonObject -> root["content"] as? JsonArray ?: JsonArray(emptyList())
        else -> JsonArray(emptyList())
    }
    return array.mapNotNull { it as? JsonObject }
}

private fun JsonObject.text(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
private fun JsonObject.flag(key: String) = (get(key) as? JsonPrimitive)?.booleanOrNull == true

/**
 * Looks at the school's real data to find out which setup steps are already done, so the guide ticks itself off as
 * the person works. A step that cannot be checked (no permission, no campus selected, network error) is reported
 * as unknown (null) and never blocks anything.
 */
class OnboardingProbe(private val client: AuthenticatedSchoolApiClient) {
    private suspend fun items(path: String, scope: SchoolRequestScope, query: Map<String, String> = emptyMap()): List<JsonObject>? =
        try {
            parseItems(client.request(path, HttpMethod.Get, scope) {
                url.parameters.append("size", "50")
                query.forEach { (k, v) -> url.parameters.append(k, v) }
            }.bodyAsText())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    suspend fun run(ownerId: String, hasCampus: Boolean): Map<String, Boolean?> {
        val org = SchoolRequestScope.ORGANIZATION
        val branch = SchoolRequestScope.ACTIVE_BRANCH
        val result = linkedMapOf<String, Boolean?>()

        val campuses = items("/branches", org)
        result["campus"] = campuses?.isNotEmpty()

        val sessions = items("/academic-sessions", org)
        result["session"] = sessions?.isNotEmpty()
        val session = sessions?.firstOrNull { it.flag("isCurrent") } ?: sessions?.firstOrNull()
        val sessionId = session?.text("id")
        result["terms"] = when {
            sessions == null -> null
            sessionId == null -> false
            else -> items("/academic-sessions/$sessionId/terms", org)?.isNotEmpty()
        }

        result["classes"] = items("/academics/classes", org)?.isNotEmpty()
        result["subjects"] = items("/academics/subjects", org)?.isNotEmpty()

        if (!hasCampus) {
            listOf("sections", "section_subjects", "students", "fees").forEach { result[it] = null }
        } else {
            val sections = items("/academics/class-sections", branch)
            result["sections"] = sections?.isNotEmpty()
            result["section_subjects"] = when {
                sections == null -> null
                sections.isEmpty() -> false
                else -> sections.take(3).mapNotNull { it.text("id") }.any { id ->
                    items("/academics/class-sections/$id/subjects", branch)?.isNotEmpty() == true
                }
            }
            result["students"] = items("/students", branch)?.isNotEmpty()
            result["fees"] = if (sessionId == null) false
                else items("/fee-structures", branch, mapOf("academicSessionId" to sessionId))?.isNotEmpty()
        }

        val roles = items("/roles", org)
        result["roles"] = roles?.any { !it.flag("systemRole") }

        val staff = items("/staff", org)?.filter { it.text("id") != ownerId }
        result["staff"] = staff?.isNotEmpty()
        result["assign_roles"] = staff?.any { (it["roles"] as? JsonArray)?.isNotEmpty() == true }

        result["branding"] = try {
            (Json.parseToJsonElement(client.request("/branding", HttpMethod.Get, org).bodyAsText()) as? JsonObject)?.get("logo") is JsonObject
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        return result
    }
}

/** Remembers, per school and device, what the person confirmed, skipped or dismissed. */
class OnboardingStore(private val settings: Settings = Settings()) {
    private fun key(slug: String, name: String) = "schoolos.onboarding.$slug.$name"
    private fun read(slug: String, name: String): Set<String> =
        settings.getString(key(slug, name), "").split(',').filter { it.isNotBlank() }.toSet()
    private fun write(slug: String, name: String, values: Set<String>) { settings.putString(key(slug, name), values.joinToString(",")) }

    fun confirmed(slug: String) = read(slug, "done")
    fun skipped(slug: String) = read(slug, "skipped")
    fun saveConfirmed(slug: String, ids: Set<String>) = write(slug, "done", ids)
    fun saveSkipped(slug: String, ids: Set<String>) = write(slug, "skipped", ids)
    fun welcomed(slug: String) = settings.getBoolean(key(slug, "welcomed"), false)
    fun setWelcomed(slug: String) = settings.putBoolean(key(slug, "welcomed"), true)
    fun cardHidden(slug: String) = settings.getBoolean(key(slug, "hidden"), false)
    fun setCardHidden(slug: String, hidden: Boolean) = settings.putBoolean(key(slug, "hidden"), hidden)
}
