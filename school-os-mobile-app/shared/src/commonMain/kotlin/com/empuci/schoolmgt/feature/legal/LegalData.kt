package com.empuci.schoolmgt.feature.legal

import com.empuci.schoolmgt.core.network.*
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.serialization.json.*

val REQUEST_TYPES = listOf(
    "ACCESS" to "Get a copy of my data", "CORRECTION" to "Correct my data", "DELETION" to "Delete my data",
    "RESTRICTION" to "Restrict how my data is used", "PORTABILITY" to "Move my data elsewhere",
    "OBJECTION" to "Object to how my data is used", "OTHER" to "Something else"
)
val RELATIONSHIPS = listOf("PARENT" to "Parent", "STUDENT" to "Student", "STAFF" to "Staff", "OTHER" to "Other")

fun requestTypeLabel(code: String) = REQUEST_TYPES.firstOrNull { it.first == code }?.second ?: code

data class LegalDocSummary(
    val key: String, val title: String, val category: String?, val versionLabel: String?, val effectiveDate: String?,
    val requiresAcceptance: Boolean
)
data class LegalDocument(val summary: LegalDocSummary, val format: String, val content: String)
data class LegalRequirement(
    val documentKey: String, val title: String, val versionId: String, val versionLabel: String?, val effectiveDate: String?,
    val accepted: Boolean, val acceptedAt: String?, val canAccept: Boolean
) {
    val pending get() = !accepted && canAccept
}
data class LegalAcceptance(val id: String, val title: String, val versionLabel: String?, val scope: String?, val acceptedAt: String?)
data class LegalAcceptancePage(val rows: List<LegalAcceptance>, val page: Int, val more: Boolean)
data class LegalReceipt(val reference: String?, val dueAt: String?, val message: String?)

private fun JsonObject.legalText(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
private fun JsonObject.legalFlag(key: String) = (get(key) as? JsonPrimitive)?.booleanOrNull == true

internal fun decodeLegalSummary(o: JsonObject) = LegalDocSummary(
    key = o.legalText("key") ?: error("A legal document has no key"),
    title = o.legalText("title") ?: "Untitled document",
    category = o.legalText("category"), versionLabel = o.legalText("versionLabel"), effectiveDate = o.legalText("effectiveDate"),
    requiresAcceptance = o.legalFlag("requiresAcceptance")
)

internal fun decodeLegalDocuments(raw: String): List<LegalDocSummary> =
    (Json.parseToJsonElement(raw) as? JsonArray ?: error("Unexpected legal document list")).map { decodeLegalSummary(it.jsonObject) }

internal fun decodeLegalDocument(raw: String): LegalDocument {
    val o = Json.parseToJsonElement(raw) as? JsonObject ?: error("Unexpected legal document")
    return LegalDocument(decodeLegalSummary(o), o.legalText("format") ?: "TEXT", o.legalText("content").orEmpty())
}

internal fun decodeRequirements(raw: String): List<LegalRequirement> =
    (Json.parseToJsonElement(raw) as? JsonArray ?: error("Unexpected requirements list")).map { e ->
        val o = e.jsonObject
        LegalRequirement(
            documentKey = o.legalText("documentKey") ?: error("A requirement has no document"),
            title = o.legalText("title") ?: "Untitled document",
            versionId = o.legalText("versionId") ?: error("A requirement has no version"),
            versionLabel = o.legalText("versionLabel"), effectiveDate = o.legalText("effectiveDate"),
            accepted = o.legalFlag("accepted"), acceptedAt = o.legalText("acceptedAt"), canAccept = o.legalFlag("canAccept")
        )
    }

internal fun decodeAcceptancePage(raw: String, requested: Int): LegalAcceptancePage {
    val root = Json.parseToJsonElement(raw) as? JsonObject ?: error("Unexpected acceptance list")
    val rows = (root["content"] as? JsonArray ?: error("Unexpected acceptance list")).map { e ->
        val o = e.jsonObject
        LegalAcceptance(o.legalText("id") ?: o.legalText("versionId").orEmpty(), o.legalText("title") ?: o.legalText("documentKey") ?: "Document",
            o.legalText("versionLabel"), o.legalText("scope"), o.legalText("acceptedAt"))
    }
    val meta = root["page"] as? JsonObject
    val number = (meta?.get("number") as? JsonPrimitive)?.intOrNull ?: requested
    val pages = (meta?.get("totalPages") as? JsonPrimitive)?.intOrNull
    return LegalAcceptancePage(rows, number, pages != null && rows.isNotEmpty() && number + 1 < pages)
}

internal fun decodeReceipt(raw: String): LegalReceipt {
    val o = Json.parseToJsonElement(raw) as? JsonObject ?: return LegalReceipt(null, null, null)
    return LegalReceipt(o.legalText("reference"), o.legalText("dueAt"), o.legalText("message"))
}

internal fun acceptBody(versionId: String): JsonObject {
    require(Regex("[0-9a-fA-F-]{36}").matches(versionId)) { "Invalid document version" }
    return buildJsonObject { put("versionId", versionId) }
}

internal fun ownRequestBody(type: String, relationship: String?, details: String): JsonObject {
    require(REQUEST_TYPES.any { it.first == type }) { "Choose what you are asking for" }
    require(relationship == null || RELATIONSHIPS.any { it.first == relationship }) { "Choose your relationship to the school" }
    require(details.trim().length <= 4000) { "Details can be up to 4,000 characters" }
    return buildJsonObject {
        put("requestType", type)
        if (relationship != null) put("relationship", relationship)
        if (details.isNotBlank()) put("details", details.trim())
    }
}

internal fun publicRequestBody(name: String, email: String, phone: String, schoolName: String, relationship: String,
    type: String, details: String): JsonObject {
    require(name.trim().length in 2..120) { "Enter your full name (2 to 120 characters)" }
    require(email.trim().length <= 254 && Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+").matches(email.trim())) { "Enter a valid email address" }
    require(phone.trim().length <= 40) { "Phone can be up to 40 characters" }
    require(schoolName.trim().length <= 200) { "School name can be up to 200 characters" }
    val base = ownRequestBody(type, relationship, details)
    return buildJsonObject {
        put("name", name.trim()); put("email", email.trim())
        if (phone.isNotBlank()) put("phone", phone.trim())
        if (schoolName.isNotBlank()) put("schoolName", schoolName.trim())
        base.forEach { (k, v) -> put(k, v) }
    }
}

/** Plain-text view of a legal document: strips HTML tags and Markdown heading marks so it reads cleanly on a phone. */
fun legalPlainText(format: String, content: String): String {
    var text = content
    if (format.equals("HTML", true) || Regex("<[a-zA-Z][^>]*>").containsMatchIn(text)) {
        text = text.replace(Regex("(?i)<br\\s*/?>|</p>|</h[1-6]>|</li>|</div>"), "\n")
            .replace(Regex("(?i)<li[^>]*>"), "• ").replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'")
    }
    return text.lines().joinToString("\n") { it.trimEnd().replace(Regex("^#{1,6}\\s*"), "").replace("**", "") }
        .replace(Regex("\n{3,}"), "\n\n").trim()
}

private fun validDocKey(key: String): String {
    require(Regex("[A-Za-z0-9_.-]{1,80}").matches(key)) { "Invalid document reference" }
    return key
}

interface LegalRepository {
    suspend fun requirements(): List<LegalRequirement>
    suspend fun accept(versionId: String)
    suspend fun acceptances(page: Int): LegalAcceptancePage
    suspend fun submitOwnRequest(type: String, relationship: String?, details: String): LegalReceipt
}

class LegalApi(private val client: AuthenticatedSchoolApiClient) : LegalRepository {
    // The backend evaluates organization-level acceptance rights with BranchContext, so
    // even an organization-scoped caller must send a valid campus header here.
    private val scope = SchoolRequestScope.ACTIVE_BRANCH

    override suspend fun requirements() = decodeRequirements(client.get("/legal/requirements", scope).bodyAsText())

    override suspend fun accept(versionId: String) {
        val body = acceptBody(versionId)
        client.request("/legal/acceptances", HttpMethod.Post, scope) {
            contentType(ContentType.Application.Json); setBody(body.toString())
        }.bodyAsText()
    }

    override suspend fun acceptances(page: Int): LegalAcceptancePage {
        require(page >= 0)
        val raw = client.request("/legal/acceptances", HttpMethod.Get, scope) {
            url.parameters.append("page", page.toString()); url.parameters.append("size", "20")
        }.bodyAsText()
        return decodeAcceptancePage(raw, page)
    }

    override suspend fun submitOwnRequest(type: String, relationship: String?, details: String): LegalReceipt {
        val body = ownRequestBody(type, relationship, details)
        return decodeReceipt(client.request("/legal/data-requests", HttpMethod.Post, scope) {
            contentType(ContentType.Application.Json); setBody(body.toString())
        }.bodyAsText())
    }
}

/** Public legal pages and the signed-out privacy request form. No sign-in needed. */
class PublicLegalApi(private val client: HttpClient) {
    private val base = "${SchoolApiConfig.baseUrl}/api/v1/public/legal"

    private suspend fun checked(response: io.ktor.client.statement.HttpResponse): String {
        val text = response.bodyAsText()
        if (!response.status.isSuccess()) {
            val message = runCatching { (Json.parseToJsonElement(text) as? JsonObject)?.legalText("message") }.getOrNull()
            error(message ?: "The server could not complete this request (${response.status.value}).")
        }
        return text
    }

    suspend fun documents() = decodeLegalDocuments(checked(client.get("$base/documents") { expectSuccess = false }))

    suspend fun document(key: String, version: String? = null): LegalDocument {
        val url = "$base/documents/${validDocKey(key)}" + if (version.isNullOrBlank()) "" else "?version=" + version.trim().take(60).encodeURLParameter()
        return decodeLegalDocument(checked(client.get(url) { expectSuccess = false }))
    }

    suspend fun submitRequest(body: JsonObject): LegalReceipt = decodeReceipt(checked(client.post("$base/data-requests") {
        expectSuccess = false; contentType(ContentType.Application.Json); setBody(body.toString())
    }))
}
