package com.empuci.schoolmgt.feature.reportcards

import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.backhandler.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.network.*
import com.empuci.schoolmgt.core.security.*
import com.empuci.schoolmgt.feature.assessment.domain.AssessmentRepository
import com.empuci.schoolmgt.feature.academics.data.AcademicSessionDto
import com.empuci.schoolmgt.feature.academics.data.TermDto
import com.empuci.schoolmgt.feature.academicsetup.data.SchoolClassSectionDto
import com.empuci.schoolmgt.feature.students.data.model.StudentDto
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.koin.compose.koinInject

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun ReportCardsRoute(onBack: () -> Unit) {
    val client = koinInject<AuthenticatedSchoolApiClient>()
    val repository = koinInject<AssessmentRepository>()
    val manager = koinInject<SessionManager>()
    val branch by manager.activeBranchId.collectAsStateWithLifecycle()
    val identity by manager.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var sessions by remember { mutableStateOf<List<AcademicSessionDto>>(emptyList()) }
    var terms by remember { mutableStateOf<List<TermDto>>(emptyList()) }
    var sections by remember { mutableStateOf<List<SchoolClassSectionDto>>(emptyList()) }
    var students by remember { mutableStateOf<List<StudentDto>>(emptyList()) }
    var sessionId by remember { mutableStateOf<String?>(null) }
    var termId by remember { mutableStateOf<String?>(null) }
    var sectionId by remember { mutableStateOf<String?>(null) }
    var studentId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var html by remember { mutableStateOf<String?>(null) }
    var reportContext by remember { mutableStateOf("") }
    var fileName by remember { mutableStateOf("report_card.pdf") }
    var job by remember { mutableStateOf<Job?>(null) }
    var actionConfirm by remember { mutableStateOf<String?>(null) }
    var actionAcknowledged by remember { mutableStateOf(false) }
    var actionFeedback by remember { mutableStateOf<String?>(null) }
    var mutationUncertain by remember { mutableStateOf(false) }
    var reviewConfirm by remember { mutableStateOf(false) }
    var operation by remember { mutableStateOf<String?>(null) }
    var reportObj by remember { mutableStateOf<JsonObject?>(null) }
    var editing by remember { mutableStateOf<String?>(null) }
    val actions = remember(client) { ReportResultActions(client) }
    val templateActions = remember(client) { ReportCardTemplateActions(client) }
    val extApi = remember(client) { ReportCardExtensionsApi(client) }
    var structuredRender by remember { mutableStateOf<JsonObject?>(null) }
    var accessNotice by remember { mutableStateOf<String?>(null) }
    var revision by remember { mutableStateOf(0) }
    var templates by remember { mutableStateOf<List<ReportCardTemplateSummaryDto>>(emptyList()) }
    var assignments by remember { mutableStateOf<List<ReportCardAssignmentDto>>(emptyList()) }
    var templateBusy by remember { mutableStateOf(false) }
    var templateError by remember { mutableStateOf<String?>(null) }
    var templateMessage by remember { mutableStateOf<String?>(null) }
    var showTemplateSetup by remember { mutableStateOf(false) }
    var selectedTemplateId by remember { mutableStateOf<String?>(null) }
    var assignmentTemplateId by remember { mutableStateOf<String?>(null) }
    var assignmentScope by remember { mutableStateOf("ORGANIZATION") }
    val signedIn = (identity as? SessionState.SignedIn)?.session
    val permissions = signedIn?.let { PermissionEvaluator.visiblePermissionCodes(it, branch) }.orEmpty()
    val required = setOf("RESULT_VIEW", "ACADEMIC_SESSION_VIEW", "TERM_VIEW", "CLASS_SECTION_VIEW", "STUDENT_VIEW")
    val missing = required - permissions.toSet()
    val contextKey = "${signedIn?.schoolSlug}|${signedIn?.user?.id}|$branch"
    val tenantId = signedIn?.user?.organizationId
    SchoolOSNavigationDraftGuard(false, busy)
    BackHandler { if (!busy) { if (html != null) html = null else onBack() } }
    LaunchedEffect(contextKey) {
        actionConfirm = null; actionAcknowledged = false; actionFeedback = null
        mutationUncertain = false; reviewConfirm = false; operation = null
    }
    DisposableEffect(Unit) { onDispose { job?.cancel() } }
    LaunchedEffect(branch, signedIn?.user?.id, signedIn?.schoolSlug, revision) {
        job?.cancelAndJoin(); html = null; error = null
        sessions = emptyList(); sections = emptyList(); terms = emptyList(); students = emptyList()
        sessionId = null; termId = null; sectionId = null; studentId = null
        if (branch == null || missing.isNotEmpty()) { busy = false; return@LaunchedEffect }
        busy = true
        try {
            sessions = repository.sessions(SchoolRequestScope.ORGANIZATION)
            sections = repository.sections()
        } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Cannot load report-card selections." } finally { busy = false }
    }
    val selectedSession = sessions.firstOrNull { it.id == sessionId }
    val selectedTerm = terms.firstOrNull { it.id == termId }
    val selectedSection = sections.firstOrNull { it.id == sectionId }
    val canFinalize = canFinalizeSelection(selectedSession?.isCurrent, selectedTerm?.status)
    val canViewTemplates = "REPORT_CARD_TEMPLATE_VIEW" in permissions || "RESULT_VIEW" in permissions
    val canActivateTemplate = "REPORT_CARD_TEMPLATE_ACTIVATE" in permissions
    val canAssignTemplate = "REPORT_CARD_TEMPLATE_ASSIGN" in permissions
    fun loadTemplateSetup() {
        if (!canViewTemplates || branch == null) return
        templateBusy = true; templateError = null
        job = scope.launch {
            try {
                templates = templateActions.templates()
                assignments = templateActions.assignments()
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                templateError = e.message ?: "Cannot load report card templates."
            } finally { templateBusy = false }
        }
    }
    val selectionLabel = "${selectedSection?.className.orEmpty()} ${selectedSection?.name.orEmpty()} · ${selectedTerm?.name.orEmpty()}"

    if (reviewConfirm) AlertDialog(onDismissRequest = { reviewConfirm = false },
        title = { Text("Have you reviewed the server records?") },
        text = { Text("A previous request may already have completed. Check the generated reports or backend records first. Retrying generation may replace existing results; repeating finalization may repeat downstream work. Continue only after checking.") },
        confirmButton = { SchoolOSTextButton(onClick = { mutationUncertain = false; reviewConfirm = false; error = null }) { Text("I have checked the records") } },
        dismissButton = { SchoolOSTextButton(onClick = { reviewConfirm = false }) { Text("Keep blocked") } })
    if (actionConfirm != null) {
        val action = actionConfirm.orEmpty()
        AlertDialog(onDismissRequest = { if (!busy) actionConfirm = null },
            title = { Text(if (action == "generate") "Generate class results?" else "Finalize and notify parents?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(selectionLabel)
                    Text(if (action == "generate")
                        "This compiles results for the entire selected class and term, not only the selected student. The current backend can recalculate existing results and reset finalized results to draft. Its calculation issues have not been changed by this mobile patch."
                        else "This finalizes draft results for this class in the backend's current ACTIVE term. The backend may send parent notifications and email. Review every report before proceeding. The backend chooses its active term when it executes the request.")
                    Row {
                        Checkbox(checked = actionAcknowledged, onCheckedChange = { actionAcknowledged = it })
                        Text(if (action == "generate") "I understand the recalculation behavior and will review the results."
                            else "I have reviewed the class results and authorize finalization and parent notifications.")
                    }
                }
            },
            confirmButton = {
                SchoolOSTextButton(enabled = actionAcknowledged && !busy && !mutationUncertain, onClick = {
                    if (busy || mutationUncertain) return@SchoolOSTextButton
                    val section = sectionId ?: return@SchoolOSTextButton
                    val term = termId ?: return@SchoolOSTextButton
                    val session = sessionId ?: return@SchoolOSTextButton
                    val allowed = if (action == "generate") "RESULT_GENERATE" in permissions else "RESULT_PUBLISH" in permissions
                    if (!allowed) { error = "You do not have permission to do this."; actionConfirm = null; return@SchoolOSTextButton }
                    if (action != "generate" && !canFinalize) { error = "Finalization requires the current session and ACTIVE term."; actionConfirm = null; return@SchoolOSTextButton }
                    val requestContext = contextKey
                    actionConfirm = null; actionAcknowledged = false; actionFeedback = null; error = null
                    operation = action; busy = true
                    job = scope.launch {
                        var mutationStarted = false
                        try {
                            if (action == "generate") {
                                // Validate UUIDs before classifying any failure as an uncertain write.
                                generationPayload(section, term)
                                mutationStarted = true
                                actions.generate(section, term)
                            } else {
                                finalizationPayload(section)
                                val current = repository.sessions(SchoolRequestScope.ORGANIZATION).filter { it.isCurrent == true }
                                require(current.size == 1 && current.single().id == session) {
                                    "The current academic session changed. Reload the lists before finalizing."
                                }
                                val active = repository.terms(session, SchoolRequestScope.ORGANIZATION).filter { it.status == "ACTIVE" }
                                require(active.size == 1 && active.single().id == term) {
                                    "The active term changed or is ambiguous. Reload the lists before finalizing."
                                }
                                mutationStarted = true
                                actions.finalizeCurrentTerm(section)
                            }
                            if (requestContext == "${(manager.state.value as? SessionState.SignedIn)?.session?.schoolSlug}|${(manager.state.value as? SessionState.SignedIn)?.session?.user?.id}|${manager.activeBranchId.value}") {
                                actionFeedback = if (action == "generate")
                                    "Generation request completed for the class. Preview each student's report and verify the scores before finalizing. The endpoint does not return a generated-record count."
                                    else "Finalization request completed. Review report statuses. The backend returns no changed-record count and may have sent parent notifications."
                            }
                        } catch (e: CancellationException) { throw e } catch (e: Exception) {
                            if (requestContext == "${(manager.state.value as? SessionState.SignedIn)?.session?.schoolSlug}|${(manager.state.value as? SessionState.SignedIn)?.session?.user?.id}|${manager.activeBranchId.value}") {
                                error = e.message ?: "The result action could not be confirmed."
                                mutationUncertain = mutationStarted && (e !is SchoolApiHttpException || e.statusCode >= 500)
                            }
                        } finally { operation = null; busy = false }
                    }
                }) { Text(if (action == "generate") "Generate class results" else "Finalize and notify") }
            },
            dismissButton = { SchoolOSTextButton(enabled = !busy, onClick = { actionConfirm = null }) { Text("Cancel") } })
    }

    if (editing == "override") {
        val current = reportObj
        var total by remember { mutableStateOf(current.text("totalScore")) }
        var average by remember { mutableStateOf(current.text("averageScore")) }
        var position by remember { mutableStateOf(current.text("position")) }
        var teacher by remember { mutableStateOf(current.text("teacherRemark")) }
        var principal by remember { mutableStateOf(current.text("principalRemark")) }
        var reason by remember { mutableStateOf("") }
        val payload = runCatching {
            resultOverrideBody(total.toDoubleOrNull(), average.toDoubleOrNull(), position.toIntOrNull(), teacher, principal, reason)
        }.getOrNull()
        val positionOk = position.isBlank() || position.toIntOrNull() != null
        SchoolOSFormContainer("Correct result", { if (!busy) editing = null }, {
            val resultId = current.text("id")
            if (payload != null && resultId.isNotBlank() && !busy) {
                busy = true; error = null
                job = scope.launch {
                    try {
                        actions.overrideResult(resultId, payload)
                        editing = null; html = null
                        actionFeedback = "Result corrected. Open the preview again to see the updated figures."
                    } catch (e: CancellationException) { throw e } catch (e: Exception) {
                        error = e.message ?: "Could not correct the result."
                    } finally { busy = false }
                }
            }
        }, valid = payload != null && positionOk, changed = reason.isNotBlank(), busy = busy, error = error, saveLabel = "Save correction") {
            SchoolOSFormSection("Scores", description = "These replace the calculated figures for this student and term.") {
                SchoolOSTextField(total, { total = it }, "Total score *", keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                SchoolOSTextField(average, { average = it }, "Average score *", keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                SchoolOSTextField(position, { position = it }, "Position", keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
            }
            SchoolOSFormSection("Remarks") {
                SchoolOSTextField(teacher, { teacher = it }, "Teacher remark", singleLine = false, maxLines = 4)
                SchoolOSTextField(principal, { principal = it }, "Principal remark", singleLine = false, maxLines = 4)
            }
            SchoolOSFormSection("Reason", description = "Required. Kept with the correction for audit.") {
                SchoolOSTextField(reason, { reason = it }, "Why is this being corrected? *", singleLine = false, maxLines = 4)
            }
        }
    }
    if (editing == "status") {
        val current = reportObj
        val currentStatus = current.text("status")
        var status by remember { mutableStateOf(currentStatus.ifBlank { "DRAFT" }) }
        var acknowledged by remember { mutableStateOf(false) }
        AlertDialog(onDismissRequest = { if (!busy) editing = null },
            title = { Text("Change result status") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(current.text("studentName").ifBlank { "This student" } + " · currently " + currentStatus.ifBlank { "unknown" }.lowercase())
                    SchoolOSChoiceChips(listOf("DRAFT" to "Draft", "FINALIZED" to "Finalized"), status, { status = it; acknowledged = false }, enabled = !busy)
                    if (status == "FINALIZED") Row {
                        Checkbox(checked = acknowledged, onCheckedChange = { acknowledged = it })
                        Text("I have reviewed this report. Finalizing may notify the parents.")
                    }
                }
            },
            dismissButton = { SchoolOSTextButton(onClick = { editing = null }, enabled = !busy) { Text("Cancel") } },
            confirmButton = {
                SchoolOSButton(enabled = !busy && status != currentStatus && (status != "FINALIZED" || acknowledged), onClick = {
                    val resultId = current.text("id")
                    if (resultId.isNotBlank() && !busy) {
                        busy = true; error = null
                        job = scope.launch {
                            try {
                                actions.updateStatus(resultId, resultStatusBody(status))
                                editing = null; html = null
                                actionFeedback = "Result status changed to ${status.lowercase()}. Open the preview again to see the update."
                            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                                error = e.message ?: "Could not change the status."
                            } finally { busy = false }
                        }
                    }
                }) { Text(if (busy) "Updating…" else "Update status") }
            })
    }

    if (html != null && reportContext == contextKey) {
        Column(Modifier.fillMaxSize()) {
            SchoolOSTopBar("Report preview", leading = { SchoolOSIconAction(onClick = { html = null }, description = "Back to report selections", icon = Icons.Default.ArrowBack) })
            if ("RESULT_EXPORT" !in permissions) Text("PDF export requires RESULT_EXPORT.", modifier = Modifier.padding(12.dp))
            if (reportObj.text("id").isNotBlank() && ("RESULT_GENERATE" in permissions || "RESULT_PUBLISH" in permissions)) {
                SchoolOSActionRow(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    SchoolOSOutlinedButton(onClick = { editing = "override" }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Correct result") }
                    SchoolOSButton(onClick = { editing = "status" }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Change status") }
                }
            }
            ReportCardPdfDocument(html = html.orEmpty(), fileName = fileName, exportEnabled = "RESULT_EXPORT" in permissions,
                modifier = Modifier.fillMaxWidth().weight(1f), onError = { error = it })
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp)) }
        }
        return
    }
    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SchoolOSTopBar("Report cards and PDF", leading = { SchoolOSIconAction(onClick = onBack, enabled = !busy, description = "Back", icon = Icons.Default.ArrowBack) })
        Text("Generate class results, review each report, then finalize the current active term. PDF figures come from the backend.")
        if (missing.isNotEmpty()) Text("Required permissions: ${missing.joinToString(", ")}")
        if (branch == null) Text("Select an active campus first.")
        SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = { revision++ }, enabled = !busy) { Text("Reload lists") } }
        val isOwnerOrg = signedIn?.let { hasSchoolOwnerOrganizationRole(it) } == true
        val canViewFeePolicy = isOwnerOrg || signedIn?.user?.assignments?.any {
            it.scope.type == "ORGANIZATION" && "SCHOOL_SETTINGS_VIEW" in it.permissions
        } == true
        val canManageStamp = signedIn?.user?.assignments?.any {
            it.scope.type == "ORGANIZATION" && "SCHOOL_SETTINGS_UPDATE" in it.permissions
        } == true
        if (canViewFeePolicy) {
            ReportCardFeePolicyCard(api = extApi, canEdit = isOwnerOrg)
        }
        ReportCardSignatoriesCard(
            api = extApi,
            branchId = branch,
            canManageBranch = "SCHOOL_SETTINGS_UPDATE" in permissions,
            canManageStamp = canManageStamp
        )
        if (canViewTemplates) {
            SchoolOSCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Template setup", style = MaterialTheme.typography.titleMedium)
                        Text("Lite: choose active template and assign it. Full design stays on web.", style = MaterialTheme.typography.bodySmall)
                    }
                    SchoolOSTextButton(onClick = {
                        showTemplateSetup = !showTemplateSetup
                        if (showTemplateSetup && templates.isEmpty() && assignments.isEmpty()) loadTemplateSetup()
                    }, enabled = !templateBusy) { Text(if (showTemplateSetup) "Hide" else "Open") }
                }
                if (showTemplateSetup) {
                    if (templateBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    templateError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    templateMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Templates", style = MaterialTheme.typography.titleSmall)
                        SchoolOSTextButton(onClick = { loadTemplateSetup() }, enabled = !templateBusy) { Text("Refresh") }
                    }
                    if (templates.isEmpty() && !templateBusy) Text("No report card templates found.", style = MaterialTheme.typography.bodySmall)
                    templates.forEach { t ->
                        val id = t.id.orEmpty()
                        val selected = selectedTemplateId == id
                        androidx.compose.material3.Surface(
                            onClick = { if (id.isNotBlank()) selectedTemplateId = if (selected) null else id },
                            enabled = id.isNotBlank(),
                            color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                            contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(t.name ?: "Template", style = MaterialTheme.typography.bodyMedium)
                                    Text(listOfNotNull(t.baseKey, if (t.active) "Active" else "Inactive", t.activeVersionNumber?.let { "v$it" }).joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall)
                                }
                                if (t.active) Text("Current", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    val selectedTemplate = templates.firstOrNull { it.id == selectedTemplateId }
                    if (canActivateTemplate && selectedTemplate != null) {
                        val selectedId = selectedTemplate.id.orEmpty()
                        SchoolOSActionRow {
                            if (!selectedTemplate.active) {
                                SchoolOSButton(onClick = {
                                    templateBusy = true; templateError = null; templateMessage = null
                                    scope.launch {
                                        try { templateActions.activate(selectedId); templateMessage = "Template activated."; loadTemplateSetup() }
                                        catch (e: CancellationException) { throw e } catch (e: Exception) { templateError = e.message ?: "Could not activate template."; templateBusy = false }
                                    }
                                }, enabled = !templateBusy && selectedId.isNotBlank(), modifier = Modifier.weight(1f)) { Text("Use selected template") }
                            } else {
                                SchoolOSOutlinedButton(onClick = {
                                    templateBusy = true; templateError = null; templateMessage = null
                                    scope.launch {
                                        try { templateActions.deactivate(selectedId); templateMessage = "Template deactivated."; loadTemplateSetup() }
                                        catch (e: CancellationException) { throw e } catch (e: Exception) { templateError = e.message ?: "Could not deactivate template."; templateBusy = false }
                                    }
                                }, enabled = !templateBusy && selectedId.isNotBlank(), modifier = Modifier.weight(1f)) { Text("Deactivate selected") }
                            }
                        }
                    }
                    androidx.compose.material3.HorizontalDivider()
                    Text("Assignments", style = MaterialTheme.typography.titleSmall)
                    if (assignments.isEmpty() && !templateBusy) Text("No template assignments.", style = MaterialTheme.typography.bodySmall)
                    assignments.forEach { a ->
                        val aid = a.id.orEmpty()
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(a.templateName ?: "Assigned template", style = MaterialTheme.typography.bodyMedium)
                                Text(listOfNotNull(a.scopeType, a.classSectionId?.let { "Section $it" }, a.classId?.let { "Class $it" }, a.branchId?.let { "Campus $it" }).joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            if (canAssignTemplate && aid.isNotBlank()) {
                                SchoolOSTextButton(onClick = {
                                    templateBusy = true; templateError = null; templateMessage = null
                                    scope.launch {
                                        try { templateActions.deleteAssignment(aid); templateMessage = "Assignment removed."; loadTemplateSetup() }
                                        catch (e: CancellationException) { throw e } catch (e: Exception) { templateError = e.message ?: "Could not remove assignment."; templateBusy = false }
                                    }
                                }, enabled = !templateBusy) { Text("Remove") }
                            }
                        }
                    }
                    if (canAssignTemplate) {
                        androidx.compose.material3.HorizontalDivider()
                        Text("Assign template", style = MaterialTheme.typography.titleSmall)
                        ReportPicker("Template", templates.mapNotNull { it.id?.let { id -> id to (it.name ?: "Template") } }, assignmentTemplateId, !templateBusy) { assignmentTemplateId = it }
                        ReportPicker("Scope", listOf("ORGANIZATION" to "Organization", "BRANCH" to "Active campus", "CLASS" to "Selected class section"), assignmentScope, !templateBusy) { assignmentScope = it }
                        if (assignmentScope == "CLASS") Text("Uses the class section selected above.", style = MaterialTheme.typography.bodySmall)
                        SchoolOSButton(onClick = {
                            val tid = assignmentTemplateId
                            if (tid.isNullOrBlank()) { templateError = "Select a template to assign."; return@SchoolOSButton }
                            val sec = sectionId
                            if (assignmentScope == "BRANCH" && branch.isNullOrBlank()) { templateError = "Select an active campus first."; return@SchoolOSButton }
                            if (assignmentScope == "CLASS" && sec.isNullOrBlank()) { templateError = "Select a class section first."; return@SchoolOSButton }
                            val payload = buildJsonObject {
                                put("scopeType", assignmentScope)
                                put("templateId", tid)
                                put("priority", 0)
                                put("active", true)
                                if (assignmentScope == "BRANCH") put("branchId", branch)
                                if (assignmentScope == "CLASS") put("classSectionId", sec)
                            }
                            templateBusy = true; templateError = null; templateMessage = null
                            scope.launch {
                                try { templateActions.saveAssignment(payload); templateMessage = "Assignment saved."; loadTemplateSetup() }
                                catch (e: CancellationException) { throw e } catch (e: Exception) { templateError = e.message ?: "Could not save assignment."; templateBusy = false }
                            }
                        }, enabled = !templateBusy, modifier = Modifier.fillMaxWidth()) { Text("Assign template") }
                    }
                }
            }
        }
        if (busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(when (operation) {
                "generate" -> "Generating class results… Keep this screen open."
                "finalize" -> "Finalizing class results… Keep this screen open."
                else -> "Loading…"
            })
        }
        actionFeedback?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        if (mutationUncertain) {
            Text("The previous write may have completed. Further generation/finalization is blocked until you review server records.")
            SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = { reviewConfirm = true }, enabled = !busy) { Text("I have reviewed server records") } }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        ReportPicker("Academic session", sessions.mapNotNull { it.id?.let { id -> id to it.name.orEmpty() } }, sessionId, !busy) { id ->
            sessionId = id; termId = null; terms = emptyList(); error = null; actionFeedback = null; busy = true
            job = scope.launch {
                try { terms = repository.terms(id, SchoolRequestScope.ORGANIZATION) } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Cannot load terms." } finally { busy = false }
            }
        }
        ReportPicker("Term", terms.mapNotNull { it.id?.let { id -> id to it.name.orEmpty() } }, termId, !busy) { termId = it; actionFeedback = null; error = null }
        ReportPicker("Class section", sections.mapNotNull { it.id?.let { id -> id to "${it.className.orEmpty()} ${it.name.orEmpty()}" } }, sectionId, !busy) { id ->
            sectionId = id; studentId = null; students = emptyList(); error = null; actionFeedback = null; busy = true
            job = scope.launch {
                try { students = repository.students(id) } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Cannot load students." } finally { busy = false }
            }
        }
        if ("RESULT_GENERATE" in permissions) {
            SchoolOSCenteredAction { SchoolOSButton(enabled = !busy && !mutationUncertain && missing.isEmpty() && sectionId != null && termId != null, onClick = { actionAcknowledged = false; actionConfirm = "generate" }) { Text("Generate class results") } }
            Text("Generation uses the existing backend calculations. Verify the resulting totals and averages before finalization.",
                style = MaterialTheme.typography.bodySmall)
        }
        if ("RESULT_PUBLISH" in permissions) {
            SchoolOSCenteredAction { SchoolOSOutlinedButton(enabled = !busy && !mutationUncertain && missing.isEmpty() && sectionId != null && canFinalize, onClick = { actionAcknowledged = false; actionConfirm = "finalize" }) { Text("Finalize current-term class results") } }
            if (!canFinalize) Text("For finalization, select the current academic session and its ACTIVE term.", style = MaterialTheme.typography.bodySmall)
        }
        ReportPicker("Student", students.mapNotNull { it.id?.let { id -> id to "${it.lastName.orEmpty()} ${it.firstName.orEmpty()}" } }, studentId, !busy) { studentId = it }
        SchoolOSCenteredAction { SchoolOSButton(enabled = !busy && missing.isEmpty() && termId != null && studentId != null && sectionId != null, onClick = {
                val selectedStudent = studentId ?: return@SchoolOSButton
                val selectedTerm = termId ?: return@SchoolOSButton
                val selectedSection = sectionId ?: return@SchoolOSButton
                val originalBranch = branch
                busy = true; error = null
                job = scope.launch {
                    try {
                        val uuid = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
                        require(uuid.matches(selectedStudent) && uuid.matches(selectedTerm)) { "Invalid report selection." }
                        val raw = actions.previewReport(selectedStudent, selectedTerm)
                        val report = Json.parseToJsonElement(raw) as? JsonObject ?: throw IllegalStateException("Unexpected report response.")
                        require(report["studentProfile"].obj().text("id") == selectedStudent &&
                            report["term"].obj().text("id") == selectedTerm &&
                            report["classSection"].obj().text("id") == selectedSection &&
                            report["organization"].obj().text("id") == tenantId) {
                            "The returned report does not match this school, student, class section and term."
                        }
                        if (branch != originalBranch) return@launch
                        reportContext = contextKey
                        reportObj = report
                        html = reportCardHtml(report, sections.firstOrNull { it.id == selectedSection }?.let { "${it.className.orEmpty()} ${it.name.orEmpty()}" })
                        fileName = "report_card_" + report.text("admissionNumber").ifBlank { selectedStudent }
                            .replace(Regex("[^A-Za-z0-9_-]"), "_").take(70) + ".pdf"
                    } catch (e: CancellationException) { throw e } catch (e: SchoolApiHttpException) {
                        error = if (e.code == "REPORT_CARD_FEE_RESTRICTED") {
                            e.message ?: "Fee clearance is required before viewing this report card."
                        } else e.message ?: "Cannot load report card."
                    } catch (e: Exception) { error = e.message ?: "Cannot load report card." } finally { busy = false }
                }
            }) { Text("Preview and download PDF") } }
        SchoolOSCenteredAction {
            SchoolOSOutlinedButton(
                enabled = !busy && missing.isEmpty() && termId != null && studentId != null,
                onClick = {
                    val selectedStudent = studentId ?: return@SchoolOSOutlinedButton
                    val selectedTerm = termId ?: return@SchoolOSOutlinedButton
                    busy = true; error = null; accessNotice = null; structuredRender = null
                    job = scope.launch {
                        try {
                            val access = runCatching { extApi.checkStudentAccess(selectedStudent, selectedTerm) }.getOrNull()
                            if (access != null && !access.allowed && "RESULT_GENERATE" !in permissions && "RESULT_PUBLISH" !in permissions) {
                                accessNotice = access.message ?: access.reason ?: "Fee clearance required before viewing this report card."
                                return@launch
                            }
                            structuredRender = extApi.renderData(selectedStudent, selectedTerm)
                        } catch (e: CancellationException) { throw e }
                        catch (e: SchoolApiHttpException) {
                            error = if (e.code == "REPORT_CARD_FEE_RESTRICTED") {
                                e.message ?: "Fee clearance required before viewing this report card."
                            } else e.message ?: "Could not load structured report preview."
                        } catch (e: Exception) { error = e.message ?: "Could not load structured report preview." }
                        finally { busy = false }
                    }
                }
            ) { Text("Structured preview (render API)") }
        }
        accessNotice?.let { SchoolOSErrorBanner(it) }
        structuredRender?.let { r -> StructuredReportPreviewCard(r) { structuredRender = null } }
        Text("No compiled report yet? Select the class and term, generate class results, then choose a student to preview. A successful generation call can still produce no report for students without valid scores.",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ReportPicker(label: String, rows: List<Pair<String, String>>, selected: String?, enabled: Boolean,
    choose: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Box {
            SchoolOSOutlinedButton(onClick = { expanded = true }, enabled = enabled && rows.isNotEmpty(), modifier = Modifier) {
                Text(rows.firstOrNull { it.first == selected }?.second ?: "Choose $label")
            }
            DropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
                rows.forEach { (id, name) -> DropdownMenuItem(text = { Text(name) }, onClick = { expanded = false; choose(id) }) }
            }
        }
    }
}
