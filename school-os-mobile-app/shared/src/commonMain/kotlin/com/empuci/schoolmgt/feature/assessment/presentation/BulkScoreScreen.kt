package com.empuci.schoolmgt.feature.assessment.presentation

import androidx.compose.material3.MaterialTheme
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.empuci.schoolmgt.core.ui.components.SchoolOSDesign
import com.empuci.schoolmgt.core.ui.components.SchoolOSPanel
import com.empuci.schoolmgt.feature.assessment.domain.subjectLabel

/** Uses the official Excel template; never uploads on screen open or reconnect. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
internal fun BulkScoreScreen(
    vm: AssessmentViewModel,
    assessments: AssessmentState,
    bulk: BulkGradeState,
    onBack: () -> Unit
) {
    SchoolOSNavigationDraftGuard(bulk.fileBytes != null && bulk.result == null, bulk.busy)
    val currentSection = bulk.sections.firstOrNull { it.id == bulk.sectionId }
    val names = remember(assessments.subjects) {
        assessments.subjects.mapNotNull { s -> s.id?.let { it to s.name.orEmpty() } }.toMap()
    }
    val available = assessments.rules.filter { rule ->
        currentSection != null && (rule.classId == null || rule.classId == currentSection.classId) && rule.locked &&
            assessments.terms.any { it.id == rule.termId && it.status == "ACTIVE" }
    }.sortedWith(compareBy({ subjectLabel(it, names) }, { it.sequence }, { it.name }))
    val rule = available.firstOrNull { it.id == bulk.ruleId }
    val canUpload = vm.hasBulkScoreAccess()
    var confirmUpload by remember(bulk.sectionId, bulk.ruleId, bulk.fileName) { mutableStateOf(false) }
    BackHandler { if (!bulk.busy) onBack() }

    if (confirmUpload && currentSection != null && rule != null && bulk.fileBytes != null) {
        AlertDialog(
            onDismissRequest = { confirmUpload = false },
            title = { Text("Upload this score sheet?") },
            text = {
                Text("Upload ${bulk.fileName.orEmpty()} for ${currentSection.className.orEmpty()} - " +
                    "${currentSection.name.orEmpty()}, ${rule.name} (${subjectLabel(rule, names)})? " +
                    "The server can REPLACE existing scores in this register. Check the spreadsheet " +
                    "and confirm you are authorized to change these marks. The upload cannot safely be retried after a timeout.")
            },
            confirmButton = { SchoolOSTextButton(onClick = {
                confirmUpload = false
                vm.uploadBulkSheet()
            }) { Text("Upload scores") } },
            dismissButton = { SchoolOSTextButton(onClick = { confirmUpload = false }) { Text("Review file") } }
        )
    }

    SchoolOSScreen("Bulk grading", onBack = { if (!bulk.busy) onBack() }, subtitle = "One class, one assessment at a time") { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SchoolOSHeroCard {
                    Text("GRADING WORKSPACE", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text("Upload marks with confidence.",
                        fontWeight = FontWeight.Bold, fontSize = 23.sp)
                    Text("Download the school template, complete it, and upload once after reviewing.",
                        fontSize = 13.sp)
                }
            }
            if (!canUpload) item {
                SchoolOSPanel(background = LocalSchoolOSStatus.current.warning, modifier = Modifier.fillMaxWidth()) {
                    Text("Bulk grading access required", color = LocalSchoolOSStatus.current.onWarning, fontWeight = FontWeight.Bold)
                    Text("This campus requires SCORE_UPLOAD, ASSESSMENT_VIEW and CLASS_SECTION_VIEW. " +
                        "Ask an administrator to review your role assignment.", color = LocalSchoolOSStatus.current.onWarning, fontSize = 13.sp)
                }
            }
            item {
                SchoolOSPanel(modifier = Modifier.fillMaxWidth()) {
                    Text("1  Choose a register", color = SchoolOSDesign.Navy,
                        fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    BulkGradeChoice(
                        "Class section",
                        currentSection?.let { "${it.className.orEmpty()} - ${it.name.orEmpty()}" } ?: "Choose a class section",
                        bulk.sections.mapNotNull { s -> s.id?.let { id -> id to "${s.className.orEmpty()} - ${s.name.orEmpty()}" } },
                        canUpload && !bulk.busy, vm::chooseBulkSection
                    )
                    if (currentSection != null) BulkGradeChoice(
                        "Assessment item",
                        rule?.let { "${it.name} - ${subjectLabel(it, names)}" } ?: "Choose assessment item",
                        available.map { it.id to "${it.name} - ${subjectLabel(it, names)} (max ${it.maxScore})" },
                        canUpload && !bulk.busy, vm::chooseBulkRule
                    )
                    if (currentSection != null && available.isEmpty()) {
                        Text("No confirmed assessment items were loaded for this class and active term.",
                            color = SchoolOSDesign.Muted, fontSize = 13.sp)
                        if (assessments.hasMore) SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = vm::loadMore, enabled = !assessments.loadingMore) { Text(if (assessments.loadingMore) "Loading..." else "Load more grading rules") } }
                    }
                }
            }
            if (rule != null) {
                item {
                    SchoolOSPanel(modifier = Modifier.fillMaxWidth()) {
                        Text("2  Get the official template", color = SchoolOSDesign.Navy,
                            fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("Only edit the score column. Do not change student IDs or sheet structure.",
                            color = SchoolOSDesign.Muted, fontSize = 13.sp)
                        SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = vm::downloadBulkTemplate, modifier = Modifier, enabled = !bulk.busy && canUpload) {
                            Text("Download Excel template")
                        } }
                        if (bulk.template != null) {
                            Text("Template ready. Use Save to device below.", color = SchoolOSDesign.MintText, fontSize = 12.sp)
                        }
                    }
                }
                item {
                    SchoolOSPanel(modifier = Modifier.fillMaxWidth()) {
                        Text("3  Choose completed Excel file", color = SchoolOSDesign.Navy,
                            fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        BulkGradePlatformFiles(
                            enabled = !bulk.busy && canUpload,
                            template = bulk.template,
                            onFilePicked = vm::onBulkFilePicked,
                            onError = vm::onBulkFileError,
                            onSaved = { vm.clearBulkMessage() }
                        )
                        Text(bulk.fileName?.let { "Selected: $it" } ?: "No spreadsheet selected yet.",
                            color = SchoolOSDesign.Muted, fontSize = 12.sp)
                        Text("Excel (.xlsx / .xls), maximum 8 MB. Online upload only.",
                            color = SchoolOSDesign.Muted, fontSize = 12.sp)
                    }
                }
                item {
                    SchoolOSPanel(background = LocalSchoolOSStatus.current.warning, modifier = Modifier.fillMaxWidth()) {
                        Text("Please check before uploading", color = LocalSchoolOSStatus.current.onWarning, fontWeight = FontWeight.Bold)
                        Text("The server may overwrite existing score values. Blank score cells are skipped; " +
                            "an accepted upload is not the same as submitting draft scores. " +
                            "If the request fails or times out, verify the server data before trying again.",
                            color = LocalSchoolOSStatus.current.onWarning, fontSize = 13.sp)
                    }
                }
                item {
                    SchoolOSCenteredAction { SchoolOSButton(onClick = { confirmUpload = true }, enabled = canUpload && !bulk.busy && !bulk.uncertain && bulk.fileBytes != null, modifier = Modifier) {
                        if (bulk.busy) {
                            CircularProgressIndicator(strokeWidth = 2.dp)
                            Spacer(Modifier.width(SchoolOSSpace.sm))
                        }
                        Text("Review and upload scores")
                    } }
                }
            }
            if (bulk.busy) item {
                Text("Contacting the school server...", color = SchoolOSDesign.Muted, fontSize = 13.sp)
            }
            if (bulk.error != null) item {
                SchoolOSPanel(background = LocalSchoolOSStatus.current.error, modifier = Modifier.fillMaxWidth()) {
                    Text("Action needed", color = LocalSchoolOSStatus.current.onError, fontWeight = FontWeight.Bold)
                    Text(bulk.error, color = LocalSchoolOSStatus.current.onError, fontSize = 13.sp)
                    if (bulk.uncertain) Text("Uploads are not automatically retried. Confirm each student's server score first.",
                        color = LocalSchoolOSStatus.current.onError, fontSize = 12.sp)
                    SchoolOSIconAction(onClick = vm::clearBulkMessage, description = "Dismiss message", icon = Icons.Filled.Close)
                }
            }
            if (bulk.result != null) item {
                SchoolOSPanel(background = SchoolOSDesign.SoftMint, modifier = Modifier.fillMaxWidth()) {
                    Text("Server response", color = SchoolOSDesign.MintText, fontWeight = FontWeight.Bold)
                    Text(bulk.result, color = SchoolOSDesign.MintText, fontSize = 13.sp)
                    Text("Review rejected rows and verify saved marks on the server before re-uploading.",
                        color = SchoolOSDesign.MintText, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun BulkGradeChoice(
    label: String, selected: String, items: List<Pair<String, String>>,
    enabled: Boolean, onChoose: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, fontSize = 12.sp, color = SchoolOSDesign.Muted)
        SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = { expanded = true }, enabled = enabled && items.isNotEmpty(), modifier = Modifier) {
            Text(selected, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            items.forEach { (id, name) ->
                DropdownMenuItem(text = { Text(name, maxLines = 2) }, onClick = {
                    expanded = false
                    onChoose(id)
                })
            }
        }
    }
}
