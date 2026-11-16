package com.empuci.schoolmgt.feature.legal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import org.koin.compose.viewmodel.koinViewModel

private fun shortDate(iso: String?) = iso?.replace('T', ' ')?.take(16).orEmpty()

/** Legal & privacy: documents, acceptances and privacy requests. Works signed in (Profile) or signed out (sign-in screen). */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun LegalRoute(onBack: () -> Unit, vm: LegalViewModel = koinViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    BackHandler { if (s.busy) Unit else if (s.open != null) vm.closeDocument() else onBack() }
    LaunchedEffect(s.notice) { s.notice?.let { snackbar.showSnackbar(it); vm.clearNotice() } }
    LaunchedEffect(tab, s.signedIn) { if (tab == 1 && s.signedIn && s.acceptances.isEmpty()) vm.loadAcceptances() }

    val document = s.open
    if (document != null) {
        DocumentView(document, s, vm)
        return
    }
    SchoolOSScreen("Legal & privacy", onBack = { if (!s.busy) onBack() }, subtitle = "Terms, privacy and your data rights",
        actions = { SchoolOSIconAction(onClick = vm::load, enabled = !s.loading && !s.busy, description = "Refresh", icon = Icons.Default.Refresh) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SchoolOSChoiceChips(listOf(0 to "Documents") + (if (s.signedIn) listOf(1 to "My acceptances") else emptyList()) + listOf(2 to "Privacy request"),
                tab, { tab = it }, Modifier.padding(horizontal = SchoolOSSpace.screen, vertical = SchoolOSSpace.sm))
            if (s.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            s.error?.let { SchoolOSErrorBanner(it, Modifier.padding(horizontal = SchoolOSSpace.screen, vertical = SchoolOSSpace.sm)) }
            when (if (!s.signedIn && tab == 1) 0 else tab) {
                0 -> Documents(s, vm)
                1 -> Acceptances(s, vm)
                else -> PrivacyRequest(s, vm)
            }
        }
    }
}

@Composable
private fun Documents(s: LegalState, vm: LegalViewModel) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(SchoolOSSpace.screen), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
        if (s.pending.isNotEmpty()) item {
            SchoolOSStateCard("Action needed", "${s.pending.size} document${if (s.pending.size == 1) "" else "s"} waiting for your acceptance. Open one below to review and accept it.")
        }
        if (s.documents.isEmpty() && !s.loading && s.error == null) item {
            SchoolOSEmptyState("No documents published", "Terms and policies will appear here when they are published.")
        }
        items(s.documents, key = { it.key }) { d ->
            val requirement = s.requirements.firstOrNull { it.documentKey == d.key }
            SchoolOSListRow(d.title, listOfNotNull(d.versionLabel?.let { "Version $it" }, d.effectiveDate?.let { "Effective $it" }, d.category).joinToString(" · ").ifBlank { null },
                onClick = { vm.openDocument(d.key) },
                trailing = {
                    when {
                        requirement?.pending == true -> SchoolOSStatusPill("Action needed", SchoolOSStatus.Warning)
                        requirement?.accepted == true -> SchoolOSStatusPill("Accepted", SchoolOSStatus.Success)
                        else -> Unit
                    }
                })
        }
    }
}

@Composable
private fun DocumentView(document: LegalDocument, s: LegalState, vm: LegalViewModel) {
    val requirement = s.requirements.firstOrNull { it.documentKey == document.summary.key }
    SchoolOSScreen(document.summary.title, onBack = { if (!s.busy) vm.closeDocument() },
        subtitle = listOfNotNull(document.summary.versionLabel?.let { "Version $it" }, document.summary.effectiveDate?.let { "Effective $it" }).joinToString(" · ").ifBlank { null }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            s.error?.let { SchoolOSErrorBanner(it, Modifier.padding(SchoolOSSpace.screen)) }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(SchoolOSSpace.screen)) {
                Text(legalPlainText(document.format, document.content).ifBlank { "This document has no text." }, style = MaterialTheme.typography.bodyMedium)
            }
            if (requirement != null) SchoolOSStickyActionBar(
                if (requirement.accepted) "Accepted ${shortDate(requirement.acceptedAt)}" else "I accept",
                { vm.accept(requirement) }, enabled = requirement.pending, busy = s.busy, onCancel = null)
        }
    }
}

@Composable
private fun Acceptances(s: LegalState, vm: LegalViewModel) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(SchoolOSSpace.screen), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
        if (s.acceptances.isEmpty() && !s.loading) item { SchoolOSEmptyState("Nothing accepted yet", "Documents you accept are recorded here.") }
        items(s.acceptances, key = { it.id.ifBlank { it.title + it.acceptedAt } }) { a ->
            SchoolOSListRow(a.title, listOfNotNull(a.versionLabel?.let { "Version $it" }, a.scope?.lowercase(), shortDate(a.acceptedAt).ifBlank { null }).joinToString(" · ").ifBlank { null })
        }
        if (s.acceptMore) item { SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = vm::moreAcceptances, enabled = !s.loading) { Text("Load more") } } }
    }
}

@Composable
private fun PrivacyRequest(s: LegalState, vm: LegalViewModel) {
    var type by remember { mutableStateOf("ACCESS") }
    var relationship by remember { mutableStateOf("PARENT") }
    var details by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var school by remember { mutableStateOf("") }
    LaunchedEffect(s.completed) { details = "" }
    val validPublic = runCatching { publicRequestBody(name, email, phone, school, relationship, type, details) }.isSuccess
    val valid = if (s.signedIn) details.trim().length <= 4000 else validPublic
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(SchoolOSSpace.screen), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.lg)) {
        s.receipt?.let { r ->
            SchoolOSCard {
                Text("Request received", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(SchoolOSSpace.sm))
                Text(r.message ?: "We will respond within the legal time limit.", style = MaterialTheme.typography.bodyMedium)
                r.reference?.let { Text("Reference: $it", style = MaterialTheme.typography.labelLarge) }
                r.dueAt?.let { Text("Reply due by ${shortDate(it)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = vm::clearReceipt) { Text("Send another request") } }
            }
        }
        if (s.receipt == null) {
            SchoolOSFormSection("What do you need?", description = "Ask the school to give you, correct, move or delete the personal data it holds about you.") {
                SchoolOSDropdownField("Request type *", requestTypeLabel(type), REQUEST_TYPES, { type = it }, enabled = !s.busy)
                SchoolOSChoiceField("Your relationship to the school", RELATIONSHIPS, relationship, { relationship = it }, enabled = !s.busy)
                SchoolOSTextField(details, { details = it }, "Details", singleLine = false, maxLines = 6, enabled = !s.busy,
                    supportingText = "${details.trim().length}/4000. Say which records or period this is about.")
            }
            if (!s.signedIn) SchoolOSFormSection("Your contact details", description = "So the school can verify and answer you.") {
                SchoolOSTextField(name, { name = it }, "Full name *", enabled = !s.busy)
                SchoolOSTextField(email, { email = it }, "Email *", enabled = !s.busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                SchoolOSTextField(phone, { phone = it }, "Phone", enabled = !s.busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                SchoolOSTextField(school, { school = it }, "School name", enabled = !s.busy)
            }
            SchoolOSCenteredAction {
                SchoolOSButton(onClick = {
                    if (s.signedIn) vm.submitOwn(type, relationship, details) else vm.submitPublic(name, email, phone, school, relationship, type, details)
                }, enabled = !s.busy && valid) { Text(if (s.busy) "Sending…" else "Send request") }
            }
        }
    }
}
