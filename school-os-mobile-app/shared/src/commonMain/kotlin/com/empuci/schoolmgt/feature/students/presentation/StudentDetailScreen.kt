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
import androidx.compose.runtime.collectAsState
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
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.feature.gate.data.GateApi
import com.empuci.schoolmgt.feature.gate.data.StudentPickupRequirementDto
import com.empuci.schoolmgt.feature.gate.data.StudentPickupRequirementRequest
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
    onArchive: (() -> Unit)? = null,
    onRestore: (() -> Unit)? = null,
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
            if (onArchive != null || onRestore != null) SchoolOSActionRow {
                if (onArchive != null) SchoolOSOutlinedButton(onClick = onArchive, modifier = Modifier.weight(1f)) { Text("Archive student") }
                if (onRestore != null) SchoolOSOutlinedButton(onClick = onRestore, modifier = Modifier.weight(1f)) { Text("Restore student") }
            }
            SchoolOSInfoCard("Personal details", listOf(
                "First name" to student.firstName, "Other names" to student.otherNames, "Last name" to student.lastName,
                "Gender" to pretty(student.gender), "Date of birth" to student.dateOfBirth))
            SchoolOSInfoCard("Enrollment", listOf(
                "Admission number" to student.admissionNumber, "Status" to pretty(student.enrollmentStatus),
                "Admission date" to student.admissionDate))

            StudentPickupRequirementPanel(student.id)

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

            // Lazy Attendance History (Gap 7 residual)
            val apiClient: com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient = koinInject()
            val attendanceApi = remember(apiClient) { com.empuci.schoolmgt.feature.attendance.data.AttendanceInsightsApi(apiClient) }
            var attendance by remember(student.id) { mutableStateOf<com.empuci.schoolmgt.feature.attendance.data.AttendanceStudentHistory?>(null) }
            var attLoading by remember(student.id) { mutableStateOf(false) }
            var attError by remember(student.id) { mutableStateOf<String?>(null) }
            fun loadAttendance() {
                val id = student.id ?: return
                if (attLoading) return
                attLoading = true; attError = null
                billScope.launch {
                    try { attendance = attendanceApi.studentHistory(id, null, null) }
                    catch (e: Exception) { attError = e.message ?: "Unable to load attendance" }
                    finally { attLoading = false }
                }
            }
            SchoolOSSectionHeading("Attendance", "Summary and recent attendance records")
            if (attLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
            attError?.let { SchoolOSErrorBanner(it) }
            val loadedAtt = attendance
            if (loadedAtt == null) {
                SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = ::loadAttendance, enabled = !attLoading && student.id != null) { Text("Load attendance") } }
            } else {
                SchoolOSInfoCard("Attendance totals", listOf(
                    "Present" to loadedAtt.present.toString(),
                    "Absent" to loadedAtt.absent.toString(),
                    "Late" to loadedAtt.late.toString(),
                    "Excused" to loadedAtt.excused.toString()
                ))
                loadedAtt.records.take(10).forEach { rec ->
                    SchoolOSListRow(
                        rec.date,
                        rec.subjectName ?: "Daily register",
                        trailing = { SchoolOSStatusPill(rec.status.replace('_', ' ')) }
                    )
                }
                if (loadedAtt.records.isEmpty()) {
                    Text("No attendance records found.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                SchoolOSCenteredAction { SchoolOSTextButton(::loadAttendance, enabled = !attLoading) { Text("Refresh attendance") } }
            }

            // Lazy Gate & Pickup Activity (Gap 7 residual)
            val gateApi: com.empuci.schoolmgt.feature.gate.data.GateApi = koinInject()
            var gateRows by remember(student.id) { mutableStateOf<List<com.empuci.schoolmgt.feature.gate.data.GateActivityDto>?>(null) }
            var gateLoading by remember(student.id) { mutableStateOf(false) }
            var gateError by remember(student.id) { mutableStateOf<String?>(null) }
            fun loadGate() {
                val query = student.admissionNumber?.takeIf { it.isNotBlank() } ?: student.displayName
                if (gateLoading) return
                gateLoading = true; gateError = null
                billScope.launch {
                    try { gateRows = gateApi.activity(page = 0, size = 10, search = query).content }
                    catch (e: Exception) { gateError = e.message ?: "Unable to load gate activity" }
                    finally { gateLoading = false }
                }
            }
            SchoolOSSectionHeading("Gate & safety", "Recent campus arrival and departure activity")
            if (gateLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
            gateError?.let { SchoolOSErrorBanner(it) }
            val loadedGate = gateRows
            if (loadedGate == null) {
                SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = ::loadGate, enabled = !gateLoading && student.id != null) { Text("Load gate activity") } }
            } else if (loadedGate.isEmpty()) {
                Text("No gate activity recorded yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                loadedGate.forEach { ev ->
                    SchoolOSListRow(
                        ev.eventType?.replace('_', ' ') ?: "Gate event",
                        listOfNotNull((ev.eventTime ?: ev.recordedAt)?.take(16)?.replace('T', ' '), ev.method, ev.classification).joinToString(" · "),
                        trailing = { SchoolOSStatusPill(ev.eventType?.replace('_', ' ') ?: "Logged") }
                    )
                }
                SchoolOSCenteredAction { SchoolOSTextButton(::loadGate, enabled = !gateLoading) { Text("Refresh gate activity") } }
            }

            // Lazy Academics / Report Card Quick Preview
            val academicRepo: com.empuci.schoolmgt.feature.academics.domain.AcademicRepository = koinInject()
            val rcExtApi = remember(apiClient) { com.empuci.schoolmgt.feature.reportcards.ReportCardExtensionsApi(apiClient) }
            var rcSessions by remember(student.id) { mutableStateOf<List<com.empuci.schoolmgt.feature.academics.data.AcademicSessionDto>?>(null) }
            var rcTerms by remember(student.id) { mutableStateOf<List<com.empuci.schoolmgt.feature.academics.data.TermDto>>(emptyList()) }
            var rcSessionId by remember(student.id) { mutableStateOf("") }
            var rcTermId by remember(student.id) { mutableStateOf("") }
            var rcPreview by remember(student.id) { mutableStateOf<kotlinx.serialization.json.JsonObject?>(null) }
            var rcLoading by remember(student.id) { mutableStateOf(false) }
            var rcError by remember(student.id) { mutableStateOf<String?>(null) }
            fun loadRcSessions() {
                if (rcLoading) return
                rcLoading = true; rcError = null
                billScope.launch {
                    try {
                        val list = academicRepo.sessions(com.empuci.schoolmgt.core.network.SchoolRequestScope.ACTIVE_BRANCH)
                        rcSessions = list
                        val current = list.firstOrNull { it.isCurrent == true } ?: list.firstOrNull()
                        val sid = current?.id.orEmpty()
                        rcSessionId = sid
                        if (sid.isNotBlank()) {
                            val terms = academicRepo.terms(sid, com.empuci.schoolmgt.core.network.SchoolRequestScope.ACTIVE_BRANCH)
                            rcTerms = terms
                            rcTermId = (terms.firstOrNull { it.status == "ACTIVE" } ?: terms.firstOrNull())?.id.orEmpty()
                        }
                    } catch (e: Exception) {
                        rcError = e.message ?: "Unable to load academic calendar"
                    } finally { rcLoading = false }
                }
            }
            fun loadRcPreview() {
                val sid = student.id ?: return
                if (rcTermId.isBlank() || rcLoading) return
                rcLoading = true; rcError = null; rcPreview = null
                billScope.launch {
                    try {
                        val access = rcExtApi.checkStudentAccess(sid, rcTermId)
                        if (!access.allowed) {
                            rcError = access.message ?: access.reason ?: "Fee clearance required to view this report card."
                        } else {
                            rcPreview = rcExtApi.renderData(sid, rcTermId)
                        }
                    } catch (e: com.empuci.schoolmgt.core.network.SchoolApiHttpException) {
                        rcError = if (e.code == "REPORT_CARD_FEE_RESTRICTED") {
                            e.message ?: "Fee clearance required to view this report card."
                        } else e.message ?: "Unable to load report card preview"
                    } catch (e: Exception) {
                        rcError = e.message ?: "Unable to load report card preview"
                    } finally { rcLoading = false }
                }
            }
            SchoolOSSectionHeading("Report card preview", "Check fee clearance and preview term results")
            if (rcLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
            rcError?.let { SchoolOSErrorBanner(it) }
            val loadedSessions = rcSessions
            if (loadedSessions == null) {
                SchoolOSCenteredAction {
                    SchoolOSOutlinedButton(onClick = ::loadRcSessions, enabled = !rcLoading && student.id != null) {
                        Text("Load report card options")
                    }
                }
            } else {
                SchoolOSDropdownField(
                    "Session",
                    loadedSessions.firstOrNull { it.id == rcSessionId }?.name ?: "Choose session",
                    loadedSessions.mapNotNull { s -> s.id?.let { it to (s.name ?: it) } },
                    { newSid ->
                        rcSessionId = newSid; rcTermId = ""; rcPreview = null; rcError = null
                        billScope.launch {
                            rcLoading = true
                            try {
                                val terms = academicRepo.terms(newSid, com.empuci.schoolmgt.core.network.SchoolRequestScope.ACTIVE_BRANCH)
                                rcTerms = terms
                                rcTermId = (terms.firstOrNull { it.status == "ACTIVE" } ?: terms.firstOrNull())?.id.orEmpty()
                            } catch (e: Exception) {
                                rcError = e.message ?: "Unable to load terms"
                            } finally { rcLoading = false }
                        }
                    },
                    enabled = !rcLoading
                )
                SchoolOSDropdownField(
                    "Term",
                    rcTerms.firstOrNull { it.id == rcTermId }?.name ?: "Choose term",
                    rcTerms.mapNotNull { t -> t.id?.let { it to (t.name ?: it) } },
                    { rcTermId = it; rcPreview = null; rcError = null },
                    enabled = !rcLoading && rcTerms.isNotEmpty()
                )
                SchoolOSCenteredAction {
                    SchoolOSOutlinedButton(onClick = ::loadRcPreview, enabled = !rcLoading && rcTermId.isNotBlank() && student.id != null) {
                        Text("Preview report card")
                    }
                }
                rcPreview?.let { render ->
                    com.empuci.schoolmgt.feature.reportcards.StructuredReportPreviewCard(render = render, onClose = { rcPreview = null })
                }
            }

            SchoolOSCenteredAction { SchoolOSTextButton(onRefresh, enabled = !loading) { Text("Refresh profile") } }
            Text("Profile changes are checked by the server against the selected campus and your permissions.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StudentPickupRequirementPanel(studentId: String?) {
    if (studentId.isNullOrBlank()) return
    val sessionManager: SessionManager = koinInject()
    val sessionState by sessionManager.state.collectAsState()
    val activeBranchId by sessionManager.activeBranchId.collectAsState()
    val session = (sessionState as? SessionState.SignedIn)?.session
    if (session == null || !PermissionEvaluator.hasPermissionForMenu(
            session, activeBranchId, "GATE_STUDENT_DISMISSAL_MANAGE"
        )) return

    val api: GateApi = koinInject()
    val scope = rememberCoroutineScope()
    var requirement by remember(studentId) { mutableStateOf<StudentPickupRequirementDto?>(null) }
    var desired by remember(studentId) { mutableStateOf(false) }
    var reason by remember(studentId) { mutableStateOf("") }
    var loading by remember(studentId) { mutableStateOf(false) }
    var busy by remember(studentId) { mutableStateOf(false) }
    var error by remember(studentId) { mutableStateOf<String?>(null) }
    var notice by remember(studentId) { mutableStateOf<String?>(null) }

    LaunchedEffect(studentId) {
        loading = true
        error = null
        try {
            val current = api.studentPickupRequirement(studentId)
            requirement = current
            desired = current.required
            reason = current.reason.orEmpty()
        } catch (e: Exception) {
            error = e.message ?: "Could not load the student's pickup requirement."
        } finally {
            loading = false
        }
    }

    SchoolOSSectionHeading("Pickup verification", "School requirement for this student")
    SchoolOSCard {
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        requirement?.let { current ->
            if (current.policyEvaluationAvailable) {
                SchoolOSKeyValueRow(
                    "Effective pickup setting",
                    if (current.effectivePickupRequired) "Verification required" else "No pickup requirement",
                )
                if (current.ordinaryReleaseBlocked) {
                    Text(
                        current.policyExplanation.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            } else {
                Text(
                    current.policyExplanation ?: "The effective policy could not be evaluated.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Require verified adult pickup")
                Switch(checked = desired, onCheckedChange = { desired = it }, enabled = !busy)
            }
            SchoolOSTextField(reason, { reason = it }, "Reason for change")
            SchoolOSButton(
                if (desired == current.required) "No change" else "Save pickup setting",
                enabled = !busy && desired != current.required && reason.isNotBlank(),
                onClick = {
                    busy = true
                    error = null
                    notice = null
                    scope.launch {
                        try {
                            api.updateStudentPickupRequirement(
                                studentId,
                                StudentPickupRequirementRequest(desired, reason.trim()),
                            )
                            val updated = api.studentPickupRequirement(studentId)
                            requirement = updated
                            desired = updated.required
                            reason = updated.reason.orEmpty()
                            notice = "Pickup setting saved."
                        } catch (e: Exception) {
                            error = e.message ?: "Could not save the pickup setting."
                        } finally {
                            busy = false
                        }
                    }
                },
            )
        }
        error?.let { SchoolOSErrorBanner(it) }
        notice?.let { AssistChip(onClick = { notice = null }, label = { Text(it) }) }
    }
}

