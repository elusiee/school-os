package com.empuci.schoolmgt.feature.academics.presentation

import androidx.compose.runtime.saveable.rememberSaveable
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.feature.academics.data.AcademicSessionDto
import com.empuci.schoolmgt.feature.academics.data.TermDto
import org.koin.compose.viewmodel.koinViewModel

private val navy: Color @Composable get() = MaterialTheme.colorScheme.onSurface
private val blue: Color @Composable get() = MaterialTheme.colorScheme.primary
private val muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val page: Color @Composable get() = MaterialTheme.colorScheme.background

/** Real dates are validated by the server too; this only helps avoid typing mistakes. */
private fun validDate(value: String): Boolean {
    if (!Regex("\\d{4}-\\d{2}-\\d{2}").matches(value)) return false
    val month = value.substring(5, 7).toIntOrNull() ?: return false
    val day = value.substring(8, 10).toIntOrNull() ?: return false
    return month in 1..12 && day in 1..31
}

private fun readableStatus(status: String?): String = when (status) {
    "SOFT_LOCKED" -> "Soft locked"
    "ACTIVE" -> "Active"
    "ARCHIVED" -> "Archived"
    else -> status ?: "Unknown"
}

private data class ConfirmAction(
    val title: String,
    val text: String,
    val confirmLabel: String,
    val run: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("OPT_IN_USAGE", "OPT_IN_USAGE_ERROR")
@Composable
fun AcademicRoute(onBack: () -> Unit) {
    val vm = koinViewModel<AcademicViewModel>()
    val state by vm.state.collectAsStateWithLifecycle()
    SchoolOSNavigationDraftGuard(false, state.busy)
    val feedback = remember { SnackbarHostState() }
    LaunchedEffect(state.message) { state.message?.let { feedback.showSnackbar(it) } }
    var submittedForm by remember { mutableStateOf(false) }
    var createSessionOpen by remember { mutableStateOf(false) }
    var editingSession by remember { mutableStateOf<AcademicSessionDto?>(null) }
    var createTermOpen by remember { mutableStateOf(false) }
    var editingTerm by remember { mutableStateOf<TermDto?>(null) }
    var confirm by remember { mutableStateOf<ConfirmAction?>(null) }
    var statusTerm by remember { mutableStateOf<TermDto?>(null) }

    fun navigateBack() {
        when {
            createSessionOpen -> createSessionOpen = false
            editingSession != null -> editingSession = null
            createTermOpen -> createTermOpen = false
            editingTerm != null -> editingTerm = null
            statusTerm != null -> statusTerm = null
            confirm != null -> confirm = null
            state.selectedSessionId != null -> vm.selectSession(null)
            else -> onBack()
        }
    }
    BackHandler { navigateBack() }

    // A working-context change must never leave a dialog open on old data.
    LaunchedEffect(state.activeBranchId) {
        createSessionOpen = false
        editingSession = null
        createTermOpen = false
        editingTerm = null
        confirm = null
        statusTerm = null
    }

    Scaffold(
        snackbarHost = { SnackbarHost(feedback) },
        containerColor = page,
        topBar = {
            SchoolOSScreenHeader(if (state.selectedSessionId == null) "Academic calendar" else state.selectedSession?.name ?: "Session details",
                onBack = { navigateBack() }, subtitle = "Sessions & terms")
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(SchoolOSSpace.lg),
            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)
        ) {
            item {
                Panel {
                    Text("School-wide academic calendar", color = navy, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Sessions and terms are shared across campuses. Only users with organization-wide academic permissions can change them.",
                        color = muted,
                        fontSize = MaterialTheme.typography.bodySmall.fontSize,
                        lineHeight = MaterialTheme.typography.labelLarge.lineHeight
                    )
                }
            }
            if (state.error != null) {
                item {
                    Panel {
                        Text("Something needs attention", color = navy, fontWeight = FontWeight.SemiBold)
                        Text(state.error.orEmpty(), color = muted, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                        SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = { vm.clearFeedback(); vm.refresh() }, enabled = !state.busy) { Text("Try again") } }
                    }
                }
            }
            
            if (state.selectedSessionId == null) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Academic sessions", color = navy, fontSize = MaterialTheme.typography.headlineSmall.fontSize, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        SchoolOSIconAction(onClick = vm::refresh, enabled = !state.loadingSessions, description = "Refresh", icon = Icons.Filled.Refresh)
                    }
                }
                if (state.canCreateSession) {
                    item {
                        SchoolOSCenteredAction { SchoolOSButton(onClick = { createSessionOpen = true }, enabled = !state.busy, modifier = Modifier) {
                            SchoolOSButtonIcon(Icons.Filled.Add, null)
                            Spacer(Modifier.width(SchoolOSSpace.sm))
                            Text("Create academic session")
                        } }
                    }
                }
                if (state.loadingSessions) {
                    item { LoadingPanel() }
                } else if (state.sessions.isEmpty() && state.canViewSessions) {
                    item { Panel { Text("No academic sessions yet", color = navy, fontWeight = FontWeight.SemiBold); Text("Create the first session, or refresh to try again.", color = muted) } }
                } else {
                    items(state.sessions, key = { it.id ?: it.name ?: "unknown" }) { session ->
                        SessionCard(
                            session = session,
                            busy = state.busy,
                            canActivate = state.canActivateSession,
                            canDelete = state.canDeleteSession,
                            onOpen = { session.id?.let(vm::selectSession) },
                            onEdit = { editingSession = session },
                            onReactivate = {
                                session.id?.let { id ->
                                    confirm = ConfirmAction("Reactivate session?", "Restore ${session.name.orEmpty()} from the archive so it can be used again?", "Reactivate") {
                                        vm.reactivateSession(id)
                                    }
                                }
                            },
                            onActivate = {
                                session.id?.let { id ->
                                    confirm = ConfirmAction("Activate session?", "Make ${session.name.orEmpty()} the current academic session for the school?", "Activate") {
                                        vm.activateSession(id)
                                    }
                                }
                            },
                            onDelete = {
                                session.id?.let { id ->
                                    confirm = ConfirmAction("Delete academic session?", "Delete ${session.name.orEmpty()}? This may be rejected if linked school records exist.", "Delete session") {
                                        vm.deleteSession(id)
                                    }
                                }
                            }
                        )
                    }
                }
            } else {
                val current = state.selectedSession
                item {
                    Panel {
                        Text(current?.name ?: "Session", fontSize = MaterialTheme.typography.headlineSmall.fontSize, color = navy, fontWeight = FontWeight.Bold)
                        Text("${current?.startDate ?: "–"}  to  ${current?.endDate ?: "–"}", color = muted)
                        if (current?.isCurrent == true) StatusChip("Current session")
                        if (current?.isArchived == true) StatusChip("Archived")
                    }
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Terms", fontSize = MaterialTheme.typography.headlineSmall.fontSize, color = navy, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (state.canViewTerms && current?.id != null) {
                            SchoolOSIconAction(onClick = { vm.loadTerms(current.id) }, enabled = !state.loadingTerms, description = "Refresh", icon = Icons.Filled.Refresh)
                        }
                    }
                }
                if (state.canCreateTerm && current != null && current.isArchived != true) {
                    item {
                        SchoolOSCenteredAction { SchoolOSButton(onClick = { createTermOpen = true }, enabled = !state.busy, modifier = Modifier) {
                            SchoolOSButtonIcon(Icons.Filled.Add, null)
                            Spacer(Modifier.width(SchoolOSSpace.sm))
                            Text("Add term")
                        } }
                    }
                }
                if (!state.canViewTerms) {
                    item { Panel { Text("TERM_VIEW permission is required to view terms.", color = muted) } }
                } else if (state.loadingTerms) {
                    item { LoadingPanel() }
                } else if (state.terms.isEmpty()) {
                    item { Panel { Text("No terms for this session", color = muted) } }
                } else {
                    items(state.terms, key = { it.id ?: it.name ?: "unknown" }) { term ->
                        TermCard(
                            term = term,
                            busy = state.busy,
                            canUpdate = state.canUpdateTerm,
                            canDelete = state.canDeleteTerm,
                            onStatus = { statusTerm = term },
                            onEdit = { editingTerm = term },
                            onActivate = {
                                term.id?.let { id ->
                                    confirm = ConfirmAction("Activate term?", "Set ${term.name.orEmpty()} as the active term?", "Activate") {
                                        vm.activateTerm(id)
                                    }
                                }
                            },
                            onRestore = {
                                term.id?.let { id ->
                                    confirm = ConfirmAction("Restore term?", "Restore ${term.name.orEmpty()} from the archive?", "Restore") {
                                        vm.restoreTerm(id)
                                    }
                                }
                            },
                            onDelete = {
                                term.id?.let { id ->
                                    confirm = ConfirmAction("Delete term?", "Permanently delete ${term.name.orEmpty()}? Linked school records may prevent deletion.", "Delete term") {
                                        vm.deleteTerm(id)
                                    }
                                }
                            }
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(SchoolOSSpace.md)) }
        }
    }

    LaunchedEffect(submittedForm, state.message, state.busy) {
        if (submittedForm && !state.busy && state.message != null && state.error == null) {
            createSessionOpen = false; editingSession = null; createTermOpen = false; editingTerm = null; submittedForm = false
        }
    }
    if (createSessionOpen) {
        SessionDialog(
            busy = state.busy, error = state.error,
            onDismiss = { createSessionOpen = false; submittedForm = false },
            onSave = { name, start, end ->
                vm.clearFeedback(); submittedForm = true
                vm.createSession(name, start, end)
            }
        )
    }
    editingSession?.let { target ->
        SessionDialog(
            initial = target,
            busy = state.busy, error = state.error,
            onDismiss = { editingSession = null; submittedForm = false },
            onSave = { name, start, end ->
                val id = target.id ?: return@SessionDialog
                vm.clearFeedback(); submittedForm = true
                vm.updateSession(id, name, start, end)
            }
        )
    }
    if (createTermOpen && state.selectedSession?.id != null) {
        val parent = state.selectedSession!!
        TermDialog(
            error = state.error, session = parent,
            nextSequence = (state.terms.mapNotNull { it.sequence }.maxOrNull() ?: 0) + 1,
            busy = state.busy,
            onDismiss = { createTermOpen = false; submittedForm = false },
            onSave = { name, start, end, sequence ->
                vm.clearFeedback(); submittedForm = true
                parent.id?.let { vm.createTerm(it, name, start, end, sequence) }
            }
        )
    }
    editingTerm?.let { target ->
        val parent = state.selectedSession
        if (parent != null) {
            TermDialog(
                initial = target,
                error = state.error, session = parent,
                nextSequence = target.sequence ?: 1,
                busy = state.busy,
                onDismiss = { editingTerm = null; submittedForm = false },
                onSave = { name, start, end, sequence ->
                    val id = target.id ?: return@TermDialog
                    vm.clearFeedback(); submittedForm = true
                    vm.updateTerm(id, name, start, end, sequence)
                }
            )
        }
    }
    val pending = confirm
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(pending.title) },
            text = { Text(pending.text) },
            confirmButton = {
                SchoolOSButton(onClick = { confirm = null; pending.run() }, enabled = !state.busy) { Text(pending.confirmLabel) }
            },
            dismissButton = { SchoolOSTextButton(onClick = { confirm = null }) { Text("Cancel") } }
        )
    }
    val changingStatus = statusTerm
    if (changingStatus != null) {
        AlertDialog(
            onDismissRequest = { statusTerm = null },
            title = { Text("Change ${changingStatus.name ?: "term"} status") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                    Text("Select the new status:", color = muted)
                    listOf("ACTIVE", "SOFT_LOCKED", "ARCHIVED").forEach { value ->
                        SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = {
                                statusTerm = null
                                val id = changingStatus.id
                                if (id != null) {
                                    confirm = ConfirmAction(
                                        "Set status to ${readableStatus(value)}?",
                                        "This changes the term status across the school.",
                                        "Confirm"
                                    ) { vm.updateTermStatus(id, value) }
                                }
                            }, enabled = !state.busy && changingStatus.status != value, modifier = Modifier) { Text(readableStatus(value)) } }
                    }
                }
            },
            confirmButton = { SchoolOSTextButton(onClick = { statusTerm = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = SchoolOSShape.card
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(SchoolOSSpace.lg), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm), content = content)
    }
}

@Composable
private fun LoadingPanel() {
    Box(Modifier.fillMaxWidth().padding(SchoolOSSize.icon), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
private fun StatusChip(title: String) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = SchoolOSShape.card) {
        Text(title, color = blue, fontSize = MaterialTheme.typography.labelSmall.fontSize, modifier = Modifier.padding(horizontal = SchoolOSSpace.sm, vertical = SchoolOSSpace.xs))
    }
}

@Composable
private fun SessionCard(
    session: AcademicSessionDto,
    busy: Boolean,
    canActivate: Boolean,
    canDelete: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onActivate: () -> Unit,
    onDelete: () -> Unit,
    onReactivate: (() -> Unit)? = null
) {
    Panel {
        Row(modifier = Modifier.fillMaxWidth().clickable { onOpen() }, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.DateRange, null, tint = blue)
            Spacer(Modifier.width(SchoolOSSpace.sm))
            Column(Modifier.weight(1f)) {
                Text(session.name ?: "Unnamed session", color = navy, fontWeight = FontWeight.Bold, fontSize = MaterialTheme.typography.titleMedium.fontSize)
                Text("${session.startDate ?: "–"}  —  ${session.endDate ?: "–"}", color = muted, fontSize = MaterialTheme.typography.bodySmall.fontSize)
            }
            Text("View ›", color = blue, fontSize = MaterialTheme.typography.bodySmall.fontSize)
        }
        if (session.isCurrent == true) StatusChip("Current")
        if (session.isArchived == true) StatusChip("Archived")
        if (canActivate || canDelete) {
            HorizontalDivider(color = page)
            SchoolOSActionGroup() {
                if (canActivate && session.isArchived != true) {
                    SchoolOSIconAction(onClick = onEdit, enabled = !busy, description = "Edit session", icon = Icons.Filled.Edit)
                }
                if (canActivate && session.isArchived == true && onReactivate != null) {
                    SchoolOSOutlinedButton(onClick = onReactivate, enabled = !busy) { Text("Reactivate") }
                }
                if (canActivate && session.isCurrent != true && session.isArchived != true) {
                    SchoolOSIconAction(onClick = onActivate, enabled = !busy, description = "Make current", icon = Icons.Filled.CheckCircle)
                }
                if (canDelete && session.isCurrent != true) {
                    SchoolOSIconAction(onClick = onDelete, enabled = !busy, description = "Delete", icon = Icons.Filled.Delete)
                }
            }
        }
    }
}

@Composable
private fun TermCard(
    term: TermDto,
    busy: Boolean,
    canUpdate: Boolean,
    canDelete: Boolean,
    onStatus: () -> Unit,
    onEdit: () -> Unit,
    onActivate: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit
) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${term.sequence ?: "–"}. ${term.name ?: "Unnamed term"}", color = navy, fontWeight = FontWeight.SemiBold)
                Text("${term.startDate ?: "–"}  —  ${term.endDate ?: "–"}", color = muted, fontSize = MaterialTheme.typography.bodySmall.fontSize)
            }
            StatusChip(readableStatus(term.status))
        }
        if (canUpdate || canDelete) {
            SchoolOSActionGroup() {
                if (canUpdate) {
                    if (term.status == "ARCHIVED") {
                        SchoolOSTextButton(onClick = onRestore, enabled = !busy) { Text("Restore") }
                    } else {
                        SchoolOSIconAction(onClick = onEdit, enabled = !busy, description = "Edit term", icon = Icons.Filled.Edit)
                        if (term.status != "ACTIVE") {
                            SchoolOSIconAction(onClick = onActivate, enabled = !busy, description = "Activate term", icon = Icons.Filled.CheckCircle)
                        }
                    }
                    SchoolOSIconAction(onClick = onStatus, enabled = !busy, description = "Change status", icon = Icons.Filled.Tune)
                }
                if (canDelete) {
                    SchoolOSIconAction(onClick = onDelete, enabled = !busy, description = "Delete", icon = Icons.Filled.Delete)
                }
            }
        }
    }
}

@Composable
private fun SessionDialog(
    initial: AcademicSessionDto? = null,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    val initName = initial?.name.orEmpty()
    val initStart = initial?.startDate.orEmpty()
    val initEnd = initial?.endDate.orEmpty()
    var name by rememberSaveable(initial?.id) { mutableStateOf(initName) }
    var start by rememberSaveable(initial?.id) { mutableStateOf(initStart) }
    var end by rememberSaveable(initial?.id) { mutableStateOf(initEnd) }
    val valid = name.isNotBlank() && validDate(start) && validDate(end) && end >= start
    SchoolOSFormContainer(
        title = if (initial == null) "New academic session" else "Edit academic session", onDismissRequest = onDismiss,
        onSave = { onSave(name, start, end) }, valid = valid && !busy,
        changed = name != initName || start != initStart || end != initEnd, busy = busy, error = error,
        saveLabel = if (initial == null) "Create" else "Save changes"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                SchoolOSTextField(name, { name = it }, "Name, e.g. 2026/2027", modifier = Modifier.fillMaxWidth())
                SchoolOSDateField(start, { start = it }, "Start date", modifier = Modifier.fillMaxWidth())
                SchoolOSDateField(end, { end = it }, "End date", modifier = Modifier.fillMaxWidth())
                Text("End date must not be before start date.", fontSize = MaterialTheme.typography.labelSmall.fontSize, color = muted)
            }
    }
}

@Composable
private fun TermDialog(
    initial: TermDto? = null,
    session: AcademicSessionDto,
    nextSequence: Int,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Int) -> Unit
) {
    val initName = initial?.name.orEmpty()
    val initStart = initial?.startDate ?: session.startDate.orEmpty()
    val initEnd = initial?.endDate ?: session.endDate.orEmpty()
    val initSeq = (initial?.sequence ?: nextSequence).toString()
    var name by rememberSaveable(initial?.id) { mutableStateOf(initName) }
    var start by rememberSaveable(initial?.id) { mutableStateOf(initStart) }
    var end by rememberSaveable(initial?.id) { mutableStateOf(initEnd) }
    var sequence by rememberSaveable(initial?.id) { mutableStateOf(initSeq) }
    val number = sequence.toIntOrNull()
    val valid = name.isNotBlank() && validDate(start) && validDate(end) && end >= start &&
        (session.startDate == null || start >= session.startDate) &&
        (session.endDate == null || end <= session.endDate) &&
        number != null && number > 0
    SchoolOSFormContainer(
        title = if (initial == null) "Add term" else "Edit term", onDismissRequest = onDismiss,
        onSave = { if (number != null) onSave(name, start, end, number) }, valid = valid && !busy,
        changed = name != initName || start != initStart || end != initEnd || sequence != initSeq, busy = busy, error = error,
        saveLabel = if (initial == null) "Add term" else "Save changes"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                Text("For ${session.name ?: "the selected session"}", color = muted, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                SchoolOSTextField(name, { name = it }, "Term name", modifier = Modifier.fillMaxWidth())
                SchoolOSTextField(sequence, { sequence = it.filter(Char::isDigit) }, "Order (1, 2, 3...)", modifier = Modifier.fillMaxWidth())
                SchoolOSDateField(start, { start = it }, "Start date", modifier = Modifier.fillMaxWidth())
                SchoolOSDateField(end, { end = it }, "End date", modifier = Modifier.fillMaxWidth())
                Text("Term dates must fall within the academic session.", color = muted, fontSize = MaterialTheme.typography.labelSmall.fontSize)
            }
    }
}
