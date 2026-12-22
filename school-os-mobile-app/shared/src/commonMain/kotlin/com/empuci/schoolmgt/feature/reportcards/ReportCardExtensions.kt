package com.empuci.schoolmgt.feature.reportcards

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*

@Serializable
internal data class ReportCardFeePolicyDto(
    val organizationId: String? = null,
    val allowPartPaymentAccess: Boolean = true,
    val allowOwingSchoolFees: Boolean = true,
    val allowOwingOtherFees: Boolean = true,
    val configured: Boolean = false,
    val updatedAt: String? = null
)

@Serializable
internal data class ReportCardFeePolicyUpdateRequest(
    val allowPartPaymentAccess: Boolean,
    val allowOwingSchoolFees: Boolean,
    val allowOwingOtherFees: Boolean
)

@Serializable
internal data class ReportCardAccessDecisionDto(
    val allowed: Boolean = true,
    val restricted: Boolean = false,
    val reason: String? = null,
    val message: String? = null,
    val code: String? = null
)

@Serializable
internal data class ReportCardSignatorySettingsDto(
    val branchId: String? = null,
    val headTeacherUserId: String? = null,
    val headTeacherName: String? = null,
    val title: String? = null,
    val signatureMode: String? = null,
    val signatureAssetId: String? = null,
    val configurationVersion: Long = 0,
    val locked: Boolean = false,
    val teacherSignatureMode: String? = null,
    val teacherSignatureAssetId: String? = null,
    val teacherConfigurationVersion: Long = 0,
    val schoolStampAssetId: String? = null,
    val canManageTeacherSignature: Boolean = false,
    val canManageHeadTeacherSignature: Boolean = false
)

internal class ReportCardExtensionsApi(private val client: AuthenticatedSchoolApiClient) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val uuidRegex = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
    private fun uuid(value: String): String = value.also { require(uuidRegex.matches(it)) { "Invalid identifier" } }

    // Fee clearance policy (V70-V71) ---------------------------------------

    suspend fun getFeePolicy(): ReportCardFeePolicyDto =
        json.decodeFromString(client.get("/report-card/access-policy", SchoolRequestScope.ORGANIZATION).bodyAsText())

    suspend fun updateFeePolicy(req: ReportCardFeePolicyUpdateRequest): ReportCardFeePolicyDto =
        json.decodeFromString(
            client.request("/report-card/access-policy", HttpMethod.Put, SchoolRequestScope.ORGANIZATION) {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(req))
            }.bodyAsText()
        )

    suspend fun checkStudentAccess(studentId: String, termId: String): ReportCardAccessDecisionDto {
        val raw = client.get(
            "/report-card/results/student/${uuid(studentId)}/term/${uuid(termId)}/access",
            SchoolRequestScope.ACTIVE_BRANCH
        ).bodyAsText()
        val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return ReportCardAccessDecisionDto()
        val allowed = obj["allowed"]?.jsonPrimitive?.booleanOrNull
            ?: obj["canView"]?.jsonPrimitive?.booleanOrNull
            ?: (obj["restricted"]?.jsonPrimitive?.booleanOrNull != true)
        return ReportCardAccessDecisionDto(
            allowed = allowed,
            restricted = !allowed || obj["restricted"]?.jsonPrimitive?.booleanOrNull == true,
            reason = obj["reason"]?.jsonPrimitive?.contentOrNull,
            message = obj["message"]?.jsonPrimitive?.contentOrNull,
            code = obj["code"]?.jsonPrimitive?.contentOrNull
        )
    }

    // Signatories & stamp (V66) --------------------------------------------

    suspend fun mySignatorySettings(): ReportCardSignatorySettingsDto =
        json.decodeFromString(client.get("/report-card/signatories/me", SchoolRequestScope.ORGANIZATION).bodyAsText())

    suspend fun branchSignatorySettings(branchId: String): ReportCardSignatorySettingsDto =
        json.decodeFromString(
            client.get("/report-card/signatories/branch/${uuid(branchId)}", SchoolRequestScope.ACTIVE_BRANCH).bodyAsText()
        )

    suspend fun uploadTeacherSignature(fileName: String, bytes: ByteArray) {
        uploadImage("/report-card/signatories/me/teacher-signature/upload", SchoolRequestScope.ORGANIZATION, fileName, bytes)
    }

    suspend fun uploadHeadTeacherSignature(branchId: String, fileName: String, bytes: ByteArray) {
        uploadImage("/report-card/signatories/branch/${uuid(branchId)}/signature/upload", SchoolRequestScope.ACTIVE_BRANCH, fileName, bytes)
    }

    suspend fun uploadSchoolStamp(fileName: String, bytes: ByteArray) {
        uploadImage("/report-card/signatories/stamp/upload", SchoolRequestScope.ORGANIZATION, fileName, bytes)
    }

    suspend fun setBranchLocked(branchId: String, locked: Boolean): ReportCardSignatorySettingsDto =
        json.decodeFromString(
            client.request(
                "/report-card/signatories/branch/${uuid(branchId)}/${if (locked) "lock" else "unlock"}",
                HttpMethod.Post,
                SchoolRequestScope.ACTIVE_BRANCH
            ).bodyAsText()
        )

    suspend fun signatoryAsset(studentId: String, termId: String, assetId: String): ByteArray? = try {
        client.request(
            "/report-card/signatories/students/${uuid(studentId)}/terms/${uuid(termId)}/assets/${uuid(assetId)}",
            HttpMethod.Get,
            SchoolRequestScope.ACTIVE_BRANCH
        ) {
            headers[HttpHeaders.Accept] = "image/png, image/jpeg, image/webp, */*"
        }.readRawBytes().takeIf { it.isNotEmpty() }
    } catch (_: Exception) {
        null
    }

    // Structured render preview --------------------------------------------

    suspend fun renderData(studentId: String, termId: String): JsonObject =
        json.parseToJsonElement(
            client.get("/report-card/render/students/${uuid(studentId)}/terms/${uuid(termId)}", SchoolRequestScope.ACTIVE_BRANCH).bodyAsText()
        ).jsonObject

    private suspend fun uploadImage(path: String, scope: SchoolRequestScope, fileName: String, bytes: ByteArray) {
        require(bytes.isNotEmpty() && bytes.size <= 5 * 1024 * 1024) { "Choose an image smaller than 5 MB." }
        val safeName = fileName.substringAfterLast('/').substringAfterLast('\\').ifBlank { "signature.png" }
        client.request(path, HttpMethod.Post, scope) {
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append(
                            "file",
                            bytes,
                            Headers.build {
                                append(HttpHeaders.ContentDisposition, "filename=\"$safeName\"")
                                append(HttpHeaders.ContentType, "application/octet-stream")
                            }
                        )
                    }
                )
            )
        }
    }
}

@Composable
internal fun ReportCardFeePolicyCard(
    api: ReportCardExtensionsApi,
    canEdit: Boolean
) {
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var policy by remember { mutableStateOf<ReportCardFeePolicyDto?>(null) }
    var partPayment by remember { mutableStateOf(true) }
    var owingSchool by remember { mutableStateOf(true) }
    var owingOther by remember { mutableStateOf(true) }

    fun load() {
        busy = true; error = null; notice = null
        scope.launch {
            try {
                val p = api.getFeePolicy()
                policy = p
                partPayment = p.allowPartPaymentAccess
                owingSchool = p.allowOwingSchoolFees
                owingOther = p.allowOwingOtherFees
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "Unable to load fee clearance policy." }
            finally { busy = false }
        }
    }

    SchoolOSCard {
        Column(Modifier.padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Fee clearance policy", style = MaterialTheme.typography.titleMedium)
                    Text("Control when parents can view published report cards.", style = MaterialTheme.typography.bodySmall)
                }
                SchoolOSTextButton(onClick = { open = !open; if (open && policy == null) load() }) {
                    Text(if (open) "Hide" else "Open")
                }
            }
            if (open) {
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { SchoolOSErrorBanner(it) }
                notice?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Allow part-payment access", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(partPayment, { partPayment = it }, enabled = canEdit && !busy)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Allow owing school fees", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(owingSchool, { owingSchool = it }, enabled = canEdit && !busy)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Allow owing other fees", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(owingOther, { owingOther = it }, enabled = canEdit && !busy)
                }
                if (canEdit) {
                    SchoolOSButton(
                        label = "Save policy",
                        enabled = !busy,
                        onClick = {
                            busy = true; error = null; notice = null
                            scope.launch {
                                try {
                                    policy = api.updateFeePolicy(
                                        ReportCardFeePolicyUpdateRequest(partPayment, owingSchool, owingOther)
                                    )
                                    notice = "Fee clearance policy saved."
                                } catch (e: CancellationException) { throw e }
                                catch (e: Exception) { error = e.message ?: "Could not save policy." }
                                finally { busy = false }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun ReportCardSignatoriesCard(
    api: ReportCardExtensionsApi,
    branchId: String?,
    canManageBranch: Boolean,
    canManageStamp: Boolean
) {
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var mine by remember { mutableStateOf<ReportCardSignatorySettingsDto?>(null) }
    var branchSettings by remember { mutableStateOf<ReportCardSignatorySettingsDto?>(null) }

    fun load() {
        busy = true; error = null; notice = null
        scope.launch {
            try {
                mine = api.mySignatorySettings()
                if (branchId != null) {
                    branchSettings = runCatching { api.branchSignatorySettings(branchId) }.getOrNull()
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "Unable to load signatories." }
            finally { busy = false }
        }
    }

    val pickTeacherSig = rememberPhotoPicker { name, bytes ->
        busy = true; error = null; notice = null
        scope.launch {
            try { api.uploadTeacherSignature(name, bytes); notice = "Teacher signature uploaded."; load() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "Upload failed."; busy = false }
        }
    }
    val pickHeadSig = rememberPhotoPicker { name, bytes ->
        val b = branchId ?: return@rememberPhotoPicker
        busy = true; error = null; notice = null
        scope.launch {
            try { api.uploadHeadTeacherSignature(b, name, bytes); notice = "Head teacher signature uploaded."; load() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "Upload failed."; busy = false }
        }
    }
    val pickStamp = rememberPhotoPicker { name, bytes ->
        busy = true; error = null; notice = null
        scope.launch {
            try { api.uploadSchoolStamp(name, bytes); notice = "School stamp uploaded."; load() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "Upload failed."; busy = false }
        }
    }

    SchoolOSCard {
        Column(Modifier.padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Signatories & stamp", style = MaterialTheme.typography.titleMedium)
                    Text("Manage teacher signature, head teacher signature, lock state, and school stamp.", style = MaterialTheme.typography.bodySmall)
                }
                SchoolOSTextButton(onClick = { open = !open; if (open && mine == null) load() }) {
                    Text(if (open) "Hide" else "Open")
                }
            }
            if (open) {
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { SchoolOSErrorBanner(it) }
                notice?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
                mine?.let { m ->
                    Text("My signature: ${if (m.teacherSignatureAssetId != null) "Uploaded" else "Not uploaded"}", style = MaterialTheme.typography.bodySmall)
                    SchoolOSOutlinedButton(onClick = pickTeacherSig, enabled = !busy) { Text("Upload my signature") }
                }
                branchSettings?.let { bs ->
                    HorizontalDivider()
                    SchoolOSKeyValueRow("Head teacher", bs.headTeacherName ?: "Not assigned")
                    SchoolOSKeyValueRow("Status", if (bs.locked) "Locked" else "Unlocked")
                    SchoolOSKeyValueRow("Signature", if (bs.signatureAssetId != null) "Uploaded" else "Not uploaded")
                    if (canManageBranch && branchId != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                            SchoolOSOutlinedButton(onClick = pickHeadSig, enabled = !busy && !bs.locked) { Text("Upload head signature") }
                            SchoolOSOutlinedButton(
                                onClick = {
                                    busy = true; error = null; notice = null
                                    scope.launch {
                                        try {
                                            branchSettings = api.setBranchLocked(branchId, !bs.locked)
                                            notice = if (!bs.locked) "Signatory locked." else "Signatory unlocked."
                                        } catch (e: CancellationException) { throw e }
                                        catch (e: Exception) { error = e.message ?: "Failed to update lock." }
                                        finally { busy = false }
                                    }
                                },
                                enabled = !busy
                            ) { Text(if (bs.locked) "Unlock" else "Lock") }
                        }
                    }
                }
                if (canManageStamp) {
                    HorizontalDivider()
                    Text("School stamp: ${if (mine?.schoolStampAssetId != null) "Uploaded" else "Not uploaded"}", style = MaterialTheme.typography.bodySmall)
                    SchoolOSOutlinedButton(onClick = pickStamp, enabled = !busy) { Text("Upload school stamp") }
                }
            }
        }
    }
}

@Composable
internal fun StructuredReportPreviewCard(render: JsonObject, onClose: () -> Unit) {
    val student = render["student"]?.let { it as? JsonObject }
    val term = render["term"]?.let { it as? JsonObject }
    val school = render["school"]?.let { it as? JsonObject } ?: render["organization"]?.let { it as? JsonObject }
    val summary = render["summary"]?.let { it as? JsonObject }
    val subjects = (render["subjects"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    fun JsonObject?.str(k: String): String? = (this?.get(k) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    SchoolOSCard {
        Column(Modifier.padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Structured report preview", style = MaterialTheme.typography.titleMedium)
                SchoolOSTextButton(onClick = onClose) { Text("Close") }
            }
            school.str("name")?.let { SchoolOSKeyValueRow("School", it) }
            student.str("fullName")?.let { SchoolOSKeyValueRow("Student", it) }
                ?: student.str("name")?.let { SchoolOSKeyValueRow("Student", it) }
            term.str("name")?.let { SchoolOSKeyValueRow("Term", it) }
            summary.str("totalScore")?.let { SchoolOSKeyValueRow("Total", it) }
            summary.str("averageScore")?.let { SchoolOSKeyValueRow("Average", it) }
            summary.str("grade")?.let { SchoolOSKeyValueRow("Grade", it) }
            summary.str("position")?.let { SchoolOSKeyValueRow("Position", it) }
            if (subjects.isNotEmpty()) {
                HorizontalDivider()
                Text("Subjects (${subjects.size})", style = MaterialTheme.typography.titleSmall)
                subjects.forEach { subj ->
                    val name = subj.str("subjectName") ?: subj.str("name") ?: "Subject"
                    val score = listOfNotNull(subj.str("totalScore") ?: subj.str("total"), subj.str("grade")).joinToString(" · ")
                    SchoolOSKeyValueRow(name, score.ifBlank { "-" })
                }
            }
        }
    }
}
