package com.empuci.schoolmgt.feature.notifyadmin

import com.empuci.schoolmgt.core.network.*
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.serialization.json.*

/** An in-app notification that staff sent through /notifications/manage. */
data class SentAlert(
    val id: String, val title: String, val message: String, val targetRole: String? = null,
    val targetUserId: String? = null, val read: Boolean = false, val createdAt: String? = null
)

data class SentAlertPage(val rows: List<SentAlert>, val page: Int, val more: Boolean)

private fun JsonObject.alertText(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull

internal fun decodeSentAlert(o: JsonObject) = SentAlert(
    id = o.alertText("id")?.takeIf { it.isNotBlank() } ?: error("Missing notification ID"),
    title = o.alertText("title").orEmpty().ifBlank { "Untitled" },
    message = o.alertText("message").orEmpty(),
    targetRole = o.alertText("targetRole")?.takeIf { it.isNotBlank() },
    targetUserId = o.alertText("targetUserId")?.takeIf { it.isNotBlank() },
    read = (o["read"] as? JsonPrimitive)?.booleanOrNull == true,
    createdAt = o.alertText("createdAt")
)

internal fun decodeSentAlertPage(raw: String, requested: Int): SentAlertPage {
    val root = Json.parseToJsonElement(raw).jsonObject
    val content = root["content"] as? JsonArray ?: error("Unexpected notification list")
    val rows = content.map { decodeSentAlert(it.jsonObject) }
    val meta = root["page"] as? JsonObject
    val number = (meta?.get("number") as? JsonPrimitive)?.intOrNull ?: requested
    val pages = (meta?.get("totalPages") as? JsonPrimitive)?.intOrNull
    return SentAlertPage(rows, number, pages != null && rows.isNotEmpty() && number + 1 < pages)
}

internal fun sendAlertBody(title: String, message: String, userId: String?, role: String?): JsonObject {
    require(title.isNotBlank() && message.isNotBlank()) { "Enter a title and a message" }
    require(userId.isNullOrBlank() != role.isNullOrBlank()) { "Choose exactly one person or one role" }
    return buildJsonObject {
        put("title", title.trim())
        put("message", message.trim())
        if (!userId.isNullOrBlank()) put("targetUserId", userId)
        if (!role.isNullOrBlank()) put("targetRole", role)
    }
}

internal fun decodeSettingsMap(raw: String): Map<String, String> =
    Json.parseToJsonElement(raw).jsonObject.mapValues { (it.value as? JsonPrimitive)?.contentOrNull.orEmpty() }

internal fun saveSettingsBody(group: String, values: Map<String, String>): JsonObject {
    require(isValidSettingGroup(group)) { "Enter a valid settings group" }
    require(values.isNotEmpty() && values.keys.all { it.isNotBlank() }) { "Change at least one value" }
    return buildJsonObject {
        put("settingGroup", group)
        put("configurations", buildJsonObject { values.forEach { (k, v) -> put(k.trim(), v) } })
    }
}

internal fun isValidSettingGroup(group: String) = Regex("[A-Za-z0-9_.-]{1,64}").matches(group)

/** GET /auth/has-permission returns a map such as {"hasPermission": true}; read its single boolean. */
internal fun decodePermissionCheck(raw: String): Boolean? =
    (Json.parseToJsonElement(raw) as? JsonObject)?.values?.firstNotNullOfOrNull { (it as? JsonPrimitive)?.booleanOrNull }

interface NotifyAdminRepository {
    suspend fun hasPermission(code: String, branchId: String?): Boolean?
    suspend fun sent(page: Int): SentAlertPage
    suspend fun send(title: String, message: String, targetUserId: String?, targetRole: String?): SentAlert
    suspend fun settings(group: String): Map<String, String>
    suspend fun saveSettings(group: String, values: Map<String, String>)
    suspend fun testEmail(): String
}

class NotifyAdminApi(private val client: AuthenticatedSchoolApiClient) : NotifyAdminRepository {
    private val branch = SchoolRequestScope.ACTIVE_BRANCH
    private val organization = SchoolRequestScope.ORGANIZATION

    override suspend fun hasPermission(code: String, branchId: String?): Boolean? {
        require(Regex("[A-Z0-9_]{1,80}").matches(code)) { "Invalid permission code" }
        return decodePermissionCheck(client.request("/auth/has-permission", HttpMethod.Get, branch) {
            url.parameters.append("permissionCode", code)
            if (branchId != null) url.parameters.append("branchId", branchId)
        }.bodyAsText())
    }

    override suspend fun sent(page: Int): SentAlertPage {
        require(page >= 0)
        val raw = client.request("/notifications/manage", HttpMethod.Get, branch) {
            url.parameters.append("page", page.toString()); url.parameters.append("size", "20")
        }.bodyAsText()
        return decodeSentAlertPage(raw, page)
    }

    override suspend fun send(title: String, message: String, targetUserId: String?, targetRole: String?): SentAlert {
        val body = sendAlertBody(title, message, targetUserId, targetRole)
        val raw = client.request("/notifications/manage", HttpMethod.Post, branch) {
            contentType(ContentType.Application.Json); setBody(body.toString())
        }.bodyAsText()
        return decodeSentAlert(Json.parseToJsonElement(raw).jsonObject)
    }

    override suspend fun settings(group: String): Map<String, String> {
        require(isValidSettingGroup(group)) { "Enter a valid settings group" }
        return decodeSettingsMap(client.get("/notifications/settings/$group", organization).bodyAsText())
    }

    override suspend fun saveSettings(group: String, values: Map<String, String>) {
        val body = saveSettingsBody(group, values)
        client.request("/notifications/settings", HttpMethod.Post, organization) {
            contentType(ContentType.Application.Json); setBody(body.toString())
        }
    }

    override suspend fun testEmail(): String =
        client.request("/notifications/test/email", HttpMethod.Post, organization).bodyAsText()
}
