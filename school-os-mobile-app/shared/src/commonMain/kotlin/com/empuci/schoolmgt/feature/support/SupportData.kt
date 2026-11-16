package com.empuci.schoolmgt.feature.support

import com.empuci.schoolmgt.core.network.*
import io.ktor.client.call.body
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.serialization.json.*

val TICKET_CATEGORIES = listOf(
    "TECHNICAL_ISSUE" to "Technical issue", "ACCOUNT_ACCESS" to "Account access", "BILLING" to "Billing",
    "STUDENT_RECORDS" to "Student records", "RESULTS_AND_GRADING" to "Results and grading", "ATTENDANCE" to "Attendance",
    "FEATURE_REQUEST" to "Feature request", "OTHER" to "Other"
)
const val TICKET_ATTACHMENT_LIMIT = 10 * 1024 * 1024

fun ticketCategoryLabel(code: String) = TICKET_CATEGORIES.firstOrNull { it.first == code }?.second ?: code.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
fun ticketStatusLabel(code: String) = when (code) {
    "WAITING_FOR_CUSTOMER" -> "Waiting for you"
    "WAITING_FOR_SUPPORT" -> "Waiting for support"
    "IN_PROGRESS" -> "In progress"
    else -> code.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
}

data class TicketSummary(
    val id: String, val number: String, val subject: String, val category: String, val priority: String,
    val status: String, val messageCount: Long = 0, val updatedAt: String? = null
) {
    val canReopen get() = status == "RESOLVED" || status == "CLOSED"
    val canReply get() = status != "CLOSED"
}

data class TicketMessage(val id: String, val sender: String, val fromSupport: Boolean, val message: String, val createdAt: String?)
data class TicketAttachment(val id: String, val messageId: String?, val fileName: String, val contentType: String, val size: Long)
data class TicketEvent(val action: String, val note: String?, val createdAt: String?)
data class TicketDetail(
    val summary: TicketSummary, val description: String, val messages: List<TicketMessage>,
    val attachments: List<TicketAttachment>, val history: List<TicketEvent>
)
data class TicketPage(val rows: List<TicketSummary>, val page: Int, val more: Boolean)

private fun JsonObject.ticketText(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
private fun JsonObject.party(key: String) = (get(key) as? JsonObject)?.let { it.ticketText("name") ?: it.ticketText("email") }

internal fun decodeTicketSummary(o: JsonObject) = TicketSummary(
    id = o.ticketText("id") ?: error("Missing ticket ID"),
    number = o.ticketText("ticketNumber") ?: "Ticket",
    subject = o.ticketText("subject") ?: "No subject",
    category = o.ticketText("category") ?: "OTHER",
    priority = o.ticketText("priority") ?: "NORMAL",
    status = o.ticketText("status") ?: "OPEN",
    messageCount = (o["messageCount"] as? JsonPrimitive)?.longOrNull ?: 0,
    updatedAt = o.ticketText("updatedAt") ?: o.ticketText("createdAt")
)

internal fun decodeTicketDetail(raw: String): TicketDetail {
    val o = Json.parseToJsonElement(raw) as? JsonObject ?: error("Unexpected ticket response")
    fun list(key: String) = (o[key] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    return TicketDetail(
        summary = decodeTicketSummary(o),
        description = o.ticketText("description").orEmpty(),
        // Internal staff notes are never shown to the school.
        messages = list("messages").filterNot { (it["internal"] as? JsonPrimitive)?.booleanOrNull == true }.map { m ->
            TicketMessage(m.ticketText("id").orEmpty(), m.party("sender") ?: "Support", m.ticketText("senderType") == "PLATFORM_ADMIN",
                m.ticketText("message").orEmpty(), m.ticketText("createdAt"))
        },
        attachments = list("attachments").mapNotNull { a ->
            val id = a.ticketText("id") ?: return@mapNotNull null
            TicketAttachment(id, a.ticketText("messageId"), a.ticketText("fileName") ?: "Attachment",
                a.ticketText("contentType") ?: "application/octet-stream", (a["fileSize"] as? JsonPrimitive)?.longOrNull ?: 0)
        },
        history = list("history").map { TicketEvent(it.ticketText("action").orEmpty(), it.ticketText("note"), it.ticketText("createdAt")) }
    )
}

internal fun decodeTicketPage(raw: String, requested: Int): TicketPage {
    val root = Json.parseToJsonElement(raw) as? JsonObject ?: error("Unexpected ticket list")
    val rows = (root["content"] as? JsonArray ?: error("Unexpected ticket list")).map { decodeTicketSummary(it.jsonObject) }
    val meta = root["page"] as? JsonObject
    val number = (meta?.get("number") as? JsonPrimitive)?.intOrNull ?: requested
    val pages = (meta?.get("totalPages") as? JsonPrimitive)?.intOrNull
    return TicketPage(rows, number, pages != null && rows.isNotEmpty() && number + 1 < pages)
}

internal fun createTicketBody(subject: String, description: String, category: String, branchId: String?): JsonObject {
    require(subject.isNotBlank() && subject.trim().length <= 200) { "Enter a subject of up to 200 characters" }
    require(description.isNotBlank() && description.trim().length <= 10000) { "Describe the problem in up to 10,000 characters" }
    require(TICKET_CATEGORIES.any { it.first == category }) { "Choose a category" }
    return buildJsonObject {
        put("subject", subject.trim()); put("description", description.trim()); put("category", category)
        if (!branchId.isNullOrBlank()) put("branchId", branchId)
    }
}

internal fun ticketReplyBody(message: String): JsonObject {
    require(message.isNotBlank() && message.trim().length <= 10000) { "Write a reply of up to 10,000 characters" }
    return buildJsonObject { put("message", message.trim()) }
}

internal fun ticketReopenBody(reason: String): JsonObject {
    require(reason.isNotBlank() && reason.trim().length <= 1000) { "Explain why you are reopening (up to 1,000 characters)" }
    return buildJsonObject { put("reason", reason.trim()) }
}

internal fun safeAttachmentName(raw: String): String {
    val name = raw.substringAfterLast('/').substringAfterLast('\\').trim()
    require(name.matches(Regex("[A-Za-z0-9_. ()-]{1,120}"))) { "Rename the file using letters, numbers, spaces, dots, dashes or underscores" }
    return name
}

private fun validTicketId(value: String): String {
    require(Regex("[0-9a-fA-F-]{36}").matches(value)) { "Invalid ticket reference" }
    return value
}

interface SupportRepository {
    suspend fun tickets(status: String?, query: String, page: Int): TicketPage
    suspend fun create(subject: String, description: String, category: String, branchId: String?): TicketDetail
    suspend fun detail(id: String): TicketDetail
    suspend fun reply(id: String, message: String): TicketDetail
    suspend fun reopen(id: String, reason: String): TicketDetail
    suspend fun upload(ticketId: String, fileName: String, mime: String, bytes: ByteArray, messageId: String?): TicketAttachment
    suspend fun download(ticketId: String, attachmentId: String): ByteArray
}

class SupportApi(private val client: AuthenticatedSchoolApiClient) : SupportRepository {
    private val scope = SchoolRequestScope.ORGANIZATION

    override suspend fun tickets(status: String?, query: String, page: Int): TicketPage {
        require(page >= 0)
        val raw = client.request("/support/tickets", HttpMethod.Get, scope) {
            url.parameters.append("page", page.toString()); url.parameters.append("size", "20")
            if (!status.isNullOrBlank()) url.parameters.append("status", status)
            if (query.isNotBlank()) url.parameters.append("q", query.trim().take(100))
        }.bodyAsText()
        return decodeTicketPage(raw, page)
    }

    override suspend fun create(subject: String, description: String, category: String, branchId: String?): TicketDetail {
        val body = createTicketBody(subject, description, category, branchId)
        return decodeTicketDetail(client.request("/support/tickets", HttpMethod.Post, scope) {
            contentType(ContentType.Application.Json); setBody(body.toString())
        }.bodyAsText())
    }

    override suspend fun detail(id: String) = decodeTicketDetail(client.get("/support/tickets/${validTicketId(id)}", scope).bodyAsText())

    override suspend fun reply(id: String, message: String): TicketDetail {
        val body = ticketReplyBody(message)
        return decodeTicketDetail(client.request("/support/tickets/${validTicketId(id)}/messages", HttpMethod.Post, scope) {
            contentType(ContentType.Application.Json); setBody(body.toString())
        }.bodyAsText())
    }

    override suspend fun reopen(id: String, reason: String): TicketDetail {
        val body = ticketReopenBody(reason)
        return decodeTicketDetail(client.request("/support/tickets/${validTicketId(id)}/reopen", HttpMethod.Post, scope) {
            contentType(ContentType.Application.Json); setBody(body.toString())
        }.bodyAsText())
    }

    override suspend fun upload(ticketId: String, fileName: String, mime: String, bytes: ByteArray, messageId: String?): TicketAttachment {
        require(bytes.isNotEmpty() && bytes.size <= TICKET_ATTACHMENT_LIMIT) { "Choose a nonempty file of up to 10 MB" }
        val safeName = safeAttachmentName(fileName)
        val type = mime.takeIf { Regex("[A-Za-z0-9.+-]+/[A-Za-z0-9.+-]+").matches(it) } ?: "application/octet-stream"
        val raw = client.request("/support/tickets/${validTicketId(ticketId)}/attachments", HttpMethod.Post, scope) {
            if (!messageId.isNullOrBlank()) url.parameters.append("messageId", validTicketId(messageId))
            setBody(MultiPartFormDataContent(formData {
                append("file", bytes, Headers.build {
                    append(HttpHeaders.ContentDisposition, "filename=\"$safeName\"")
                    append(HttpHeaders.ContentType, type)
                })
            }))
        }.bodyAsText()
        val o = Json.parseToJsonElement(raw) as? JsonObject ?: error("Unexpected attachment response")
        return TicketAttachment(o.ticketText("id") ?: error("Missing attachment ID"), o.ticketText("messageId"),
            o.ticketText("fileName") ?: safeName, o.ticketText("contentType") ?: type, (o["fileSize"] as? JsonPrimitive)?.longOrNull ?: bytes.size.toLong())
    }

    override suspend fun download(ticketId: String, attachmentId: String): ByteArray {
        val bytes = client.get("/support/tickets/${validTicketId(ticketId)}/attachments/${validTicketId(attachmentId)}", scope).body<ByteArray>()
        require(bytes.size <= 20 * 1024 * 1024) { "This attachment is too large to open on the device" }
        return bytes
    }
}
