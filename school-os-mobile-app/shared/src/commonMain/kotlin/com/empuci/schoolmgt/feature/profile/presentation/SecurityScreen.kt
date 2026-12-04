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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SecurityRoute(onBack: () -> Unit, vm: SecurityViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    SecurityScreen(state, onBack, vm)
}

@Composable
private fun SecurityScreen(state: SecurityState, onBack: () -> Unit, vm: SecurityViewModel) {
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmCode by remember { mutableStateOf("") }
    var disablePassword by remember { mutableStateOf("") }
    var disableCode by remember { mutableStateOf("") }
    var regenCode by remember { mutableStateOf("") }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        SchoolOSTopBar("Security", leading = { SchoolOSIconAction(onClick = onBack, description = "Back", icon = Icons.AutoMirrored.Filled.ArrowBack) }, actions = { SchoolOSIconAction(onClick = vm::refresh, enabled = !state.loading && !state.busy, description = "Refresh", icon = Icons.Default.Refresh) })
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(SchoolOSSpace.lg), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            state.notice?.let { item { AssistChip(onClick = vm::clearNotice, label = { Text(it) }) } }
            state.error?.let { item { SchoolOSErrorBanner(it) } }
            if (state.loading || state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }

            item { SchoolOSSectionHeading("Change password", "Update your account password") }
            item { OutlinedTextField(currentPassword, { currentPassword = it }, label = { Text("Current password") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation()) }
            item { OutlinedTextField(newPassword, { newPassword = it }, label = { Text("New password") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation()) }
            item { SchoolOSButton(onClick = { vm.changePassword(currentPassword, newPassword); currentPassword=""; newPassword="" }, enabled = !state.busy && currentPassword.isNotBlank() && newPassword.length >= 8) { Text("Change password") } }

            item { SchoolOSSectionHeading("Two-factor authentication", "Protect your account with an authenticator app") }
            val status = state.status
            if (status == null && !state.loading) {
                item { Text("2FA status unavailable.", style = MaterialTheme.typography.bodySmall) }
            } else if (status != null) {
                item { SchoolOSListRow(if (status.enabled) "2FA enabled" else "2FA not enabled", listOfNotNull(if (status.pendingEnrollment) "Enrollment pending" else null, "Recovery codes remaining: ${status.recoveryCodesRemaining}").joinToString(" · "), icon = Icons.Default.Security) }
                if (!status.enabled) {
                    item { SchoolOSOutlinedButton(onClick = vm::setup, enabled = !state.busy) { Text("Start 2FA setup") } }
                }
            }

            val setup = state.setup
            if (setup != null) {
                item { SchoolOSSectionHeading("Finish setup", "Scan the QR code or enter the secret manually, then confirm.") }
                setup.otpauthUri?.let { uri ->
                    item { androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) { com.empuci.schoolmgt.core.ui.components.SchoolOSQrCode(uri, size = 200.dp) } }
                }
                setup.account?.let { item { SchoolOSKeyValueRow("Account", it) } }
                setup.secret?.let { item { OutlinedTextField(it, {}, label = { Text("Secret (manual entry)") }, modifier = Modifier.fillMaxWidth(), readOnly = true) } }
                setup.otpauthUri?.let { item { OutlinedTextField(it, {}, label = { Text("otpauth URI") }, modifier = Modifier.fillMaxWidth(), readOnly = true) } }
                item { OutlinedTextField(confirmCode, { confirmCode = it }, label = { Text("6-digit code") }, modifier = Modifier.fillMaxWidth(), singleLine = true) }
                item { SchoolOSButton(onClick = { vm.confirm(confirmCode); confirmCode="" }, enabled = !state.busy && confirmCode.isNotBlank()) { Text("Confirm and enable 2FA") } }
            }

            if (state.recoveryCodes.isNotEmpty()) {
                item { SchoolOSSectionHeading("Recovery codes", "Save these now. They are shown only once.") }
                items(state.recoveryCodes) { code -> SchoolOSListRow(code, "Recovery code", icon = Icons.Default.Security) }
            }

            if (status?.enabled == true) {
                item { SchoolOSSectionHeading("Regenerate recovery codes", "Requires a current authenticator/recovery code") }
                item { OutlinedTextField(regenCode, { regenCode = it }, label = { Text("Current code") }, modifier = Modifier.fillMaxWidth(), singleLine = true) }
                item { SchoolOSOutlinedButton(onClick = { vm.regenerateRecoveryCodes(regenCode); regenCode="" }, enabled = !state.busy && regenCode.isNotBlank()) { Text("Regenerate codes") } }

                item { SchoolOSSectionHeading("Disable 2FA", "Requires your password and a current code") }
                item { OutlinedTextField(disablePassword, { disablePassword = it }, label = { Text("Password") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation()) }
                item { OutlinedTextField(disableCode, { disableCode = it }, label = { Text("Current code") }, modifier = Modifier.fillMaxWidth(), singleLine = true) }
                item { SchoolOSOutlinedButton(onClick = { vm.disable(disablePassword, disableCode); disablePassword=""; disableCode="" }, enabled = !state.busy && disablePassword.isNotBlank() && disableCode.isNotBlank()) { Text("Disable 2FA") } }
            }
        }
    }
}
