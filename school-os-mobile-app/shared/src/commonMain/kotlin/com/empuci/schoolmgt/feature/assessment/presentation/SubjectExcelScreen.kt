package com.empuci.schoolmgt.feature.assessment.presentation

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

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun SubjectExcelScreen(vm: AssessmentViewModel, assessment: AssessmentState,
    grade: SubjectGradeState, onBack: () -> Unit) {
    val state by vm.subjectExcelState.collectAsStateWithLifecycle()
    SchoolOSNavigationDraftGuard(false, state.busy)
    var confirm by remember { mutableStateOf(false) }
    BackHandler { if (!state.busy) onBack() }
    val ready = grade.verified && grade.eligible?.termActive == true &&
        grade.eligible.assessments.isNotEmpty() && !grade.loading && !grade.saving &&
        "SCORE_UPLOAD" in assessment.permissions
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("Upload subject scores?") },
        text = { Text("Valid cells will be saved even if other cells fail. Blank cells are skipped. Existing drafts may be updated; submitted marks stay protected. Review the complete report afterwards.") },
        confirmButton = { SchoolOSTextButton(onClick = { confirm = false; vm.uploadSubjectWorkbook() }) { Text("Upload") } },
        dismissButton = { SchoolOSTextButton(onClick = { confirm = false }) { Text("Cancel") } })
    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SchoolOSScreenHeader("Subject Excel", onBack = { if (!state.busy) onBack() }, subtitle = "Download, fill and upload scores")
        SchoolOSSectionHeading(listOfNotNull(
            grade.sections.firstOrNull { it.id == grade.sectionId }?.let { "${it.className.orEmpty()} ${it.name.orEmpty()}" },
            assessment.subjects.firstOrNull { it.id == grade.subjectId }?.name,
            assessment.terms.firstOrNull { it.id == grade.termId }?.name
        ).joinToString(" · "), "Spreadsheet score entry for this class, subject and term.")
        Text("Use a fresh subject template. Fill score cells only; keep the hidden sheets and assessment mapping intact. Only .xlsx files up to 10 MB are accepted.")
        if (!ready) Text(if (grade.eligible?.termActive == false) "This term is closed. Excel score entry is unavailable."
            else "Choose a class section, subject and active term with confirmed assessments in the markbook first.")
        val unconfirmed = grade.eligible?.unconfirmedCount ?: 0
        if (unconfirmed > 0)
            Text("$unconfirmed assessment(s) are not confirmed yet and cannot receive scores.")
        if (grade.edits.isNotEmpty()) Text("Save your markbook drafts before uploading a spreadsheet.")
        SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = vm::downloadSubjectWorkbook, enabled = ready && !state.busy) {
            Text("Download subject template")
        } }
        SchoolOSCenteredAction { SubjectExcelPlatformFiles(enabled = ready && !state.busy && !state.uncertain,
            template = state.template, onFilePicked = vm::chooseSubjectWorkbook,
            onError = vm::subjectExcelError) }
        state.fileName?.let { Text("Selected: $it") }
        SchoolOSCenteredAction { SchoolOSButton(onClick = { confirm = true }, enabled = ready && !state.busy && !state.uncertain &&
            state.bytes != null && grade.edits.isEmpty()) { Text("Upload filled template") } }
        if (state.busy) {
            if (state.uploading) {
                val total = state.total
                if (total != null && total > 0) {
                    val fraction = (state.sent.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                    Text(if (state.sent >= total) "Upload transferred. Processing results…"
                        else "Uploading: ${(fraction * 100).toInt()}%")
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text("Uploading… ${state.sent} bytes transferred")
                }
                Text("Keep this screen open until the report appears.")
            } else { LinearProgressIndicator(Modifier.fillMaxWidth()); Text("Downloading template…") }
        }
        state.error?.let { SchoolOSErrorBanner(it) }
        if (state.uncertain) {
            Text("The server may have saved some scores. Review them before choosing a spreadsheet again.")
            SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = vm::reviewSubjectWorkbookScores) { Text("Review server scores") } }
        }
        state.report?.let {
            Text("Upload report", style = MaterialTheme.typography.titleMedium)
            SchoolOSPlainCard { Column(Modifier.padding(SchoolOSSpace.lg)) { SelectionContainerReport(it) } }
            Text("Server scores are refreshed in the markbook. Check rejection details before another upload.")
        }
    }
}

@Composable
private fun SelectionContainerReport(report: String) {
    androidx.compose.foundation.text.selection.SelectionContainer {
        Text(report, modifier = Modifier.fillMaxWidth())
    }
}
