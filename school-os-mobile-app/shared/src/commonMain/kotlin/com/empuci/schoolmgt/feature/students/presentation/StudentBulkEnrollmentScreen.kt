package com.empuci.schoolmgt.feature.students.presentation

import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.empuci.schoolmgt.feature.students.data.model.StudentBulkTemplate

private val bulkInk: Color @Composable get() = MaterialTheme.colorScheme.onSurface
private val bulkGrey: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

@Composable
private fun BulkSelector(
    title: String,
    selected: String,
    values: List<Pair<String, String>>,
    enabled: Boolean,
    onPick: (String) -> Unit
) {
    SchoolOSDropdownField(title, selected, values, onPick, enabled = enabled && values.isNotEmpty())
}

@Composable
fun StudentBulkEnrollmentScreen(
    state: StudentsUiState,
    onBack: () -> Unit,
    onLoadChoices: () -> Unit,
    onChooseSession: (String) -> Unit,
    onDownloadTemplate: () -> Unit,
    onFilePicked: (String, ByteArray) -> Unit,
    onFileError: (String) -> Unit,
    onTemplateSaved: () -> Unit,
    onUpload: (String, String) -> Unit
) {
    var sectionId by remember(state.activeBranchId) { mutableStateOf<String?>(null) }
    var termId by remember(state.activeBranchId) { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }
    val busy = state.bulkBusy || state.bulkTemplateLoading

    LaunchedEffect(Unit) { onLoadChoices() }
    LaunchedEffect(state.selectedSessionId) {
        sectionId = null
        termId = null
    }

    val sections = state.sections.filter {
        it.academicSessionId == state.selectedSessionId && it.id != null && it.isActive != false
    }
    val selectedSection = sections.firstOrNull { it.id == sectionId }
    val selectedTerm = state.terms.firstOrNull { it.id == termId }
    if (confirm && sectionId != null && termId != null) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Import students?") },
            text = { Text("Import ${state.bulkSelectedFileName ?: "the file"} into ${selectedSection?.title ?: "the selected section"}, ${selectedTerm?.name ?: "the selected term"}? This may create multiple student records.") },
            confirmButton = { SchoolOSTextButton(onClick = {
                confirm = false
                onUpload(sectionId!!, termId!!)
            }) { Text("Import") } },
            dismissButton = { SchoolOSTextButton(onClick = { confirm = false }) { Text("Cancel") } }
        )
    }

    SchoolOSScreen("Bulk enrollment", onBack = { if (!state.bulkBusy) onBack() }, subtitle = "Import students from a spreadsheet") { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Import a completed enrollment template into one campus and class section.", color = bulkGrey)
            SchoolOSSectionHeader("Step 1  ·  Get the official template")
            SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = onDownloadTemplate, enabled = !busy && state.canEnroll, modifier = Modifier) {
                Text(if (state.bulkTemplateLoading) "Getting template..." else "Download server template")
            } }
            StudentBulkPlatformButtons(
                canChooseFile = !busy && state.canEnroll,
                template = state.bulkTemplate,
                onFilePicked = onFilePicked,
                onFileError = onFileError,
                onTemplateSaved = onTemplateSaved
            )
            Text("Use the server's template. Don't change column headings. Maximum file size: 8 MB.",
                fontSize = 12.sp, color = bulkGrey)
            Spacer(Modifier.height(SchoolOSSpace.sm))
            SchoolOSSectionHeader("Step 2  ·  Select academic placement")
            if (state.choicesLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.choicesError?.let { error ->
                Text(error, color = MaterialTheme.colorScheme.error)
                SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = onLoadChoices) { Text("Retry") } }
            }
            BulkSelector("Academic session",
                state.sessions.firstOrNull { it.id == state.selectedSessionId }?.name.orEmpty(),
                state.sessions.mapNotNull { it.id?.let { id -> id to (it.name ?: "Session") } },
                !busy && !state.choicesLoading, onChooseSession)
            BulkSelector("Class section", selectedSection?.title.orEmpty(),
                sections.mapNotNull { it.id?.let { id -> id to it.title } },
                !busy && !state.choicesLoading,
                onPick = { sectionId = it })
            BulkSelector("Term", selectedTerm?.name.orEmpty(),
                state.terms.filter { it.status != "ARCHIVED" }.mapNotNull {
                    it.id?.let { id -> id to (it.name ?: "Term") }
                }, !busy && !state.choicesLoading, onPick = { termId = it })
            Spacer(Modifier.height(SchoolOSSpace.sm))
            SchoolOSSectionHeader("Step 3  ·  Choose your completed template")
            if (state.bulkSelectedFileName != null) {
                Text("Selected: ${state.bulkSelectedFileName} (${state.bulkSelectedFileSize / 1024} KB)",
                    fontSize = 13.sp, color = bulkInk)
            } else {
                Text("No file selected yet.", color = bulkGrey, fontSize = 13.sp)
            }
            state.bulkError?.let { SchoolOSErrorBanner(it) }
            state.bulkSuccess?.let {
                SchoolOSLabelPill(it, LocalSchoolOSStatus.current.success, LocalSchoolOSStatus.current.onSuccess)
            }
            if (state.bulkBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
            SchoolOSCenteredAction { SchoolOSButton(onClick = { confirm = true }, modifier = Modifier, enabled = !busy && state.bulkSelectedFileName != null &&
                    sectionId != null && termId != null && state.canEnroll) {
                Text(if (state.bulkBusy) "Importing..." else "Import students")
            } }
            Text("After importing, check the student directory and the server's result for any rejected rows.",
                color = bulkGrey, fontSize = 12.sp)
        }
    }
}
