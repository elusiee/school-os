package com.empuci.schoolmgt.feature.support

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.communication.BroadcastAttachmentPicker
import com.empuci.schoolmgt.feature.reports.ReportFileActions
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

private fun statusKind(status: String) = when (status) {
    "RESOLVED", "CLOSED" -> SchoolOSStatus.Success
    "WAITING_FOR_CUSTOMER" -> SchoolOSStatus.Warning
    else -> SchoolOSStatus.Neutral
}

private fun shortDate(iso: String?) = iso?.replace('T', ' ')?.take(16).orEmpty()

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SupportRoute(onBack: () -> Unit, vm: SupportViewModel = koinViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val sessionManager: SessionManager = koinInject()
    var composing by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    BackHandler(enabled = !composing) { if (s.busy) Unit else if (s.detail != null) vm.close() else onBack() }
    LaunchedEffect(s.completed) { composing = false }
    LaunchedEffect(s.notice) { s.notice?.let { snackbar.showSnackbar(it); vm.clearNotice() } }

    val detail = s.detail
    if (detail == null) SchoolOSScreen("Help & support", onBack = { if (!s.busy) onBack() }, subtitle = "Contact the SchoolOS support team",
        actions = { SchoolOSIconAction(onClick = vm::load, enabled = !s.loading && !s.busy, description = "Refresh", icon = Icons.Default.Refresh) },
        floatingAction = { SchoolOSFab("New ticket", Icons.Default.Add, { composing = true }) }) { padding ->
        TicketList(s, vm, Modifier.padding(padding))
    } else TicketThread(detail, s, vm)

    if (composing) NewTicketForm(s, vm, sessionManager.activeBranchId.value) { composing = false }
}

@Composable
private fun TicketList(s: SupportState, vm: SupportViewModel, modifier: Modifier) {
    Column(modifier.fillMaxSize()) {
        SchoolOSSearchBar(s.search, vm::search, "Search your tickets", Modifier.padding(horizontal = SchoolOSSpace.screen, vertical = SchoolOSSpace.sm),
            onSearch = vm::applySearch, enabled = !s.loading)
        SchoolOSChoiceChips(listOf<Pair<String?, String>>(null to "All", "OPEN" to "Open", "WAITING_FOR_CUSTOMER" to "Waiting for you",
            "IN_PROGRESS" to "In progress", "RESOLVED" to "Resolved", "CLOSED" to "Closed"), s.statusFilter, vm::filter,
            Modifier.padding(horizontal = SchoolOSSpace.screen))
        if (s.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = SchoolOSSpace.sm))
        s.error?.let { SchoolOSErrorBanner(it, Modifier.padding(horizontal = SchoolOSSpace.screen, vertical = SchoolOSSpace.sm)) }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = SchoolOSSpace.screen, end = SchoolOSSpace.screen,
            top = SchoolOSSpace.sm, bottom = SchoolOSSize.floatingActionClearance), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
            if (s.rows.isEmpty() && !s.loading && s.error == null) item {
                SchoolOSEmptyState("No tickets yet", "Tap New ticket to report a problem or ask for help.")
            }
            items(s.rows, key = { it.id }) { t ->
                SchoolOSListRow(t.subject, "${t.number} · ${ticketCategoryLabel(t.category)} · ${shortDate(t.updatedAt)}", onClick = { vm.open(t.id) },
                    trailing = { SchoolOSStatusPill(ticketStatusLabel(t.status), statusKind(t.status)) })
            }
            if (s.more) item { SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = vm::more, enabled = !s.loading) { Text("Load more") } } }
        }
    }
}

@Composable
private fun TicketThread(d: TicketDetail, s: SupportState, vm: SupportViewModel) {
    var reply by remember(d.summary.id) { mutableStateOf("") }
    var reopening by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }
    var pickerBusy by remember { mutableStateOf(false) }
    LaunchedEffect(s.completed) { reply = ""; reopening = false; reason = "" }
    SchoolOSScreen(d.summary.number, onBack = { if (!s.busy) vm.close() }, subtitle = d.summary.subject,
        actions = { SchoolOSIconAction(onClick = { vm.open(d.summary.id) }, enabled = !s.loading && !s.busy, description = "Refresh ticket", icon = Icons.Default.Refresh) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(SchoolOSSpace.screen),
            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.lg)) {
            if (s.loading || s.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            s.error?.let { message -> item { SchoolOSErrorBanner(message) } }
            item {
                SchoolOSProfileHeader(d.summary.subject, subtitle = d.summary.number,
                    tags = listOf(ticketStatusLabel(d.summary.status), ticketCategoryLabel(d.summary.category), d.summary.priority.lowercase().replaceFirstChar { it.uppercase() } + " priority"))
            }
            item { SchoolOSInfoCard("What you reported", listOf("Description" to d.description, "Last update" to shortDate(d.summary.updatedAt))) }
            item { SchoolOSSectionHeader("Conversation", count = d.messages.size) }
            if (d.messages.isEmpty()) item { Text("No replies yet. The support team will respond here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(d.messages, key = { it.id.ifBlank { it.createdAt.orEmpty() + it.message.take(8) } }) { m ->
                SchoolOSCard {
                    Text(if (m.fromSupport) "${m.sender} · Support" else m.sender, style = MaterialTheme.typography.labelLarge,
                        color = if (m.fromSupport) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    Text(shortDate(m.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(SchoolOSSpace.sm))
                    Text(m.message, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (d.attachments.isNotEmpty()) {
                item { SchoolOSSectionHeader("Attachments", count = d.attachments.size) }
                items(d.attachments, key = { it.id }) { a ->
                    SchoolOSListRow(a.fileName, "${(a.size + 1023) / 1024} KB · ${a.contentType}", onClick = { vm.download(a) })
                }
            }
            s.file?.let { f ->
                item {
                    SchoolOSCard {
                        Text(f.name, style = MaterialTheme.typography.titleSmall)
                        Text("${(f.bytes.size + 1023) / 1024} KB downloaded", style = MaterialTheme.typography.bodySmall)
                        ReportFileActions(f, !s.busy, {}, vm::fileError, vm::fileSaved)
                    }
                }
            }
            if (d.summary.canReopen) item {
                SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = { reopening = true }, enabled = !s.busy) { Text("Reopen this ticket") } }
            }
            if (d.summary.canReply) item {
                SchoolOSFormSection("Reply") {
                    SchoolOSTextField(reply, { reply = it }, "Your message", singleLine = false, maxLines = 6, enabled = !s.busy,
                        supportingText = "${reply.trim().length}/10000")
                    SchoolOSCenteredAction {
                        SchoolOSButton(onClick = { vm.reply(reply) }, enabled = !s.busy && reply.isNotBlank() && reply.trim().length <= 10000) {
                            SchoolOSButtonIcon(Icons.Default.Send, null); Spacer(Modifier.width(SchoolOSSpace.sm)); Text(if (s.busy) "Sending…" else "Send reply")
                        }
                    }
                    BroadcastAttachmentPicker(!s.busy && !pickerBusy, TICKET_ATTACHMENT_LIMIT, { name, mime, bytes -> vm.attach(name, mime, bytes) }, vm::fileError, { pickerBusy = it })
                }
            }
        }
    }
    if (reopening) SchoolOSFormContainer("Reopen ticket", { if (!s.busy) reopening = false }, { vm.reopen(reason) },
        valid = reason.isNotBlank() && reason.trim().length <= 1000, changed = reason.isNotBlank(), busy = s.busy, error = s.error, saveLabel = "Reopen") {
        SchoolOSFormSection("Why are you reopening?", description = "The support team reads this before picking the ticket up again.") {
            SchoolOSTextField(reason, { reason = it }, "Reason *", singleLine = false, maxLines = 5, supportingText = "${reason.trim().length}/1000")
        }
    }
}

@Composable
private fun NewTicketForm(s: SupportState, vm: SupportViewModel, branchId: String?, onClose: () -> Unit) {
    var category by remember { mutableStateOf("TECHNICAL_ISSUE") }
    var subject by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    SchoolOSFormContainer("New support ticket", onClose, { vm.create(subject, description, category, branchId) },
        valid = subject.isNotBlank() && subject.trim().length <= 200 && description.isNotBlank() && description.trim().length <= 10000,
        changed = subject.isNotBlank() || description.isNotBlank(), busy = s.busy, error = s.error, saveLabel = "Submit ticket") {
        SchoolOSFormSection("What is this about?") {
            SchoolOSDropdownField("Category *", ticketCategoryLabel(category), TICKET_CATEGORIES, { category = it }, enabled = !s.busy)
            SchoolOSTextField(subject, { subject = it }, "Subject *", supportingText = "${subject.trim().length}/200")
        }
        SchoolOSFormSection("Details", description = "Say what you expected, what happened, and where in the app. You can attach screenshots after the ticket is created.") {
            SchoolOSTextField(description, { description = it }, "Description *", singleLine = false, maxLines = 8, supportingText = "${description.trim().length}/10000")
        }
    }
}
