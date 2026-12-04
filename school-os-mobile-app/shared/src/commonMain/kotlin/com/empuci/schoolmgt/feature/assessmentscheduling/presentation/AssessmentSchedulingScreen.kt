package com.empuci.schoolmgt.feature.assessmentscheduling.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.assignments.data.prettyLabel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun AssessmentSchedulingRoute(onBack: () -> Unit, vm: AssessmentSchedulingViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    AssessmentSchedulingScreen(state, onBack, vm)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AssessmentSchedulingScreen(state: AssessmentSchedulingState, onBack: () -> Unit, vm: AssessmentSchedulingViewModel) {
    val selected = state.selected
    var showCreate by remember { mutableStateOf(false) }
    var showSession by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("EXAM") }
    var sessionId by remember { mutableStateOf("") }
    var termId by remember { mutableStateOf("") }
    var start by remember { mutableStateOf("") }
    var end by remember { mutableStateOf("") }
    var subjectId by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var startTime by remember { mutableStateOf("09:00") }
    var endTime by remember { mutableStateOf("10:00") }
    var venueId by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var candidateId by remember { mutableStateOf("") }
    var invigilatorUserId by remember { mutableStateOf("") }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        SchoolOSTopBar(title = selected?.name ?: "Assessment scheduling", leading = {
            SchoolOSIconAction(onClick = { if (selected != null) vm.close() else onBack() }, enabled = !state.busy, description = "Back", icon = Icons.AutoMirrored.Filled.ArrowBack)
        }, actions = {
            if (selected == null && state.can("ASSESSMENT_CREATE")) SchoolOSIconAction(onClick = { showCreate = !showCreate }, enabled = !state.busy, description = "Create", icon = Icons.Default.Add)
            SchoolOSIconAction(onClick = { if (selected?.id != null) vm.open(selected.id!!) else vm.refresh() }, enabled = !state.loading && !state.busy, description = "Refresh", icon = Icons.Default.Refresh)
        })
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(SchoolOSSpace.lg), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            state.notice?.let { item { AssistChip(onClick = vm::clearNotice, label = { Text(it) }) } }
            state.error?.let { item { SchoolOSErrorBanner(it) } }
            if (state.loading || state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }

            if (selected == null) {
                if (showCreate && state.can("ASSESSMENT_CREATE")) {
                    item { SchoolOSSectionHeading("Create assessment", "Minimal MVP fields") }
                    item { OutlinedTextField(name, { name = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true) }
                    item { OutlinedTextField(type, { type = it }, label = { Text("Type (e.g. EXAM)") }, modifier = Modifier.fillMaxWidth(), singleLine = true) }
                    item { AssessDropdown("Academic session", sessionId, state.academicSessions.map { (it.id ?: "") to (it.name ?: it.id.orEmpty()) }) { sessionId = it; if (it.isNotBlank()) vm.loadTerms(it) } }
                    item { AssessDropdown("Term", termId, state.terms.map { (it.id ?: "") to (it.name ?: it.id.orEmpty()) }) { termId = it } }
                    item { OutlinedTextField(start, { start = it }, label = { Text("Start date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true) }
                    item { OutlinedTextField(end, { end = it }, label = { Text("End date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true) }
                    item { SchoolOSButton(onClick = { vm.create(name, type, sessionId.trim(), termId.trim(), start.trim(), end.trim()); showCreate = false }, enabled = !state.busy && name.isNotBlank() && sessionId.isNotBlank() && termId.isNotBlank() && start.isNotBlank() && end.isNotBlank()) { Text("Create") } }
                }
                if (state.rows.isEmpty() && !state.loading) item { Text("No assessments found.", style = MaterialTheme.typography.bodySmall) }
                items(state.rows, key = { it.id ?: it.name.orEmpty() }) { a ->
                    SchoolOSListRow(a.name ?: "Assessment", listOfNotNull(a.assessmentType?.prettyLabel(), a.termName ?: a.termId, a.startDate, a.endDate).joinToString(" · "), icon = Icons.Default.EventNote, onClick = { a.id?.let(vm::open) })
                }
            } else {
                item { Text(listOfNotNull(selected.assessmentType?.prettyLabel(), selected.academicSessionName, selected.termName).joinToString(" · "), style = MaterialTheme.typography.bodySmall) }
                item { SchoolOSSectionHeading("Versions", "${state.versions.size} versions") }
                item { Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                    if (state.can("ASSESSMENT_UPDATE")) SchoolOSOutlinedButton(onClick = vm::createVersion, enabled = !state.busy) { Text("New version") }
                    if (state.can("ASSESSMENT_UPDATE")) SchoolOSOutlinedButton(onClick = vm::validateVersion, enabled = !state.busy && state.selectedVersionId != null) { Text("Validate") }
                    if (state.can("ASSESSMENT_PUBLISH")) SchoolOSOutlinedButton(onClick = vm::publishVersion, enabled = !state.busy && state.selectedVersionId != null) { Text("Publish") }
                } }
                items(state.versions, key = { it.id ?: (it.versionNumber?.toString() ?: "v") }) { v ->
                    val active = v.id == state.selectedVersionId
                    SchoolOSListRow("Version ${v.versionNumber ?: "?"}", listOfNotNull(v.status?.prettyLabel(), v.sessionCount?.let { "$it sessions" }).joinToString(" · "), icon = if (active) Icons.Default.CheckCircle else Icons.Default.History, onClick = { v.id?.let(vm::selectVersion) })
                }

                item { SchoolOSSectionHeading("Sessions", "${state.sessions.size} sessions") }
                if (state.can("ASSESSMENT_UPDATE")) item {
                    Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                        AssessDropdown("Subject", subjectId, state.subjects.map { (it.id ?: "") to (it.name ?: it.id.orEmpty()) }) { subjectId = it }
                        OutlinedTextField(date, { date = it }, label = { Text("Date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                            OutlinedTextField(startTime, { startTime = it }, label = { Text("Start HH:MM") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(endTime, { endTime = it }, label = { Text("End HH:MM") }, modifier = Modifier.weight(1f), singleLine = true)
                        }
                        OutlinedTextField(venueId, { venueId = it }, label = { Text("Venue ID (optional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        OutlinedTextField(notes, { notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
                        SchoolOSButton(onClick = { vm.addSession(subjectId.trim(), date.trim(), startTime.trim(), endTime.trim(), venueId.trim(), notes.trim()) }, enabled = !state.busy && subjectId.isNotBlank() && date.isNotBlank()) { Text("Add session") }
                    }
                }
                items(state.sessions, key = { it.id ?: (it.subjectId + it.assessmentDate + it.startTime) }) { s ->
                    val selectedSession = s.id == state.selectedSessionId
                    SchoolOSListRow(s.subjectName ?: s.subjectId ?: "Session", listOfNotNull(s.assessmentDate, listOfNotNull(s.startTime,s.endTime).joinToString("-").ifBlank{null}, s.venueName, s.candidateCount?.let{"$it candidates"}).joinToString(" · "), icon = if (selectedSession) Icons.Default.RadioButtonChecked else Icons.Default.Schedule, onClick = { s.id?.let(vm::openSession) }, trailing = { if (state.can("ASSESSMENT_UPDATE") && s.id != null) IconButton(onClick = { vm.deleteSession(s.id) }, enabled = !state.busy) { Icon(Icons.Default.Delete, contentDescription = "Delete") } })
                }

                if (state.selectedSessionId != null) {
                    item { SchoolOSSectionHeading("Candidates", "${state.candidates.size} in selected session") }
                    if (state.can("ASSESSMENT_MANAGE_CANDIDATES")) item {
                        Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(candidateId, { candidateId = it }, label = { Text("Student profile ID") }, modifier = Modifier.weight(1f), singleLine = true)
                            SchoolOSOutlinedButton(onClick = { vm.addCandidate(candidateId); candidateId = "" }, enabled = !state.busy && candidateId.isNotBlank()) { Text("Add") }
                        }
                    }
                    items(state.candidates, key = { it.id ?: (it.studentProfileId ?: it.name) }) { c ->
                        SchoolOSListRow(c.name, listOfNotNull(c.admissionNumber, c.source?.prettyLabel()).joinToString(" · "), icon = Icons.Default.Person, trailing = { if (state.can("ASSESSMENT_MANAGE_CANDIDATES") && c.id != null) IconButton(onClick = { vm.removeCandidate(c.id) }, enabled = !state.busy) { Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Remove") } })
                    }

                    item { SchoolOSSectionHeading("Invigilators", "${state.invigilators.size} assigned") }
                    if (state.can("ASSESSMENT_MANAGE_INVIGILATORS")) item {
                        Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(invigilatorUserId, { invigilatorUserId = it }, label = { Text("User ID") }, modifier = Modifier.weight(1f), singleLine = true)
                            SchoolOSOutlinedButton(onClick = { vm.addInvigilator(invigilatorUserId); invigilatorUserId = "" }, enabled = !state.busy && invigilatorUserId.isNotBlank()) { Text("Add") }
                        }
                    }
                    items(state.invigilators, key = { it.id ?: (it.userId ?: it.name.orEmpty()) }) { i ->
                        SchoolOSListRow(i.name ?: i.userId ?: "Invigilator", i.role?.prettyLabel() ?: "", icon = Icons.Default.Badge, trailing = { if (state.can("ASSESSMENT_MANAGE_INVIGILATORS") && i.id != null) IconButton(onClick = { vm.removeInvigilator(i.id) }, enabled = !state.busy) { Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Remove") } })
                    }
                }

                if (state.changes.isNotEmpty()) {
                    item { SchoolOSSectionHeading("Changes", "${state.changes.size}") }
                    items(state.changes.take(20), key = { it.id ?: (it.createdAt ?: it.changeType.orEmpty()) }) { c ->
                        SchoolOSListRow(c.changeType?.prettyLabel() ?: "Change", listOfNotNull(c.actorName, c.createdAt?.take(19), c.details).joinToString(" · "), icon = Icons.Default.History)
                    }
                }
            }
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AssessDropdown(label: String, value: String, options: List<Pair<String, String>>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val selected = options.firstOrNull { it.first == value }?.second ?: value
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
        OutlinedTextField(value = selected, onValueChange = {}, readOnly = true, label = { Text(label) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) }, modifier = Modifier.menuAnchor().fillMaxWidth())
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (id, name) -> DropdownMenuItem(text = { Text(name) }, onClick = { onSelect(id); expanded = false }) }
        }
    }
}
