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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.empuci.schoolmgt.core.ui.components.SchoolOSDesign
import com.empuci.schoolmgt.core.ui.components.SchoolOSLabelPill
import com.empuci.schoolmgt.core.ui.components.SchoolOSPanel
import com.empuci.schoolmgt.feature.assessment.data.AssessmentRule
import com.empuci.schoolmgt.feature.assessment.domain.subjectLabel

/** Phase 4.1B: online-only drafts, explicit submission, no blind retry on uncertain saves. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
internal fun TeacherScoreScreen(
    vm: AssessmentViewModel,
    assessments: AssessmentState,
    scores: ScoreEntryState,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val section = scores.sections.firstOrNull { it.id == scores.selectedSectionId }
    val subjects = remember(assessments.subjects) {
        assessments.subjects.mapNotNull { s -> s.id?.let { it to s.name.orEmpty() } }.toMap()
    }
    val matching = assessments.rules.filter { r ->
        section != null && section.classId != null && (r.classId == null || r.classId == section.classId) && r.locked &&
            assessments.terms.any { term -> term.id == r.termId && term.status == "ACTIVE" }
    }.sortedWith(compareBy({ subjectLabel(it, subjects) }, { it.sequence }, { it.name }))
    val selectedRule = matching.firstOrNull { it.id == scores.selectedRuleId }
    val draftScores = remember(scores.selectedSectionId, scores.selectedRuleId) {
        mutableStateMapOf<String, String>()
    }
    SchoolOSNavigationDraftGuard(draftScores.any { (id, value) -> value.isNotBlank() && id !in scores.saved }, scores.busyStudentId != null)
    var pendingSubmit by remember(scores.selectedSectionId, scores.selectedRuleId) { mutableStateOf<String?>(null) }

    if (pendingSubmit != null) AlertDialog(
        onDismissRequest = { pendingSubmit = null },
        title = { Text("Submit this score?") },
        text = { Text("Submitted scores cannot be edited from this teacher screen. Check the mark before submitting.") },
        confirmButton = { SchoolOSTextButton(onClick = {
            val id = pendingSubmit
            pendingSubmit = null
            if (id != null) vm.submitStudentScore(id)
        }) { Text("Submit") } },
        dismissButton = { SchoolOSTextButton(onClick = { pendingSubmit = null }) { Text("Cancel") } }
    )

    SchoolOSScreen("Enter scores", onBack = onBack, subtitle = "Choose a class and assessment") { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SchoolOSHeroCard {
                    Text("TEACHER MARKBOOK", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("A clear place for every mark.",
                        fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Save each mark as a draft. Submit it only when you're ready.",
                        fontSize = 13.sp)
                }
            }
            item {
                SchoolOSPanel(modifier = Modifier.fillMaxWidth()) {
                    Text("Choose register", fontSize = 17.sp, color = SchoolOSDesign.Navy, fontWeight = FontWeight.Bold)
                    DropdownField(
                        "Class section",
                        section?.let { "${it.className.orEmpty()} · ${it.name.orEmpty()}" } ?: "Select a section",
                        scores.sections.mapNotNull { s -> s.id?.let { id -> id to "${s.className.orEmpty()} · ${s.name.orEmpty()}" } },
                        scores.busyStudentId == null,
                        vm::chooseScoreSection
                    )
                    if (section != null) DropdownField(
                        "Assessment item",
                        selectedRule?.let { "${it.name} · ${subjectLabel(it, subjects)}" } ?: "Select assessment item",
                        matching.map { rule -> rule.id to "${rule.name} · ${subjectLabel(rule, subjects)} · Max ${rule.maxScore}" },
                        scores.busyStudentId == null, vm::chooseScoreRule
                    )
                    if (section != null && matching.isEmpty()) {
                        Text("No confirmed assessment items match this class in an active term. Ask an administrator to confirm the grading setup.",
                            color = SchoolOSDesign.Muted, fontSize = 12.sp)
                        if (assessments.hasMore) SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = vm::loadMore, enabled = !assessments.loadingMore) {
                            Text(if (assessments.loadingMore) "Loading..." else "Load more grading rules")
                        } }
                    }
                    Text("Legacy single-assessment entry. Use the Subject markbook for a compact grid with device-local autosave.",
                        color = SchoolOSDesign.Muted, fontSize = 12.sp)
                }
            }
            if (!vm.hasScoreAccess()) item {
                SchoolOSPanel(background = LocalSchoolOSStatus.current.warning, modifier = Modifier.fillMaxWidth()) {
                    Text("Score entry permissions needed", fontWeight = FontWeight.Bold,
                        color = LocalSchoolOSStatus.current.onWarning)
                    Text("This legacy screen needs SCORE_CREATE, ASSESSMENT_VIEW, CLASS_SECTION_VIEW and STUDENT_VIEW. Prefer the Subject markbook for whole-subject score entry.",
                        color = LocalSchoolOSStatus.current.onWarning, fontSize = 13.sp)
                }
            }
            if (scores.loading) item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("Loading class register...", color = SchoolOSDesign.Muted)
                }
            }
            if (scores.error != null) item {
                SchoolOSPanel(background = LocalSchoolOSStatus.current.error, modifier = Modifier.fillMaxWidth()) {
                    Text("Action needed", fontWeight = FontWeight.Bold, color = LocalSchoolOSStatus.current.onError)
                    Text(scores.error.orEmpty(), color = LocalSchoolOSStatus.current.onError, fontSize = 13.sp)
                    SchoolOSIconAction(onClick = vm::dismissScoreMessage, description = "Dismiss", icon = Icons.Filled.Close)
                }
            }
            if (scores.notice != null) item {
                SchoolOSPanel(background = SchoolOSDesign.SoftMint, modifier = Modifier.fillMaxWidth()) {
                    Text(scores.notice.orEmpty(), color = SchoolOSDesign.MintText, fontSize = 13.sp)
                }
            }
            if (selectedRule != null && !scores.loading) {
                item {
                    SchoolOSPanel(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${scores.students.size} students", fontWeight = FontWeight.Bold,
                                    fontSize = 19.sp, color = SchoolOSDesign.Navy)
                                Text("${selectedRule.name} · ${subjectLabel(selectedRule, subjects)}",
                                    fontSize = 12.sp, color = SchoolOSDesign.Muted)
                            }
                            SchoolOSLabelPill("Max ${selectedRule.maxScore}")
                        }
                        Text("${scores.saved.size} saved on server · ${scores.saved.values.count { it.submitted }} submitted",
                            color = SchoolOSDesign.Muted, fontSize = 12.sp)
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SchoolOSOutlinedButton(onClick = vm::reviewExistingScores, enabled = !scores.checkingServerScores && scores.busyStudentId == null) {
                                Text(if (scores.checkingServerScores) "Checking server..." else "Review server scores")
                            }
                        }
                        if (scores.checkingServerScores) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text("Checking saved drafts and submitted marks...", color = SchoolOSDesign.Muted, fontSize = 12.sp)
                            }
                        }
                        if (scores.saved.values.any { !it.submitted } && !vm.canSubmitScore()) {
                            Text("Drafts were found, but this account lacks SCORE_SUBMIT permission. Review Access → role permissions before submitting.",
                                color = LocalSchoolOSStatus.current.onWarning, fontSize = 12.sp)
                        }
                    }
                }
                if (scores.students.isEmpty()) item {
                    SchoolOSPanel(modifier = Modifier.fillMaxWidth()) {
                        Text("No active students found in this section.", color = SchoolOSDesign.Muted)
                    }
                }
                items(scores.students, key = { it.id ?: it.admissionNumber ?: it.displayName }) { student ->
                    val id = student.id ?: return@items
                    val saved = scores.saved[id]
                    val uncertain = id in scores.unconfirmedStudentIds
                    SchoolOSPanel(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(student.displayName, color = SchoolOSDesign.Navy,
                                    fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                Text(student.admissionNumber ?: "Student", color = SchoolOSDesign.Muted, fontSize = 12.sp)
                            }
                            when {
                                saved?.submitted == true -> SchoolOSLabelPill("Submitted")
                                saved != null -> SchoolOSLabelPill("Draft saved")
                                scores.checkingServerScores -> SchoolOSLabelPill("Checking server",
                                    background = MaterialTheme.colorScheme.primaryContainer, foreground = SchoolOSDesign.Blue)
                                uncertain -> SchoolOSLabelPill("Check server",
                                    background = LocalSchoolOSStatus.current.warning, foreground = LocalSchoolOSStatus.current.onWarning)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = saved?.earned ?: draftScores[id].orEmpty(),
                                onValueChange = { if (saved == null && !uncertain) draftScores[id] = it },
                                label = { Text("Score / ${selectedRule.maxScore}", maxLines = 1) },
                                singleLine = true,
                                enabled = saved == null && !uncertain && !scores.checkingServerScores && scores.busyStudentId == null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f)
                            )
                            if (saved == null && !uncertain) SchoolOSIconAction(onClick = { vm.createStudentScore(id, draftScores[id].orEmpty()) }, enabled = !scores.checkingServerScores && scores.busyStudentId == null && !draftScores[id].isNullOrBlank(), description = "Save", icon = Icons.Filled.Save) else if (saved != null && !saved.submitted && vm.canSubmitScore()) {
                                SchoolOSIconAction(onClick = { pendingSubmit = id }, enabled = scores.busyStudentId == null, description = "Submit", icon = Icons.Filled.Send)
                            } else if (saved?.submitted == true) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = "Submitted", tint = SchoolOSDesign.MintText)
                            }
                        }
                        if (uncertain) {
                            SchoolOSIconAction(onClick = vm::reviewExistingScores, enabled = !scores.checkingServerScores && scores.busyStudentId == null, description = "Review server", icon = Icons.Filled.Refresh)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DropdownField(
    label: String, value: String, choices: List<Pair<String, String>>,
    enabled: Boolean, onChoose: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = SchoolOSDesign.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = { expanded = true }, enabled = enabled && choices.isNotEmpty(), modifier = Modifier) { Text(value, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            choices.forEach { (id, name) ->
                DropdownMenuItem(text = { Text(name, maxLines = 2) }, onClick = {
                    expanded = false
                    onChoose(id)
                })
            }
        }
    }
}
