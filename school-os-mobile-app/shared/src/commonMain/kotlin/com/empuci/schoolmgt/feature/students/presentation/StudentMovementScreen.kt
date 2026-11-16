package com.empuci.schoolmgt.feature.students.presentation

import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.empuci.schoolmgt.feature.students.data.model.StudentDto

private val movementNavy: Color @Composable get() = MaterialTheme.colorScheme.onSurface
private val movementMuted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

@Composable
fun StudentMovementScreen(
    student: StudentDto,
    state: StudentsUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onReloadSections: () -> Unit,
    onTransfer: (String) -> Unit,
    onClearError: () -> Unit
) {
    var chosenSectionId by remember(student.id) { mutableStateOf<String?>(null) }
    var showConfirm by remember(student.id) { mutableStateOf(false) }
    var showSections by remember { mutableStateOf(false) }

    val selected = state.transferSections.firstOrNull { it.id == chosenSectionId }

    if (showConfirm && chosenSectionId != null) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("Confirm student transfer") },
            text = {
                Text("Transfer ${student.displayName} to ${selected?.title ?: "the selected section"}? " +
                    "This will change the student's enrollment. Only continue if the destination is correct.")
            },
            confirmButton = {
                SchoolOSTextButton(onClick = {
                    val target = chosenSectionId
                    showConfirm = false
                    if (target != null) { onClearError(); onTransfer(target) }
                }, enabled = !state.writeBusy) { Text("Confirm transfer") }
            },
            dismissButton = { SchoolOSTextButton(onClick = { showConfirm = false }) { Text("Cancel") } }
        )
    }

    SchoolOSScreen("Transfers & history", onBack = { if (!state.writeBusy) onBack() }, subtitle = student.displayName) { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SchoolOSPlainCard {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Enrollment history", fontWeight = FontWeight.Bold, color = movementNavy, fontSize = 17.sp)
                    if (state.historyLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    state.historyError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                        SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = onRefresh, enabled = !state.historyLoading) { Text("Retry history") } }
                    }
                    if (!state.historyLoading && state.historyError == null && state.history.isEmpty()) {
                        Text("No enrollment history returned.", color = movementMuted)
                    }
                    state.history.forEachIndexed { index, item ->
                        if (index > 0) HorizontalDivider()
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.sectionName ?: "Section not specified", color = movementNavy,
                                fontWeight = FontWeight.Medium)
                            item.sessionName?.let { Text(it, color = movementMuted, fontSize = 13.sp) }
                            item.transferredAt?.let { Text("Recorded: $it", color = movementMuted, fontSize = 12.sp) }
                        }
                    }
                    SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = onRefresh, enabled = !state.historyLoading && !state.writeBusy) {
                        Text("Refresh history")
                    } }
                }
            }
            if (state.canTransfer) {
                SchoolOSPlainCard {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Transfer student", fontWeight = FontWeight.Bold, color = movementNavy, fontSize = 17.sp)
                        Text("Choose a class section in the selected campus. The server will verify that the move is allowed.",
                            color = movementMuted, fontSize = 13.sp)
                        if (state.transferChoicesLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        state.transferChoicesError?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                            SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = onReloadSections) { Text("Retry sections") } }
                        }
                        SchoolOSDropdownField("Destination class section", selected?.title.orEmpty(),
                            state.transferSections.mapNotNull { section -> section.id?.let { it to section.title.ifBlank { "Unnamed section" } } },
                            { chosenSectionId = it },
                            enabled = !state.writeBusy && !state.transferChoicesLoading && state.transferSections.isNotEmpty())
                        if (state.transferSections.isEmpty() && !state.transferChoicesLoading && state.transferChoicesError == null) {
                            Text("No active class sections available in this campus.", color = movementMuted)
                        }
                        state.writeError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        state.writeMessage?.takeIf { it.contains("transferred") }?.let {
                            Text(it, color = LocalSchoolOSStatus.current.onSuccess, fontWeight = FontWeight.Medium)
                        }
                        SchoolOSCenteredAction { SchoolOSButton(onClick = { showConfirm = true }, enabled = chosenSectionId != null && !state.writeBusy && !state.transferChoicesLoading, modifier = Modifier) {
                            if (state.writeBusy) CircularProgressIndicator(Modifier.size(SchoolOSSize.buttonIcon), strokeWidth = 2.dp)
                            else Text("Transfer student")
                        } }
                    }
                }
            } else {
                Text("Transfers require Student Update permission in a selected campus.",
                    color = movementMuted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
