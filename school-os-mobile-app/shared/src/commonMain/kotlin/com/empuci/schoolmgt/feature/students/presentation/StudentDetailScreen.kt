package com.empuci.schoolmgt.feature.students.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.finance.data.FinanceApi
import com.empuci.schoolmgt.feature.finance.data.StudentInvoice
import com.empuci.schoolmgt.feature.students.data.model.StudentDto
import org.koin.compose.koinInject

private fun pretty(value: String?): String? = value?.lowercase()?.replaceFirstChar { it.uppercase() }

/** Shows the directory snapshot while the authorized detail request refreshes it. */
@Composable
fun StudentDetailScreen(
    student: StudentDto,
    onBack: () -> Unit,
    onEdit: (() -> Unit)? = null,
    loading: Boolean = false, error: String? = null, onRefresh: () -> Unit = {},
    onMovement: (() -> Unit)? = null,
    photoBytes: ByteArray? = null,
    photoBusy: Boolean = false,
    photoNotice: String? = null,
    onUploadPhoto: ((fileName: String, bytes: ByteArray) -> Unit)? = null,
    onRemovePhoto: (() -> Unit)? = null,
    cardStatus: com.empuci.schoolmgt.feature.gate.data.StudentIdCardStatusDto? = null,
    issuedCard: com.empuci.schoolmgt.feature.gate.data.StudentIdCardIssueDto? = null,
    cardPhotoBytes: ByteArray? = null,
    cardAssetBytes: Map<String, ByteArray> = emptyMap(),
    cardBusy: Boolean = false,
    cardNotice: String? = null,
    cardError: String? = null,
    onLoadCard: () -> Unit = {},
    onIssueCard: () -> Unit = {},
    onViewCard: () -> Unit = {},
    onRevokeCard: () -> Unit = {},
    onClearCardFeedback: () -> Unit = {},
) {
    val pickPhoto = if (onUploadPhoto != null) rememberPhotoPicker { name, bytes -> onUploadPhoto(name, bytes) } else null
    val photo = remember(photoBytes) { photoBytes?.let { decodeImageBitmap(it) } }
    val cardExporter = rememberIdCardExporter()
    var cardExportMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(student.id) { onLoadCard() }
    SchoolOSScreen("Student profile", onBack, subtitle = student.admissionNumber?.let { "Admission $it" },
        actions = { if (onEdit != null) SchoolOSIconAction(onClick = onEdit, description = "Edit profile", icon = Icons.Filled.Edit) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(SchoolOSSpace.screen),
            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.lg)
        ) {
            if (loading || photoBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
            error?.let { SchoolOSErrorBanner(it) }
            photoNotice?.let { AssistChip(onClick = {}, label = { Text(it) }) }

            SchoolOSProfileHeader(
                name = student.displayName,
                subtitle = student.admissionNumber?.let { "Admission $it" },
                tags = listOfNotNull(pretty(student.enrollmentStatus), pretty(student.gender)),
                photoBitmap = photo
            ) {
                if (pickPhoto != null || onRemovePhoto != null) {
                    Spacer(Modifier.height(SchoolOSSpace.md))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (pickPhoto != null) SchoolOSOutlinedButton(onClick = pickPhoto, enabled = !photoBusy) { Text(if (photoBytes == null) "Upload photo" else "Change photo") }
                        if (onRemovePhoto != null && photoBytes != null) SchoolOSOutlinedButton(onClick = onRemovePhoto, enabled = !photoBusy) { Text("Remove photo") }
                    }
                    Spacer(Modifier.height(SchoolOSSpace.xs))
                    Text("Profile photo is used across SchoolOS, including the student ID card.", style = MaterialTheme.typography.bodySmall, color = LocalContentColor.current.copy(alpha = 0.85f))
                }
            }

            SchoolOSSectionHeading("Student ID card", "Issue, view, download or print this student's card")
            cardStatus?.let { st ->
                Text(if (st.active) "Active card · version ${st.cardVersion ?: "-"}" else "No active card",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            if (cardBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
            cardNotice?.let { AssistChip(onClick = onClearCardFeedback, label = { Text(it) }) }
            cardError?.let { SchoolOSErrorBanner(it) }
            cardExportMessage?.let { AssistChip(onClick = { cardExportMessage = null }, label = { Text(it) }) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SchoolOSButton(if (cardStatus?.active == true) "Replace" else "Issue", onClick = onIssueCard, enabled = !cardBusy)
                SchoolOSOutlinedButton(onClick = onViewCard, enabled = !cardBusy && cardStatus?.active == true) { Text("View") }
                SchoolOSOutlinedButton(onClick = onRevokeCard, enabled = !cardBusy && cardStatus?.active == true) { Text("Revoke") }
            }
            issuedCard?.let { card ->
                com.empuci.schoolmgt.feature.gate.presentation.StudentIdCardPreview(
                    card = card,
                    photoBytes = cardPhotoBytes ?: photoBytes,
                    assetBytes = cardAssetBytes
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SchoolOSButton("Download", enabled = !cardBusy, onClick = {
                        cardExportMessage = runCatching { cardExporter.save(card, cardPhotoBytes ?: photoBytes, cardAssetBytes) }
                            .getOrElse { it.message ?: "Could not download ID card" }
                    })
                    SchoolOSOutlinedButton(enabled = !cardBusy, onClick = {
                        runCatching { cardExporter.print(card, cardPhotoBytes ?: photoBytes, cardAssetBytes) }
                            .onFailure { cardExportMessage = it.message ?: "Could not print ID card" }
                    }) { Text("Print") }
                }
            }

            if (onMovement != null || onEdit != null) SchoolOSActionRow {
                if (onMovement != null) SchoolOSOutlinedButton(onClick = onMovement, modifier = Modifier.weight(1f)) { Text("Enrollment history") }
                if (onEdit != null) SchoolOSButton(onClick = onEdit, modifier = Modifier.weight(1f)) { Text("Edit profile") }
            }
            SchoolOSInfoCard("Personal details", listOf(
                "First name" to student.firstName, "Other names" to student.otherNames, "Last name" to student.lastName,
                "Gender" to pretty(student.gender), "Date of birth" to student.dateOfBirth))
            SchoolOSInfoCard("Enrollment", listOf(
                "Admission number" to student.admissionNumber, "Status" to pretty(student.enrollmentStatus),
                "Admission date" to student.admissionDate))

            val financeApi: FinanceApi = koinInject()
            var bills by remember(student.id) { mutableStateOf<List<StudentInvoice>?>(null) }
            var billsLoading by remember(student.id) { mutableStateOf(false) }
            var billsError by remember(student.id) { mutableStateOf<String?>(null) }
            val billScope = rememberCoroutineScope()
            fun loadBills() {
                val id = student.id ?: return
                if (billsLoading) return
                billsLoading = true; billsError = null
                billScope.launch {
                    try { bills = financeApi.bills(id) }
                    catch (e: Exception) { billsError = e.message ?: "Unable to load bills" }
                    finally { billsLoading = false }
                }
            }
            SchoolOSSectionHeading("Finance", "Student bills and balances")
            if (billsLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
            billsError?.let { SchoolOSErrorBanner(it) }
            val loadedBills = bills
            if (loadedBills == null) {
                SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = ::loadBills, enabled = !billsLoading && student.id != null) { Text("Load bills") } }
            } else if (loadedBills.isEmpty()) {
                Text("No bills found for this student.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                loadedBills.forEach { bill ->
                    SchoolOSListRow(
                        bill.name,
                        "${bill.category ?: "Fee"} - Total ${bill.total?.display() ?: "-"} - Paid ${bill.paid?.display() ?: "-"}\nBalance ${bill.balance?.display() ?: "-"}",
                        trailing = { SchoolOSStatusPill(bill.status.replace('_', ' ')) }
                    )
                }
                SchoolOSCenteredAction { SchoolOSTextButton(::loadBills, enabled = !billsLoading) { Text("Refresh bills") } }
            }

            SchoolOSCenteredAction { SchoolOSTextButton(onRefresh, enabled = !loading) { Text("Refresh profile") } }
            Text("Profile changes are checked by the server against the selected campus and your permissions.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

