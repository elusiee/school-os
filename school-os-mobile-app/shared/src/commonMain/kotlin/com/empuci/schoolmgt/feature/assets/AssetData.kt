package com.empuci.schoolmgt.feature.assets

import androidx.compose.ui.graphics.ImageBitmap
import com.empuci.schoolmgt.core.network.*
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.serialization.json.*
import org.jetbrains.compose.resources.decodeToImageBitmap

val ASSET_CATEGORIES = listOf(
    "DOCUMENT" to "Document", "IMAGE" to "Image", "LOGO" to "Logo", "IMPORT_FILE" to "Import file", "OTHER" to "Other"
)
const val ASSET_UPLOAD_LIMIT = 10 * 1024 * 1024

fun assetCategoryLabel(code: String) = ASSET_CATEGORIES.firstOrNull { it.first == code }?.second
    ?: code.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> "${(bytes * 10 / (1024 * 1024)) / 10.0} MB"
}

data class Asset(
    val id: String, val name: String, val fileName: String, val category: String, val contentType: String,
    val sizeBytes: Long, val schoolLogo: Boolean, val createdAt: String? = null, val uploadedBy: String? = null
) {
    val isImage get() = contentType.startsWith("image/") && contentType != "image/svg+xml"
}
data class AssetPage(val rows: List<Asset>, val page: Int, val more: Boolean)
data class StorageUsage(val usedBytes: Long, val limitBytes: Long) {
    val fraction get() = if (limitBytes <= 0) 0f else (usedBytes.toFloat() / limitBytes).coerceIn(0f, 1f)
}

private fun JsonObject.assetText(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
private fun JsonObject.assetLong(key: String) = (get(key) as? JsonPrimitive)?.longOrNull

internal fun decodeAsset(o: JsonObject) = Asset(
    id = o.assetText("id") ?: error("Missing asset ID"),
    name = o.assetText("name") ?: o.assetText("fileName") ?: "Untitled",
    fileName = o.assetText("fileName") ?: "file",
    category = o.assetText("category") ?: "OTHER",
    contentType = o.assetText("contentType") ?: "application/octet-stream",
    sizeBytes = o.assetLong("sizeBytes") ?: 0,
    schoolLogo = (o["schoolLogo"] as? JsonPrimitive)?.booleanOrNull == true,
    createdAt = o.assetText("createdAt"),
    uploadedBy = (o["uploadedBy"] as? JsonObject)?.let { it.assetText("name") ?: it.assetText("email") }
)

internal fun decodeAssetPage(raw: String, requested: Int): AssetPage {
    val root = Json.parseToJsonElement(raw) as? JsonObject ?: error("Unexpected file list")
    val rows = (root["content"] as? JsonArray ?: error("Unexpected file list")).map { decodeAsset(it.jsonObject) }
    val meta = root["page"] as? JsonObject
    val number = (meta?.get("number") as? JsonPrimitive)?.intOrNull ?: requested
    val pages = (meta?.get("totalPages") as? JsonPrimitive)?.intOrNull
    return AssetPage(rows, number, pages != null && rows.isNotEmpty() && number + 1 < pages)
}

internal fun decodeUsage(raw: String): StorageUsage {
    val o = Json.parseToJsonElement(raw) as? JsonObject ?: error("Unexpected storage response")
    return StorageUsage(o.assetLong("usedBytes") ?: 0, o.assetLong("limitBytes") ?: 0)
}

/** GET /branding returns {"logo": AssetResponse|null}. */
internal fun decodeBrandingLogo(raw: String): Asset? =
    ((Json.parseToJsonElement(raw) as? JsonObject)?.get("logo") as? JsonObject)?.let(::decodeAsset)

internal fun setLogoBody(assetId: String): JsonObject {
    require(Regex("[0-9a-fA-F-]{36}").matches(assetId)) { "Invalid file reference" }
    return buildJsonObject { put("assetId", assetId) }
}

internal fun safeAssetFileName(raw: String): String {
    val name = raw.substringAfterLast('/').substringAfterLast('\\').trim()
    require(name.matches(Regex("[A-Za-z0-9_. ()-]{1,120}"))) { "Rename the file using letters, numbers, spaces, dots, dashes or underscores" }
    return name
}

/** Returns null when the bytes are not an image Skia can draw (for example SVG). */
fun decodeImageOrNull(bytes: ByteArray): ImageBitmap? = try { bytes.decodeToImageBitmap() } catch (_: Exception) { null }

private fun assetUuid(value: String): String {
    require(Regex("[0-9a-fA-F-]{36}").matches(value)) { "Invalid file reference" }
    return value
}

interface AssetRepository {
    suspend fun assets(category: String?, query: String, page: Int): AssetPage
    suspend fun usage(): StorageUsage
    suspend fun upload(fileName: String, mime: String, bytes: ByteArray, category: String, name: String?, branchId: String?): Asset
    suspend fun content(id: String): ByteArray
    suspend fun delete(id: String)
    suspend fun branding(): Asset?
    suspend fun logoContent(): ByteArray?
    suspend fun setLogo(assetId: String): Asset?
    suspend fun removeLogo()
}

class AssetApi(private val client: AuthenticatedSchoolApiClient) : AssetRepository {
    private val scope = SchoolRequestScope.ORGANIZATION

    override suspend fun assets(category: String?, query: String, page: Int): AssetPage {
        require(page >= 0)
        val raw = client.request("/assets", HttpMethod.Get, scope) {
            url.parameters.append("page", page.toString()); url.parameters.append("size", "20")
            if (!category.isNullOrBlank()) url.parameters.append("category", category)
            if (query.isNotBlank()) url.parameters.append("q", query.trim().take(100))
        }.bodyAsText()
        return decodeAssetPage(raw, page)
    }

    override suspend fun usage() = decodeUsage(client.get("/assets/usage", scope).bodyAsText())

    override suspend fun upload(fileName: String, mime: String, bytes: ByteArray, category: String, name: String?, branchId: String?): Asset {
        require(bytes.isNotEmpty() && bytes.size <= ASSET_UPLOAD_LIMIT) { "Choose a nonempty file of up to 10 MB" }
        require(ASSET_CATEGORIES.any { it.first == category }) { "Choose a category" }
        val safeName = safeAssetFileName(fileName)
        val type = mime.takeIf { Regex("[A-Za-z0-9.+-]+/[A-Za-z0-9.+-]+").matches(it) } ?: "application/octet-stream"
        val raw = client.request("/assets", HttpMethod.Post, scope) {
            url.parameters.append("category", category)
            if (!name.isNullOrBlank()) url.parameters.append("name", name.trim().take(150))
            if (!branchId.isNullOrBlank()) url.parameters.append("branchId", assetUuid(branchId))
            setBody(MultiPartFormDataContent(formData {
                append("file", bytes, Headers.build {
                    append(HttpHeaders.ContentDisposition, "filename=\"$safeName\"")
                    append(HttpHeaders.ContentType, type)
                })
            }))
        }.bodyAsText()
        return decodeAsset(Json.parseToJsonElement(raw).jsonObject)
    }

    override suspend fun content(id: String): ByteArray {
        val bytes = client.get("/assets/${assetUuid(id)}/content", scope).body<ByteArray>()
        require(bytes.size <= 20 * 1024 * 1024) { "This file is too large to open on the device" }
        return bytes
    }

    override suspend fun delete(id: String) {
        client.request("/assets/${assetUuid(id)}", HttpMethod.Delete, scope).bodyAsText()
    }

    override suspend fun branding(): Asset? = decodeBrandingLogo(client.get("/branding", scope).bodyAsText())

    override suspend fun logoContent(): ByteArray? = try {
        client.get("/branding/logo", scope).body<ByteArray>().takeIf { it.isNotEmpty() }
    } catch (e: SchoolApiHttpException) {
        if (e.statusCode == 404) null else throw e
    }

    override suspend fun setLogo(assetId: String): Asset? {
        val body = setLogoBody(assetId)
        return decodeBrandingLogo(client.request("/branding/logo", HttpMethod.Put, scope) {
            contentType(ContentType.Application.Json); setBody(body.toString())
        }.bodyAsText())
    }

    override suspend fun removeLogo() {
        client.request("/branding/logo", HttpMethod.Delete, scope).bodyAsText()
    }
}

/** Unauthenticated school logo for the sign-in screen: GET /{schoolSlug}/api/v1/auth/branding/logo. */
class PublicBrandingApi(private val client: HttpClient) {
    suspend fun logo(schoolSlug: String): ByteArray? {
        require(Regex("[a-z0-9-]{3,63}").matches(schoolSlug)) { "Invalid school identifier" }
        val response: HttpResponse = client.get("${SchoolApiConfig.BASE_URL}/$schoolSlug/api/v1/auth/branding/logo") { expectSuccess = false }
        if (!response.status.isSuccess()) return null
        return response.body<ByteArray>().takeIf { it.isNotEmpty() && it.size <= 2 * 1024 * 1024 }
    }
}
