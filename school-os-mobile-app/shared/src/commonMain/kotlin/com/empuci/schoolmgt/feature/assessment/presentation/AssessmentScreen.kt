@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.empuci.schoolmgt.feature.assessment.presentation

import androidx.compose.runtime.saveable.rememberSaveable
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.SchoolOSPanel
import com.empuci.schoolmgt.feature.assessment.domain.ConfigScope
import com.empuci.schoolmgt.feature.assessment.domain.formatHundredths
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun AssessmentRoute(onBack: () -> Unit) {
    val vm = koinViewModel<AssessmentViewModel>()
    val state by vm.state.collectAsStateWithLifecycle()
    SchoolOSNavigationDraftGuard(false, state.busy)
    val subjectGrade by vm.subjectGradeState.collectAsStateWithLifecycle()
    var reportsOpen by remember(state.branchId) { mutableStateOf(false) }
    var subjectOpen by remember(state.branchId) { mutableStateOf(false) }
    val cfg = state.config
    var lockConfirmation by remember(state.branchId, state.selectedClassId, state.selectedTermId,
        cfg.lockScope, state.rules) { mutableStateOf<String?>(null) }
    BackHandler(enabled = cfg.editorOpen) { vm.closeConfigEditor() }
    if (reportsOpen) {
        com.empuci.schoolmgt.feature.reportcards.ReportCardsRoute(onBack = { reportsOpen = false })
        return
    }
    if (subjectOpen) {
        SubjectMarkbookScreen(vm = vm, assessmentState = state, state = subjectGrade,
            onBack = { subjectOpen = false })
        return
    }
    if (cfg.conflict != null) AlertDialog(
        onDismissRequest = vm::dismissConfigConflict,
        title = { Text("Setup could not be saved") },
        text = { Column(Modifier.heightIn(max = SchoolOSSize.dialogBodyMax).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            Text(cfg.conflict.orEmpty())
            if (cfg.conflictWholeClass) Text("Some subjects may have a different setup. Switch to Single subject for those subjects.")
        } },
        confirmButton = { SchoolOSTextButton(onClick = vm::dismissConfigConflict) { Text("Review setup") } }
    )
    if (lockConfirmation != null) AlertDialog(
        onDismissRequest = { lockConfirmation = null },
        title = { Text("Lock assessment definitions?") },
        text = { Column(Modifier.heightIn(max = SchoolOSSize.dialogBodyMax).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            Text(lockConfirmation.orEmpty())
            Text("Locked definitions cannot be edited. Only users with ASSESSMENT_CONFIG_UNLOCK permission can reopen them, one assessment at a time.")
        } },
        confirmButton = { SchoolOSTextButton(onClick = { lockConfirmation = null; vm.lockConfigSetup() }, enabled = !state.busy) { Text("Lock") } },
        dismissButton = { SchoolOSTextButton(onClick = { lockConfirmation = null }) { Text("Cancel") } }
    )
    if (cfg.editorOpen && state.canManage) {
        AssessmentSetupForm(vm, state)
        return
    }
    SchoolOSScreen("Assessments", onBack = { if (cfg.editorOpen) vm.closeConfigEditor() else onBack() },
        subtitle = "Grading workspace and setup",
        actions = { SchoolOSIconAction(onClick = vm::refresh, enabled = !state.busy && !state.loading, description = "Refresh", icon = Icons.Default.Refresh) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(SchoolOSSpace.lg),
            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            if (state.error != null) item { SchoolOSPanel(Modifier.fillMaxWidth()) {
                Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                if (state.uncertainSave) Text("Reload and check the saved setup before retrying.")
                SchoolOSIconAction(onClick = vm::dismissFeedback, description = "Dismiss", icon = Icons.Filled.Close)
            } }
            if (state.success != null) item { SchoolOSPanel(Modifier.fillMaxWidth()) {
                Text(state.success.orEmpty())
                SchoolOSIconAction(onClick = vm::dismissFeedback, description = "Got it", icon = Icons.Filled.Check)
            } }
            if (state.loading || state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                    SchoolOSSectionHeader("Grading workspace")
                    if (vm.canShowSubjectGrid()) {
                        SchoolOSModuleCard("Subject markbook", "Enter scores in a spreadsheet-style grid", Icons.Filled.GridOn, accent = 0,
                            onClick = if (!state.busy && !state.loading && vm.canOpenSubjectGrid()) ({ subjectOpen = true; vm.openSubjectGrid() }) else null)
                        val missing = vm.missingSubjectGridPermissions()
                        if (missing.isNotEmpty()) Text("Required read permissions: ${missing.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if ("RESULT_VIEW" in state.permissions) SchoolOSModuleCard("Report cards and PDF", "Generate, review and share term report cards",
                        Icons.Filled.Description, accent = 2, onClick = { reportsOpen = true })
                    if (!state.canView && !state.canManage) Text("Assessment setup requires assessment permissions in this campus.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (state.canView || state.canManage) {
                item { SchoolOSPanel(Modifier.fillMaxWidth()) {
                    Text("Assessment setup", style = MaterialTheme.typography.titleMedium)
                    ConfigSelection("Term", vm.configTerms().firstOrNull { it.first == state.selectedTermId }?.second ?: "Choose term",
                        vm.configTerms(),
                        !state.busy && !state.loading, vm::selectTerm)
                    ConfigSelection("Class", state.classes.firstOrNull { it.id == state.selectedClassId }?.name ?: "Choose class",
                        state.classes.mapNotNull { c -> c.id?.let { it to c.name.orEmpty() } },
                        !state.busy && !state.loading, vm::selectClass)
                    if (state.canManage) SchoolOSCenteredAction { SchoolOSButton(onClick = { if (cfg.editorOpen) vm.closeConfigEditor() else vm.openConfigEditor() }, enabled = !state.busy && !state.loading && cfg.configsComplete && state.selectedClassId != null && state.selectedTermId != null, modifier = Modifier) { Text(if (cfg.editorOpen) "Close setup form" else "Create / edit setup") } }
                } }
                if ("ASSESSMENT_CONFIG_LOCK" in state.permissions) item { SchoolOSPanel(Modifier.fillMaxWidth()) {
                    Text("Lock a setup", style = MaterialTheme.typography.titleMedium)
                    ConfigScopeToggle(cfg.lockScope, "SUBJECT_VIEW" in state.permissions, !state.busy && !state.loading) {
                        vm.chooseConfigScope(it, true)
                    }
                    if (cfg.lockScope is ConfigScope.Subject) ConfigSelection("Subject",
                        vm.configSubjects().firstOrNull { it.first == cfg.lockScope.subjectId }?.second ?: "Choose subject",
                        vm.configSubjects(), !state.busy && !state.loading) { vm.chooseConfigSubject(it, true) }
                    val summary = vm.configLockSummary()
                    SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = { lockConfirmation = summary }, enabled = !state.busy && summary != null, modifier = Modifier) {
                        Text(if (cfg.lockScope is ConfigScope.WholeClass) "Lock whole class" else "Lock subject")
                    } }
                } }
                if (state.canView && cfg.configsComplete) {
                    item { Text("Subject configurations", style = MaterialTheme.typography.titleLarge) }
                    if (state.selectedClassId == null || state.selectedTermId == null) item { Text("Choose a class and term to see subject statuses.") }
                    items(vm.configGroups(), key = { it.key }) { group -> SchoolOSPanel(Modifier.fillMaxWidth()) {
                        Text(group.name, style = MaterialTheme.typography.titleMedium)
                        Text("${group.classLabel} · ${group.status}")
                        if (group.subjectId == null) Text("Legacy configurations without a subject require backend cleanup. They cannot be selected or used for scoring.")
                        if (state.canManage && !group.legacy && group.subjectId != null)
                            SchoolOSIconAction(onClick = { vm.openConfigEditor(group.subjectId) }, enabled = !state.busy && !state.loading, description = if (group.rules.isEmpty()) "Configure subject" else "Edit setup", icon = Icons.Filled.Edit)
                        group.rules.forEach { rule ->
                            HorizontalDivider()
                            Text("${rule.sequence}. ${rule.name} · ${rule.weight}% · max ${rule.maxScore}")
                            Text(if (rule.locked) "Locked" else "Draft")
                            if (group.subjectId != null) AssessmentConfigControls(vm, state.permissions, rule,
                                state.busy || state.loading, state.terms.any { it.id == rule.termId && it.status == "ACTIVE" })
                        }
                    } }
                }
            }
        }
    }
}

/** The same segmented control is used by create/edit and bulk lock. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConfigScopeToggle(scope: ConfigScope, allowWholeClass: Boolean, enabled: Boolean,
    onChange: (Boolean) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        if (allowWholeClass) SegmentedButton(selected = scope is ConfigScope.WholeClass,
            onClick = { onChange(true) }, enabled = enabled,
            shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Whole class") }
        SegmentedButton(selected = scope is ConfigScope.Subject, onClick = { onChange(false) }, enabled = enabled,
            shape = SegmentedButtonDefaults.itemShape(if (allowWholeClass) 1 else 0, if (allowWholeClass) 2 else 1)) { Text("Single subject") }
    }
}

@Composable
private fun AssessmentSetupForm(vm: AssessmentViewModel, state: AssessmentState) {
    val cfg = state.config
    val v = cfg.validation
    val enabled = !state.busy && !state.loading
    var subjectQuery by rememberSaveable { mutableStateOf("") }
    val initial = androidx.compose.runtime.saveable.rememberSaveable { Triple(cfg.items, cfg.scope, cfg.selectedSubjectIds).toString() }
    val changed = initial != Triple(cfg.items, cfg.scope, cfg.selectedSubjectIds).toString()
    // New setups are actionable with their prefilled defaults; existing setups require an edit.
    val hasExisting = state.rules.any { it.classId == state.selectedClassId && it.termId == state.selectedTermId && it.subjectId != null &&
        (cfg.scope is ConfigScope.WholeClass || it.subjectId == (cfg.scope as? ConfigScope.Subject)?.subjectId) }
    val dirty = changed || !hasExisting
    SchoolOSNavigationDraftGuard(changed)
    var discard by remember { mutableStateOf(false) }
    fun close() { if (enabled) { if (changed) discard = true else vm.closeConfigEditor() } }
    androidx.compose.ui.backhandler.BackHandler { close() }
    if (discard) AlertDialog(onDismissRequest = { discard = false }, title = { Text("Discard changes?") },
        text = { Text("Your unsaved setup changes will be lost.") },
        confirmButton = { SchoolOSTextButton(onClick = { discard = false; vm.closeConfigEditor() }) { Text("Discard") } },
        dismissButton = { SchoolOSTextButton(onClick = { discard = false }) { Text("Keep editing") } })
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        SchoolOSScreenHeader("Create / edit setup", onBack = { close() }, subtitle = "Assessment items and weights")
    }, bottomBar = {
        SchoolOSStickyActionBar("Save setup", vm::saveConfigSetup, enabled = enabled && v.error == null && dirty &&
                (if (cfg.scope is ConfigScope.Subject) cfg.scope.subjectId.isNotBlank() else cfg.selectedSubjectIds.isNotEmpty()),
            busy = state.busy, onCancel = ::close)
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(SchoolOSSpace.screen),
            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            state.error?.let { SchoolOSErrorBanner(it) }
            if (state.uncertainSave) Text("Reload and check the saved setup before retrying.")
            SchoolOSCollapsibleSection("Subjects", "${cfg.selectedSubjectIds.size} subjects selected", initiallyExpanded = true) {
        ConfigScopeToggle(cfg.scope, "SUBJECT_VIEW" in state.permissions, enabled) { vm.chooseConfigScope(it, false) }
        Text("All selected subjects share these items. For different setups, use Single subject.")
        if (cfg.scope is ConfigScope.Subject) ConfigSelection("Subject",
            vm.configSubjects().firstOrNull { it.first == cfg.scope.subjectId }?.second ?: "Choose subject",
            vm.configSubjects(), enabled) { vm.chooseConfigSubject(it, false) }
        else {
            Text("${cfg.selectedSubjectIds.size} subjects selected")
            SchoolOSTextField(subjectQuery, { subjectQuery = it }, "Find a subject")
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = SchoolOSSize.pickerListMax)) {
                items(state.subjects.filter { it.isActive != false && it.name.orEmpty().contains(subjectQuery, true) }) { subject ->
                    subject.id?.let { id ->
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Checkbox(checked = id in cfg.selectedSubjectIds,
                                onCheckedChange = { vm.selectConfigSubject(id, it) }, enabled = enabled)
                            Text(subject.name.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
            }
            SchoolOSPlainCard { Column(Modifier.padding(SchoolOSSpace.lg), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                Text("Weight total: ${formatHundredths(v.weightHundredths)}% / 100.00%", style = MaterialTheme.typography.titleSmall)
                LinearProgressIndicator(progress = { (v.weightHundredths.toFloat() / 10000f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            } }
        cfg.items.forEachIndexed { index, item ->
            val itemEnabled = enabled && !vm.configItemLocked(index)
            SchoolOSCollapsibleSection(item.name.ifBlank { "Assessment ${index + 1}" },
                "${item.weight}% · max ${item.maxScore} · sequence ${item.sequence}", initiallyExpanded = index == 0) {
            if (vm.configItemLocked(index)) Text("Locked definition · unlock this assessment to edit")
            SchoolOSTextField(item.name, { vm.editConfigItem(index, item.copy(name = it)) }, "Assessment name", enabled = itemEnabled, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                SchoolOSTextField(item.weight, { vm.editConfigItem(index, item.copy(weight = it)) }, "Weight %", enabled = itemEnabled, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                SchoolOSTextField(item.maxScore, { vm.editConfigItem(index, item.copy(maxScore = it)) }, "Max score", enabled = itemEnabled, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
            SchoolOSTextField(item.sequence, { vm.editConfigItem(index, item.copy(sequence = it)) }, "Sequence", enabled = itemEnabled, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = { vm.removeConfigItem(index) }, enabled = itemEnabled && cfg.items.size > 1) {
                SchoolOSButtonIcon(Icons.Filled.DeleteOutline, null); Spacer(Modifier.width(SchoolOSSpace.sm)); Text("Remove item")
            } }
            }
        }
        SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = vm::addConfigItem, enabled = enabled) { Text("Add item") } }
        if (v.error != null) Text(v.error.orEmpty(), color = MaterialTheme.colorScheme.error)
        Text("Existing setups update by sequence. Locked definitions must be unlocked before changing them.")
                }
    }
}

@Composable
private fun ConfigSelection(label: String, value: String, entries: List<Pair<String, String>>,
    enabled: Boolean, onSelect: (String) -> Unit) {
    SchoolOSDropdownField(label, value, entries, onSelect, enabled = enabled && entries.isNotEmpty())
}
