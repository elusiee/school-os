package com.empuci.schoolmgt.feature.assessment.presentation

import androidx.compose.material3.MaterialTheme
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.backhandler.BackHandler
import com.empuci.schoolmgt.core.ui.components.SchoolOSDesign
import com.empuci.schoolmgt.feature.assessment.data.ExactScore
import com.empuci.schoolmgt.feature.assessment.data.SubjectSavedScore

/**
 * Compact spreadsheet-style subject markbook.
 * Keystrokes are saved to device storage immediately; only Save drafts sends marks to the API.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
internal fun SubjectMarkbookScreen(
    vm: AssessmentViewModel,
    assessmentState: AssessmentState,
    state: SubjectGradeState,
    onBack: () -> Unit
) {
    SchoolOSNavigationDraftGuard(state.edits.isNotEmpty(), state.saving)
    var excelOpen by remember { mutableStateOf(false) }
    if (excelOpen) {
        SubjectExcelScreen(vm, assessmentState, state, onBack = { excelOpen = false })
        return
    }
    BackHandler(onBack = onBack)
    var confirmSubmitAll by remember { mutableStateOf(false) }
    var manageScores by remember { mutableStateOf(false) }
    var scoreTarget by remember { mutableStateOf<SubjectSavedScore?>(null) }
    var deleteTarget by remember { mutableStateOf<SubjectSavedScore?>(null) }

    val confirmed = state.eligible
    val selectedSection = state.sections.firstOrNull { it.id == state.sectionId }
    val selectedSubject = assessmentState.subjects.firstOrNull { it.id == state.subjectId }
    val selectedTerm = assessmentState.terms.firstOrNull { it.id == state.termId }
    val columns = confirmed?.assessments.orEmpty()
    val localCount = state.edits.values.count { it.isNotBlank() }
    val draftCount = state.saved.values.count { !it.submitted }
    val submittedCount = state.saved.values.count { it.submitted }
    val localConflicts = state.edits.keys.any { state.saved[it]?.submitted == true }
    val invalidCount = state.edits.count { (key, value) ->
        if (value.isBlank()) false
        else {
            val assessmentId = key.substringAfter('|', "")
            val max = columns.firstOrNull { it.id == assessmentId }?.maxScore
            val amount = ExactScore.parse(value)
            val maximum = max?.let { ExactScore.parse(it) }
            amount == null || maximum == null || amount > maximum ||
                state.saved[key]?.submitted == true
        }
    }
    val canEdit = state.verified && confirmed?.termActive == true &&
        "SCORE_CREATE" in assessmentState.permissions && !state.loading &&
        !state.saving && !state.uncertain
    val canSave = canEdit && localCount > 0 && invalidCount == 0
    val canSubmit = state.verified && confirmed?.termActive == true &&
        "SCORE_SUBMIT" in assessmentState.permissions && !state.loading &&
        !state.saving && !state.uncertain && localCount == 0 && draftCount > 0

    if (manageScores) SchoolOSSheet("Saved scores", { manageScores = false }) {
        Text("Pick a score to correct it (a reason is required) or delete it. The server checks your permission.",
            style = MaterialTheme.typography.bodySmall)
        state.saved.values.sortedBy { sv ->
            state.students.firstOrNull { it.id == sv.studentProfileId }?.let { "${it.lastName.orEmpty()} ${it.firstName.orEmpty()}" }.orEmpty()
        }.forEach { sv ->
            val student = state.students.firstOrNull { it.id == sv.studentProfileId }
            val column = columns.firstOrNull { it.id == sv.assessmentConfigId }
            SchoolOSListRow("${student?.firstName.orEmpty()} ${student?.lastName.orEmpty()}".trim().ifBlank { "Student" },
                "${column?.name ?: "Assessment"} · ${sv.scoreEarned}/${column?.maxScore ?: "?"} · ${if (sv.submitted) "Submitted" else "Draft"}",
                onClick = { scoreTarget = sv; manageScores = false })
        }
    }
    scoreTarget?.let { sv ->
        val column = columns.firstOrNull { it.id == sv.assessmentConfigId }
        var newScore by remember(sv.id) { mutableStateOf(sv.scoreEarned) }
        var remark by remember(sv.id) { mutableStateOf("") }
        var reason by remember(sv.id) { mutableStateOf("") }
        val amount = ExactScore.parse(newScore)
        val maximum = column?.maxScore?.let { ExactScore.parse(it) }
        val scoreOk = amount != null && maximum != null && amount <= maximum
        SchoolOSFormContainer("Correct score", { scoreTarget = null }, {
            vm.correctSavedScore(sv.studentProfileId, sv.assessmentConfigId, newScore, reason, remark)
            scoreTarget = null
        }, valid = scoreOk && reason.isNotBlank() && newScore != sv.scoreEarned, changed = reason.isNotBlank() || newScore != sv.scoreEarned,
            busy = state.saving, saveLabel = "Save correction") {
            SchoolOSFormSection("New score", description = "Out of ${column?.maxScore ?: "?"}. Currently ${sv.scoreEarned} (${if (sv.submitted) "submitted" else "draft"}).") {
                SchoolOSTextField(newScore, { newScore = it }, "Score *", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    supportingText = if (!scoreOk) "Enter a number from 0 to ${column?.maxScore ?: "the maximum"}." else null)
            }
            SchoolOSFormSection("Why is this being corrected?", description = "Required. Kept with the change for audit.") {
                SchoolOSTextField(reason, { reason = it }, "Reason *", singleLine = false, maxLines = 4)
                SchoolOSTextField(remark, { remark = it }, "Remark (optional)", singleLine = false, maxLines = 3)
            }
            SchoolOSFormSection("Remove instead") {
                SchoolOSCenteredAction {
                    SchoolOSOutlinedButton(onClick = { deleteTarget = sv; scoreTarget = null }, enabled = !state.saving) { Text("Delete this score") }
                }
            }
        }
    }
    deleteTarget?.let { sv ->
        AlertDialog(onDismissRequest = { deleteTarget = null },
            title = { Text("Delete this score?") },
            text = { Text("The saved score of ${sv.scoreEarned} will be removed from the server. This cannot be undone.") },
            dismissButton = { SchoolOSTextButton(onClick = { deleteTarget = null }) { Text("Keep") } },
            confirmButton = { SchoolOSButton(onClick = { vm.deleteSavedScore(sv.id); deleteTarget = null }) { Text("Delete") } })
    }

    if (confirmSubmitAll) AlertDialog(
        onDismissRequest = { confirmSubmitAll = false },
        title = { Text("Submit all saved marks?") },
        text = {
            Text(
                "This will submit $draftCount saved draft mark(s) for ${selectedSubject?.name.orEmpty()}. " +
                    "Submitted marks cannot be edited or deleted. The app will stop if any server response cannot be confirmed."
            )
        },
        confirmButton = {
            SchoolOSTextButton(onClick = {
                confirmSubmitAll = false
                vm.submitAllSubjectMarks()
            }) { Text("Submit all") }
        },
        dismissButton = { SchoolOSTextButton(onClick = { confirmSubmitAll = false }) { Text("Review marks") } }
    )

    Scaffold(
        containerColor = SchoolOSDesign.Canvas,
        topBar = {
            SchoolOSScreenHeader("Subject markbook", onBack = onBack, subtitle = "Spreadsheet-style score sheet",
                actions = {
                    SchoolOSIconAction(onClick = vm::refreshSubjectGrade, enabled = state.sectionId != null && state.subjectId != null &&
                            state.termId != null && !state.loading && !state.saving, description = "Refresh server scores", icon = Icons.Filled.Refresh)
                })
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    when {
                        state.uncertain -> Text(
                            "Review server scores before trying again.",
                            fontSize = 10.sp, color = LocalSchoolOSStatus.current.onWarning
                        )
                        localCount > 0 -> Text(
                            "$localCount unsaved cell(s) · auto-saved on this device. Save drafts before submitting.",
                            fontSize = 10.sp, color = SchoolOSDesign.Muted, maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        "SCORE_SUBMIT" !in assessmentState.permissions -> Text(
                            "This role can save drafts but does not have SCORE_SUBMIT.",
                            fontSize = 10.sp, color = SchoolOSDesign.Muted
                        )
                        else -> Text(
                            "$draftCount draft(s) · $submittedCount submitted",
                            fontSize = 10.sp, color = SchoolOSDesign.Muted
                        )
                    }
                    SchoolOSActionRow {
                        SchoolOSOutlinedButton(onClick = vm::saveSubjectMarks, enabled = canSave, modifier = Modifier.weight(1f)) {
                            Text(if (state.saving && localCount > 0) "Saving…" else "Save drafts", maxLines = 1)
                        }
                        SchoolOSButton(onClick = { confirmSubmitAll = true }, enabled = canSubmit, modifier = Modifier.weight(1f)) {
                            Text(if (state.saving && localCount == 0) "Submitting…" else "Submit all", maxLines = 1)
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if ("SCORE_UPLOAD" in assessmentState.permissions) {
                SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = { excelOpen = true }, enabled = !state.loading && !state.saving, modifier = Modifier) { Text("Subject Excel download / upload") } }
            }
            CompactGradePicker(
                label = "CLASS SECTION",
                selected = selectedSection?.let { "${it.className.orEmpty()} · ${it.name.orEmpty()}" }
                    ?: "Choose section",
                entries = state.sections.mapNotNull { item ->
                    item.id?.let { it to "${item.className.orEmpty()} · ${item.name.orEmpty()}" }
                },
                enabled = !state.loading && !state.saving,
                modifier = Modifier.fillMaxWidth(),
                onChoose = vm::chooseSubjectGradeSection
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CompactGradePicker(
                    label = "SUBJECT",
                    selected = selectedSubject?.name ?: "Choose subject",
                    entries = assessmentState.subjects.filter { it.isActive != false }
                        .mapNotNull { item -> item.id?.let { it to item.name.orEmpty() } },
                    enabled = !state.loading && !state.saving,
                    modifier = Modifier.weight(1f),
                    onChoose = vm::chooseSubjectGradeSubject
                )
                CompactGradePicker(
                    label = "TERM",
                    selected = selectedTerm?.let { "${it.name.orEmpty()} · ${it.status.orEmpty()}" }
                        ?: "Choose term",
                    entries = assessmentState.terms.mapNotNull { item ->
                        item.id?.let { it to "${item.name.orEmpty()} · ${item.status.orEmpty()}" }
                    },
                    enabled = !state.loading && !state.saving,
                    modifier = Modifier.weight(1f),
                    onChoose = vm::chooseSubjectGradeTerm
                )
            }

            if (state.error != null) {
                Surface(
                    color = LocalSchoolOSStatus.current.error,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(state.error, Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        fontSize = 11.sp, color = LocalSchoolOSStatus.current.onError)
                }
            }
            if (state.notice != null) {
                Text(state.notice, fontSize = 10.sp, color = SchoolOSDesign.Muted,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (confirmed != null && !confirmed.termActive) {
                Text("This term is closed. Marks are read-only.",
                    fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = LocalSchoolOSStatus.current.onWarning)
            }
            if (confirmed != null && confirmed.unconfirmedCount > 0) {
                Text("${confirmed.unconfirmedCount} unconfirmed assessment(s) cannot receive marks.",
                    fontSize = 10.sp, color = SchoolOSDesign.Muted)
            }
            if (localConflicts) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text("A server mark was submitted after a local edit was made. The server mark is read-only; local input is preserved for review.",
                        fontSize = 10.sp, color = LocalSchoolOSStatus.current.onWarning)
                    SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = vm::discardLocalConflicts) { Text("Use submitted server marks") } }
                }
            }
            if (invalidCount > 0) {
                Text("$invalidCount cell(s) need correction. Enter a number from 0 to the column maximum.",
                    fontSize = 10.sp, color = LocalSchoolOSStatus.current.onError)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${state.students.size} students", fontSize = 10.sp,
                    color = SchoolOSDesign.Muted, fontWeight = FontWeight.SemiBold)
                Text("·", fontSize = 10.sp, color = SchoolOSDesign.Muted)
                Text("${columns.size} confirmed items", fontSize = 10.sp,
                    color = SchoolOSDesign.Muted, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null,
                        tint = LocalSchoolOSStatus.current.onSuccess, modifier = Modifier.width(13.dp).height(13.dp))
                    Text("Local autosave", fontSize = 10.sp, color = LocalSchoolOSStatus.current.onSuccess)
                }
            }

            if (state.loading) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(Modifier.width(18.dp).height(18.dp), strokeWidth = 2.dp)
                    Text("Loading register…", fontSize = 11.sp, color = SchoolOSDesign.Muted)
                }
            }

            if (state.verified && columns.isEmpty() && !state.loading) {
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("No confirmed assessments for this subject yet",
                            fontSize = 14.sp, fontWeight = FontWeight.Bold, color = SchoolOSDesign.Navy)
                        Text("An authorized administrator must confirm the assessment configuration before marks can be entered.",
                            fontSize = 11.sp, color = SchoolOSDesign.Muted)
                    }
                }
            }

            if (state.verified && columns.isNotEmpty()) {
                val horizontal = rememberScrollState()
                val nameWidth = 116.dp
                val totalCells = state.students.size * columns.size
                var filledCells = 0
                state.students.forEach { st ->
                    val sid = st.id ?: return@forEach
                    columns.forEach { col ->
                        val k = "$sid|${col.id}"
                        val sv = state.saved[k]
                        val shown = if (sv?.submitted == true) sv.scoreEarned else state.edits[k] ?: sv?.scoreEarned.orEmpty()
                        if (shown.isNotBlank()) filledCells++
                    }
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        Text("$filledCells of $totalCells scores entered", style = MaterialTheme.typography.labelMedium,
                            color = SchoolOSDesign.Muted, modifier = Modifier.weight(1f))
                        Text(if (totalCells == 0) "0%" else "${filledCells * 100 / totalCells}%", style = MaterialTheme.typography.labelMedium,
                            color = SchoolOSDesign.Blue)
                    }
                    LinearProgressIndicator(progress = { if (totalCells == 0) 0f else filledCells.toFloat() / totalCells },
                        modifier = Modifier.fillMaxWidth())
                    if (state.saved.isNotEmpty()) SchoolOSTextButton(onClick = { manageScores = true }, enabled = !state.saving && !state.loading) {
                        Text("Correct or delete saved scores")
                    }
                }
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.width(nameWidth).padding(horizontal = 8.dp)) {
                        Text("STUDENT", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1)
                        Text("Name / ID", fontSize = 10.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f))
                    }
                    Row(Modifier.weight(1f).horizontalScroll(horizontal)) {
                        columns.forEach { column ->
                            Column(Modifier.width(78.dp).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(column.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Max ${column.maxScore}", fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f), maxLines = 1)
                            }
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 4.dp)
                ) {
                    itemsIndexed(state.students, key = { _, st -> st.id ?: st.admissionNumber.orEmpty() }) { index, student ->
                        val studentId = student.id ?: return@itemsIndexed
                        val rowColor = if (index % 2 == 0) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainerLow
                        Row(
                            Modifier.fillMaxWidth().background(rowColor).heightIn(min = 48.dp).padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.width(nameWidth).padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    "${student.firstName.orEmpty()} ${student.lastName.orEmpty()}".trim(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SchoolOSDesign.Ink, maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(student.admissionNumber.orEmpty(), fontSize = 10.sp,
                                    color = SchoolOSDesign.Muted, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                            }
                            Row(Modifier.weight(1f).horizontalScroll(horizontal)) {
                                columns.forEach { column ->
                                    val key = "$studentId|${column.id}"
                                    val saved = state.saved[key]
                                    val localValue = state.edits[key]
                                    val displayed = if (saved?.submitted == true) saved.scoreEarned
                                        else localValue ?: saved?.scoreEarned.orEmpty()
                                    val amount = ExactScore.parse(displayed)
                                    val maximum = ExactScore.parse(column.maxScore)
                                    val invalid = displayed.isNotBlank() &&
                                        (amount == null || maximum == null || amount > maximum)
                                    ScoreGridCell(
                                        value = displayed,
                                        enabled = canEdit && saved?.submitted != true,
                                        submitted = saved?.submitted == true,
                                        invalid = invalid,
                                        edited = localValue != null && saved?.submitted != true,
                                        onValueChange = { vm.changeSubjectMark(studentId, column.id, it) }
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Column(
                    Modifier.weight(1f).fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!state.loading && (state.sectionId == null || state.subjectId == null || state.termId == null)) {
                        Text("Choose a class section, subject and term to load the score sheet.",
                            fontSize = 11.sp, color = SchoolOSDesign.Muted)
                    }
                    if (state.verified && confirmed?.termActive == false) {
                        Text("Closed terms can be reviewed but not edited.",
                            fontSize = 11.sp, color = SchoolOSDesign.Muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScoreGridCell(
    value: String,
    enabled: Boolean,
    submitted: Boolean,
    invalid: Boolean,
    onValueChange: (String) -> Unit,
    edited: Boolean = false
) {
    val shape = RoundedCornerShape(8.dp)
    var focused by remember { mutableStateOf(false) }
    val status = LocalSchoolOSStatus.current
    val background = when {
        submitted -> status.success
        invalid -> status.error
        edited -> MaterialTheme.colorScheme.primaryContainer
        !enabled -> MaterialTheme.colorScheme.surfaceContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val border = when {
        focused -> MaterialTheme.colorScheme.primary
        invalid -> status.onError
        submitted -> status.success
        edited -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.outline
    }
    Box(
        Modifier.width(78.dp).height(38.dp).padding(horizontal = 2.dp, vertical = 1.dp)
            .clip(shape).background(background).border(if (focused) 2.dp else 1.dp, border, shape)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        if (submitted) {
            Text(value, style = MaterialTheme.typography.labelLarge, color = status.onSuccess,
                textAlign = TextAlign.Center, maxLines = 1)
        } else {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                textStyle = TextStyle(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (invalid) status.onError else SchoolOSDesign.Ink,
                    textAlign = TextAlign.Center
                ),
                cursorBrush = SolidColor(SchoolOSDesign.Blue),
                modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
            )
        }
    }
}

@Composable
private fun CompactGradePicker(
    label: String,
    selected: String,
    entries: List<Pair<String, String>>,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onChoose: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = SchoolOSDesign.Muted)
        Box {
            Surface(onClick = { expanded = true }, enabled = enabled && entries.isNotEmpty(), shape = SchoolOSShape.control,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = androidx.compose.foundation.BorderStroke(SchoolOSSize.hairline, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal = SchoolOSSpace.md, vertical = SchoolOSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
                    Text(selected, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Filled.KeyboardArrowDown, null, Modifier.size(SchoolOSSize.icon), tint = SchoolOSDesign.Muted)
                }
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                entries.forEach { (id, text) ->
                    DropdownMenuItem(
                        text = { Text(text, fontSize = 13.sp) },
                        onClick = { expanded = false; onChoose(id) }
                    )
                }
            }
        }
    }
}
