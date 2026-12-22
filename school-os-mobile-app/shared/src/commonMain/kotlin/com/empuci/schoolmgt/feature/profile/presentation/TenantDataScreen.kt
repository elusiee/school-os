package com.empuci.schoolmgt.feature.profile.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun TenantDataRoute(onBack: () -> Unit, vm: TenantDataViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    TenantDataScreen(state, onBack, vm)
}

@Composable
private fun TenantDataScreen(state: TenantDataState, onBack: () -> Unit, vm: TenantDataViewModel) {
    var confirmSlug by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        SchoolOSTopBar("Data & privacy", leading = { SchoolOSIconAction(onClick = onBack, description = "Back", icon = Icons.AutoMirrored.Filled.ArrowBack) }, actions = { SchoolOSIconAction(onClick = vm::refresh, enabled = !state.loading && !state.busy, description = "Refresh", icon = Icons.Default.Refresh) })
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(SchoolOSSpace.lg), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            state.notice?.let { item { AssistChip(onClick = vm::clearNotice, label = { Text(it) }) } }
            state.error?.let { item { SchoolOSErrorBanner(it) } }
            if (state.loading || state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }

            item { SchoolOSSectionHeading("School data exports", "Request and review school data export archives") }
            item { SchoolOSButton(onClick = vm::requestExport, enabled = !state.busy) { Text("Request export") } }
            state.downloadedExport?.let { file ->
                item {
                    com.empuci.schoolmgt.feature.reports.ReportFileActions(
                        file = file,
                        enabled = !state.busy,
                        onBusy = {},
                        onError = {},
                        onSaved = { vm.clearDownloadedExport() }
                    )
                }
            }
            if (state.exports.isEmpty() && !state.loading) item { Text("No exports yet.", style = MaterialTheme.typography.bodySmall) }
            items(state.exports, key = { it.id ?: (it.createdAt ?: "") }) { ex ->
                SchoolOSListRow(
                    ex.fileName ?: "Export",
                    listOfNotNull(ex.status, ex.createdAt?.take(19), ex.sizeBytes?.let { "$it bytes" }).joinToString(" · "),
                    icon = Icons.Default.Security,
                    trailing = if (ex.downloadable && ex.id != null) ({
                        TextButton(onClick = { vm.downloadExport(ex) }, enabled = !state.busy) { Text("Download") }
                    }) else null
                )
            }

            item { SchoolOSSectionHeading("reCAPTCHA", "School-level reCAPTCHA setting (platform must also enable it)") }
            val r = state.recaptcha
            if (r != null) {
                item { SchoolOSListRow("School reCAPTCHA", if (r.schoolEnabled) "Enabled" else "Disabled", icon = Icons.Default.Security) }
                item { SchoolOSListRow("Platform reCAPTCHA", if (r.platformEnabled) "Enabled" else "Disabled", icon = Icons.Default.Security) }
                item { SchoolOSListRow("Effective", if (r.active) "Active" else "Inactive", icon = Icons.Default.Security) }
                item { Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                    SchoolOSOutlinedButton(onClick = { vm.setRecaptcha(true) }, enabled = !state.busy) { Text("Enable") }
                    SchoolOSOutlinedButton(onClick = { vm.setRecaptcha(false) }, enabled = !state.busy) { Text("Disable") }
                } }
            } else if (!state.loading) {
                item { Text("reCAPTCHA settings unavailable for this account.", style = MaterialTheme.typography.bodySmall) }
            }

            item { SchoolOSSectionHeading("Delete school data", "Danger zone. Requires slug confirmation, password, and 2FA code if enrolled.") }
            item { OutlinedTextField(confirmSlug, { confirmSlug = it }, label = { Text("Confirm school slug") }, modifier = Modifier.fillMaxWidth(), singleLine = true) }
            item { OutlinedTextField(reason, { reason = it }, label = { Text("Reason (optional)") }, modifier = Modifier.fillMaxWidth()) }
            item { OutlinedTextField(password, { password = it }, label = { Text("Password") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation()) }
            item { OutlinedTextField(code, { code = it }, label = { Text("2FA code (if enabled)") }, modifier = Modifier.fillMaxWidth(), singleLine = true) }
            item { Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                SchoolOSOutlinedButton(onClick = { vm.requestDeletion(confirmSlug, reason, password, code) }, enabled = !state.busy && confirmSlug.isNotBlank() && password.isNotBlank()) { Text("Request deletion") }
                SchoolOSOutlinedButton(onClick = vm::cancelDeletion, enabled = !state.busy) { Text("Cancel deletion") }
            } }
        }
    }
}
