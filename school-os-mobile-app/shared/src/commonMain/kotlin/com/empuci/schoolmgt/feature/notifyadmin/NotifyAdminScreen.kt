package com.empuci.schoolmgt.feature.notifyadmin

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.communication.CommChoice
import org.koin.compose.viewmodel.koinViewModel

private val sensitiveKey = Regex("pass|secret|token|key|auth", RegexOption.IGNORE_CASE)

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun NotifyAdminRoute(onBack: () -> Unit, vm: NotifyAdminViewModel = koinViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var composing by remember { mutableStateOf(false) }
    var confirmTest by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val ready = !s.loading && !s.busy && s.branch != null
    BackHandler(enabled = !composing) { if (!s.busy) onBack() }
    LaunchedEffect(s.completed) { composing = false; confirmTest = false }
    LaunchedEffect(s.notice) { s.notice?.let { snackbar.showSnackbar(it); vm.clearNotice() } }
    LaunchedEffect(tab, s.branch) { if (tab == 1 && !s.settingsLoaded && s.branch != null) vm.loadSettings(s.group) }

    SchoolOSScreen("Alerts & delivery", onBack = { if (!s.busy) onBack() }, subtitle = "Send in-app alerts and manage delivery",
        actions = {
            SchoolOSIconAction(onClick = { if (tab == 0) vm.loadSent() else vm.loadSettings(s.group) }, enabled = ready,
                description = "Refresh", icon = Icons.Default.Refresh)
        },
        floatingAction = if (tab == 0) ({ SchoolOSFab("Send alert", Icons.Default.Add, { vm.prepareAudience(); composing = true }) }) else null
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SchoolOSChoiceChips(listOf(0 to "Sent alerts") + (if (s.canView) listOf(1 to "Delivery settings") else emptyList()), tab, { tab = it },
                Modifier.padding(horizontal = SchoolOSSpace.screen, vertical = SchoolOSSpace.sm))
            if (s.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            s.error?.let { SchoolOSErrorBanner(it, Modifier.padding(horizontal = SchoolOSSpace.screen, vertical = SchoolOSSpace.sm)) }
            if (tab == 0 || !s.canView) SentAlerts(s, vm, ready) else DeliverySettings(s, vm, ready) { confirmTest = true }
        }
    }
    if (composing) SendAlertForm(s, vm) { composing = false }
    if (confirmTest) AlertDialog(onDismissRequest = { if (!s.busy) confirmTest = false },
        title = { Text("Send a test email?") },
        text = { Text("The server will send a test message using the school's saved email configuration.") },
        dismissButton = { SchoolOSTextButton(onClick = { confirmTest = false }, enabled = !s.busy) { Text("Cancel") } },
        confirmButton = { SchoolOSButton(onClick = vm::testEmail, enabled = !s.busy) { Text(if (s.busy) "Sending…" else "Send test") } })
}

@Composable
private fun SentAlerts(s: NotifyAdminState, vm: NotifyAdminViewModel, ready: Boolean) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = SchoolOSSpace.screen, end = SchoolOSSpace.screen,
        top = SchoolOSSpace.sm, bottom = SchoolOSSize.floatingActionClearance), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
        if (s.rows.isEmpty() && !s.loading) item {
            SchoolOSEmptyState("No alerts sent yet", "Alerts you send to people or roles on this campus appear here.", icon = Icons.Default.Notifications)
        }
        items(s.rows, key = { it.id }) { row ->
            SchoolOSListRow(row.title,
                listOfNotNull("To: " + (row.targetRole ?: row.targetUserId?.let { "One person" } ?: "Everyone"),
                    row.createdAt?.replace('T', ' ')?.take(16), row.message.take(110)).joinToString("\n"),
                icon = Icons.Default.Notifications,
                trailing = { SchoolOSStatusPill(if (row.read) "Read" else "Unread", if (row.read) SchoolOSStatus.Success else SchoolOSStatus.Neutral) })
        }
        if (s.more) item { SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = vm::more, enabled = ready) { Text("Load more") } } }
    }
}

@Composable
private fun DeliverySettings(s: NotifyAdminState, vm: NotifyAdminViewModel, ready: Boolean, onTestEmail: () -> Unit) {
    var group by rememberSaveable(s.group) { mutableStateOf(s.group) }
    val edits = remember(s.group, s.settings) { mutableStateMapOf<String, String>() }
    var newKey by remember(s.group, s.settings) { mutableStateOf("") }
    var newValue by remember(s.group, s.settings) { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val editable = ready && s.canPublish
    val changes = edits.filter { (k, v) -> s.settings[k] != v && (v.isNotBlank() || s.settings.containsKey(k)) }
    LaunchedEffect(s.completed) { confirm = false }
    Column(Modifier.fillMaxSize().then(Modifier), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.lg)) {
        androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(SchoolOSSpace.screen),
            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.lg)) {
            item {
                SchoolOSFormSection("Settings group", description = "Pick a delivery channel or type a group name your school uses.") {
                    SchoolOSChoiceChips(listOf("EMAIL", "SMS", "WHATSAPP").map { it to it }, group, { group = it; vm.loadSettings(it) }, enabled = ready)
                    SchoolOSTextField(group, { group = it.trim() }, "Group name", enabled = ready, supportingText = "Letters, numbers, dots, dashes and underscores.")
                    SchoolOSCenteredAction {
                        SchoolOSOutlinedButton(onClick = { vm.loadSettings(group) }, enabled = ready && isValidSettingGroup(group)) { Text("Load settings") }
                    }
                }
            }
            if (!s.canPublish) item {
                Text("You can view these settings. Changing them or sending a test email needs permission to publish announcements.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                SchoolOSFormSection("${s.group} configuration", description = "Only the values you change are sent. Secret values stay hidden.") {
                    if (s.settings.isEmpty() && s.settingsLoaded && !s.loading) Text("No saved values for this group yet. Add one below.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    s.settings.keys.sorted().forEach { key ->
                        val secret = sensitiveKey.containsMatchIn(key)
                        SchoolOSTextField(edits[key] ?: s.settings[key].orEmpty(), { edits[key] = it }, key, enabled = editable,
                            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None)
                    }
                    edits.keys.filter { it !in s.settings }.sorted().forEach { key ->
                        SchoolOSTextField(edits[key].orEmpty(), { edits[key] = it }, "$key (new)", enabled = editable)
                    }
                }
            }
            item {
                SchoolOSFormSection("Add a setting") {
                    SchoolOSTextField(newKey, { newKey = it.trim() }, "Setting name", enabled = editable)
                    SchoolOSTextField(newValue, { newValue = it }, "Value", enabled = editable)
                    SchoolOSCenteredAction {
                        SchoolOSOutlinedButton(onClick = { edits[newKey] = newValue; newKey = ""; newValue = "" },
                            enabled = editable && newKey.isNotBlank() && newKey !in s.settings) { Text("Add to this group") }
                    }
                }
            }
            item {
                SchoolOSCenteredAction {
                    SchoolOSButton(onClick = { confirm = true }, enabled = editable && changes.isNotEmpty() && isValidSettingGroup(s.group)) {
                        Text(if (changes.isEmpty()) "No changes to save" else "Save ${changes.size} change${if (changes.size == 1) "" else "s"}")
                    }
                    SchoolOSOutlinedButton(onClick = onTestEmail, enabled = editable) {
                        SchoolOSButtonIcon(Icons.Default.Email, null); Spacer(Modifier.width(SchoolOSSpace.sm)); Text("Send test email")
                    }
                }
            }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { if (!s.busy) confirm = false },
        title = { Text("Save ${s.group} settings?") },
        text = { Text("These values change how this school's ${s.group} notifications are delivered:\n\n" + changes.keys.sorted().joinToString("\n") { "• $it" }) },
        dismissButton = { SchoolOSTextButton(onClick = { confirm = false }, enabled = !s.busy) { Text("Cancel") } },
        confirmButton = { SchoolOSButton(onClick = { vm.saveSettings(s.group, changes.toMap()) }, enabled = !s.busy) { Text(if (s.busy) "Saving…" else "Save") } })
}

@Composable
private fun SendAlertForm(s: NotifyAdminState, vm: NotifyAdminViewModel, onClose: () -> Unit) {
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var toUser by remember { mutableStateOf(false) }
    var role by remember { mutableStateOf("") }
    var person by remember { mutableStateOf<CommChoice?>(null) }
    var picker by remember { mutableStateOf(false) }
    var review by remember { mutableStateOf(false) }
    val audienceOk = if (toUser) person != null else role.isNotBlank()
    SchoolOSFormContainer("Send alert", onClose, { review = true },
        valid = title.isNotBlank() && message.isNotBlank() && audienceOk && !s.loading, changed = title.isNotBlank() || message.isNotBlank(),
        busy = s.busy, error = s.error, saveLabel = "Review & send") {
        SchoolOSFormSection("Message") {
            SchoolOSTextField(title, { title = it }, "Title *")
            SchoolOSTextField(message, { message = it }, "Message *", singleLine = false, maxLines = 6)
        }
        SchoolOSFormSection("Who should get it?") {
            SchoolOSChoiceField("Audience", listOf(false to "A role", true to "One person"), toUser, { toUser = it })
            if (toUser) {
                Text(person?.label ?: "No one chosen yet", style = MaterialTheme.typography.bodyMedium)
                SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = { picker = true; vm.users("") }, enabled = !s.busy) { Text("Choose a person") } }
            } else {
                SchoolOSDropdownField("Role *", role, s.roles.map { it.id to it.label }, { role = it }, enabled = !s.busy)
            }
        }
    }
    if (picker) SchoolOSSheet("Choose a person", { picker = false }) {
        var query by remember { mutableStateOf("") }
        SchoolOSSearchBar(query, { query = it }, "Search name or email", onSearch = { vm.users(query) }, enabled = !s.loading)
        if (s.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        s.users.forEach { choice -> SchoolOSListRow(choice.label, onClick = { person = choice; picker = false }) }
        if (s.users.isEmpty() && !s.loading) Text("No people found. Try another search.", style = MaterialTheme.typography.bodySmall)
        if (s.usersMore) SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = { vm.users(s.userSearch, true) }, enabled = !s.loading) { Text("Load more") } }
    }
    if (review) AlertDialog(onDismissRequest = { if (!s.busy) review = false },
        title = { Text("Send this alert?") },
        text = { Text("To: " + (if (toUser) person?.label.orEmpty() else "Role: $role") + "\n\n$title\n\n$message") },
        dismissButton = { SchoolOSTextButton(onClick = { review = false }, enabled = !s.busy) { Text("Back") } },
        confirmButton = {
            SchoolOSButton(onClick = { review = false; vm.send(title, message, if (toUser) null else role, if (toUser) person?.id else null) }, enabled = !s.busy) { Text("Send") }
        })
}
