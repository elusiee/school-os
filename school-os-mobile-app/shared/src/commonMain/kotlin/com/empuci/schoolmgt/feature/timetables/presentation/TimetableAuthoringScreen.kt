package com.empuci.schoolmgt.feature.timetables.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.assignments.data.prettyLabel
import com.empuci.schoolmgt.feature.timetables.data.*
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun TimetableAuthoringRoute(onBack: () -> Unit, vm: TimetableAuthoringViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    TimetableAuthoringScreen(state, onBack, vm)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimetableAuthoringScreen(state: TimetableAuthoringState, onBack: () -> Unit, vm: TimetableAuthoringViewModel) {
    var tab by remember { mutableStateOf(0) }
    val tabs = listOf("Venues", "Periods", "Timetables")
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        SchoolOSTopBar(title = state.selected?.name ?: "Timetable authoring", leading = {
            SchoolOSIconAction(onClick = { if (state.selected != null) vm.closeDetail() else onBack() }, enabled = !state.busy, description = "Back", icon = Icons.Default.ArrowBack)
        }, actions = { SchoolOSIconAction(onClick = vm::refresh, enabled = !state.loading && !state.busy, description = "Refresh", icon = Icons.Default.Refresh) })
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(SchoolOSSpace.lg), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            state.notice?.let { item { AssistChip(onClick = vm::clearNotice, label = { Text(it) }) } }
            state.error?.let { item { SchoolOSErrorBanner(it) } }
            if (state.loading || state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }

            if (state.selected == null) {
                item { Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) { tabs.forEachIndexed { i, t -> FilterChip(selected = tab == i, onClick = { tab = i }, label = { Text(t) }) } } }
                when (tab) {
                    0 -> {
                        item { VenueForm(state, vm) }
                        items(state.venues, key = { it.id ?: it.name.orEmpty() }) { v ->
                            SchoolOSListRow(v.name ?: "Venue", listOfNotNull(v.venueType?.prettyLabel(), v.capacity?.let { "$it seats" }, if (v.isActive == true) "Active" else "Inactive").joinToString(" · "), icon = Icons.Default.MeetingRoom,
                                onClick = { v.id?.let { vm.toggleVenue(v) } })
                        }
                    }
                    1 -> {
                        item { PeriodForm(state, vm) }
                        items(state.periods, key = { it.id ?: (it.name.orEmpty()+it.sequence) }) { p ->
                            SchoolOSListRow(p.name ?: "Period", listOfNotNull(p.sequence?.let { "Seq $it" }, listOfNotNull(p.startTime,p.endTime).joinToString("-").ifBlank { null }, if (p.isBreak == true) "Break" else "Lesson", if (p.isActive == true) "Active" else "Inactive").joinToString(" · "), icon = Icons.Default.Schedule,
                                onClick = { vm.togglePeriod(p) })
                        }
                    }
                    2 -> {
                        item { TimetableForm(state, vm) }
                        items(state.timetables, key = { it.id ?: it.name.orEmpty() }) { t ->
                            SchoolOSListRow(t.name ?: "Timetable", listOfNotNull(t.termName, if (t.hasPublishedVersion == true) "Published" else "Draft").joinToString(" · "), icon = Icons.Default.CalendarMonth, onClick = { t.id?.let(vm::openTimetable) })
                        }
                    }
                }
            } else {
                item { TimetableDetail(state, vm) }
            }
        }
    }
}

@Composable private fun VenueForm(state: TimetableAuthoringState, vm: TimetableAuthoringViewModel) {
    var name by remember { mutableStateOf("") }; var type by remember { mutableStateOf("CLASSROOM") }; var cap by remember { mutableStateOf("") }
    SchoolOSCard { Column(Modifier.padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
        Text("Add venue", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(name, { name = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        DropdownFieldSimple("Type", type, listOf("CLASSROOM","LAB","HALL","OFFICE","OTHER")) { type = it }
        OutlinedTextField(cap, { cap = it }, label = { Text("Capacity (optional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        SchoolOSButton(onClick = { if (name.isNotBlank()) { vm.createVenue(name, type, cap); name=""; cap="" } }, enabled = !state.busy && state.can("TIMETABLE_MANAGE_ROOMS")) { Text("Save venue") }
        Text("Tap a venue to activate/deactivate.", style = MaterialTheme.typography.bodySmall)
    } }
}

@Composable private fun PeriodForm(state: TimetableAuthoringState, vm: TimetableAuthoringViewModel) {
    var name by remember { mutableStateOf("") }; var seq by remember { mutableStateOf("") }; var start by remember { mutableStateOf("08:00") }; var end by remember { mutableStateOf("08:40") }; var isBreak by remember { mutableStateOf(false) }
    SchoolOSCard { Column(Modifier.padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
        Text("Add period", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(name, { name = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(seq, { seq = it }, label = { Text("Sequence") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(start, { start = it }, label = { Text("Start (HH:MM)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(end, { end = it }, label = { Text("End (HH:MM)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Row { FilterChip(selected = isBreak, onClick = { isBreak = !isBreak }, label = { Text("Break period") }) }
        SchoolOSButton(onClick = { if (name.isNotBlank()) { vm.createPeriod(name, seq, start, end, isBreak); name=""; seq="" } }, enabled = !state.busy && state.can("TIMETABLE_MANAGE_PERIODS")) { Text("Save period") }
        Text("Tap a period to activate/deactivate.", style = MaterialTheme.typography.bodySmall)
    } }
}

@Composable private fun TimetableForm(state: TimetableAuthoringState, vm: TimetableAuthoringViewModel) {
    var name by remember { mutableStateOf("") }; var sessionId by remember { mutableStateOf("") }; var termId by remember { mutableStateOf("") }
    SchoolOSCard { Column(Modifier.padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
        Text("Create timetable", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(name, { name = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        DropdownField("Academic session", sessionId, state.sessions.map { (it.id ?: "") to (it.name ?: it.id.orEmpty()) }) { sessionId = it; termId = ""; vm.loadTerms(it) }
        DropdownField("Term", termId, state.terms.map { (it.id ?: "") to (it.name ?: it.id.orEmpty()) }) { termId = it }
        SchoolOSButton(onClick = { if (name.isNotBlank() && sessionId.isNotBlank() && termId.isNotBlank()) { vm.createTimetable(name, sessionId, termId); name="" } }, enabled = !state.busy && state.can("TIMETABLE_CREATE")) { Text("Create") }
    } }
}

@Composable private fun TimetableDetail(state: TimetableAuthoringState, vm: TimetableAuthoringViewModel) {
    val detail = state.selected ?: return
    var sectionId by remember { mutableStateOf("") }; var subjectId by remember { mutableStateOf("") }; var teacherId by remember { mutableStateOf("") }
    var venueId by remember { mutableStateOf("") }; var day by remember { mutableStateOf("MONDAY") }; var startPeriodId by remember { mutableStateOf("") }; var endPeriodId by remember { mutableStateOf("") }
    var editingTimetable by remember(detail.id) { mutableStateOf(false) }
    var editingEntry by remember(detail.id, state.selectedVersionId) { mutableStateOf<TimetableEntryDto?>(null) }

    SchoolOSCard { Column(Modifier.padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
        Text(detail.name ?: "Timetable", style = MaterialTheme.typography.titleMedium)
        Text(detail.termName ?: "", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm), modifier = Modifier.fillMaxWidth()) {
            SchoolOSOutlinedButton(onClick = { editingTimetable = true }, enabled = !state.busy && state.can("TIMETABLE_UPDATE")) { Text("Rename") }
            SchoolOSOutlinedButton(onClick = vm::createVersion, enabled = !state.busy && state.can("TIMETABLE_UPDATE")) { Text("New version") }
            SchoolOSOutlinedButton(onClick = vm::validateVersion, enabled = !state.busy && state.can("TIMETABLE_UPDATE") && state.selectedVersionId != null) { Text("Validate") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm), modifier = Modifier.fillMaxWidth()) {
            SchoolOSButton(onClick = vm::publishVersion, enabled = !state.busy && state.can("TIMETABLE_PUBLISH") && state.selectedVersionId != null) { Text("Publish") }
            SchoolOSOutlinedButton(onClick = vm::deleteTimetable, enabled = !state.busy && state.can("TIMETABLE_DELETE")) { Text("Delete") }
        }
    } }

    if (state.versions.isNotEmpty()) {
        SchoolOSSectionHeading("Versions", "Select a version to edit")
        Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
            state.versions.forEach { v -> FilterChip(selected = state.selectedVersionId == v.id, onClick = { v.id?.let(vm::selectVersion) }, label = { Text("v${v.versionNumber ?: "?"} ${v.status ?: ""}") }) }
        }
    }

    SchoolOSSectionHeading("Add entry", "Create a timetable slot")
    SchoolOSCard { Column(Modifier.padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
        DropdownField("Class section", sectionId, state.sections.map { (it.id ?: "") to (it.name ?: it.id.orEmpty()) }) { sectionId = it }
        DropdownField("Subject", subjectId, state.subjects.map { (it.id ?: "") to (it.name ?: it.id.orEmpty()) }) { subjectId = it }
        DropdownField("Teacher", teacherId, state.staff.map { (it.id ?: "") to it.displayName }) { teacherId = it }
        DropdownField("Venue (optional)", venueId, listOf("" to "None") + state.venues.map { (it.id ?: "") to (it.name ?: it.id.orEmpty()) }) { venueId = it }
        DropdownFieldSimple("Day", day, listOf("MONDAY","TUESDAY","WEDNESDAY","THURSDAY","FRIDAY","SATURDAY","SUNDAY")) { day = it }
        DropdownField("Start period", startPeriodId, state.periods.map { (it.id ?: "") to ((it.name ?: "") + " " + (it.startTime ?: "")) }) { startPeriodId = it }
        DropdownField("End period", endPeriodId, state.periods.map { (it.id ?: "") to ((it.name ?: "") + " " + (it.endTime ?: "")) }) { endPeriodId = it }
        SchoolOSButton(onClick = { if (sectionId.isNotBlank() && subjectId.isNotBlank() && teacherId.isNotBlank() && startPeriodId.isNotBlank() && endPeriodId.isNotBlank()) vm.addEntry(sectionId, subjectId, teacherId, venueId, day, startPeriodId, endPeriodId) }, enabled = !state.busy && state.selectedVersionId != null && state.can("TIMETABLE_UPDATE")) { Text("Add entry") }
    } }

    SchoolOSSectionHeading("Entries", "${state.entries.size} entries")
    state.entries.forEach { e ->
        SchoolOSListRow(
            listOfNotNull(e.subjectName, e.classSectionName).joinToString(" · ").ifBlank { "Entry" },
            listOfNotNull(e.dayOfWeek, e.startPeriodName, e.endPeriodName, e.teacherName, e.venueName).joinToString(" · "),
            icon = Icons.Default.ViewAgenda,
            trailing = {
                if (state.can("TIMETABLE_UPDATE")) Row {
                    SchoolOSIconAction(onClick = { editingEntry = e }, enabled = !state.busy, description = "Edit entry", icon = Icons.Default.Edit)
                    TextButton(onClick = { e.id?.let(vm::deleteEntry) }) { Text("Remove") }
                }
            }
        )
    }

    if (editingTimetable) {
        var newName by remember(detail.id, detail.name) { mutableStateOf(detail.name.orEmpty()) }
        AlertDialog(
            onDismissRequest = { editingTimetable = false },
            title = { Text("Rename timetable") },
            text = {
                OutlinedTextField(newName, { newName = it }, label = { Text("Timetable name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            },
            confirmButton = {
                SchoolOSButton(
                    onClick = { editingTimetable = false; vm.updateTimetable(newName) },
                    enabled = !state.busy && newName.isNotBlank() && newName.trim() != detail.name
                ) { Text("Save") }
            },
            dismissButton = { SchoolOSTextButton(onClick = { editingTimetable = false }) { Text("Cancel") } }
        )
    }

    editingEntry?.let { entry ->
        var eSection by remember(entry.id) { mutableStateOf(entry.classSectionId.orEmpty()) }
        var eSubject by remember(entry.id) { mutableStateOf(entry.subjectId.orEmpty()) }
        var eTeacher by remember(entry.id) { mutableStateOf(entry.teacherId.orEmpty()) }
        var eVenue by remember(entry.id) { mutableStateOf(entry.venueId.orEmpty()) }
        var eDay by remember(entry.id) { mutableStateOf(entry.dayOfWeek ?: "MONDAY") }
        var eStart by remember(entry.id) { mutableStateOf(entry.startPeriodId.orEmpty()) }
        var eEnd by remember(entry.id) { mutableStateOf(entry.endPeriodId.orEmpty()) }
        AlertDialog(
            onDismissRequest = { editingEntry = null },
            title = { Text("Edit timetable entry") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                    DropdownField("Class section", eSection, state.sections.map { (it.id ?: "") to (it.name ?: it.id.orEmpty()) }) { eSection = it }
                    DropdownField("Subject", eSubject, state.subjects.map { (it.id ?: "") to (it.name ?: it.id.orEmpty()) }) { eSubject = it }
                    DropdownField("Teacher", eTeacher, state.staff.map { (it.id ?: "") to it.displayName }) { eTeacher = it }
                    DropdownField("Venue (optional)", eVenue, listOf("" to "None") + state.venues.map { (it.id ?: "") to (it.name ?: it.id.orEmpty()) }) { eVenue = it }
                    DropdownFieldSimple("Day", eDay, listOf("MONDAY","TUESDAY","WEDNESDAY","THURSDAY","FRIDAY","SATURDAY","SUNDAY")) { eDay = it }
                    DropdownField("Start period", eStart, state.periods.map { (it.id ?: "") to ((it.name ?: "") + " " + (it.startTime ?: "")) }) { eStart = it }
                    DropdownField("End period", eEnd, state.periods.map { (it.id ?: "") to ((it.name ?: "") + " " + (it.endTime ?: "")) }) { eEnd = it }
                }
            },
            confirmButton = {
                SchoolOSButton(
                    onClick = {
                        val id = entry.id ?: return@SchoolOSButton
                        editingEntry = null
                        vm.updateEntry(id, eSection, eSubject, eTeacher, eVenue, eDay, eStart, eEnd)
                    },
                    enabled = !state.busy && eSection.isNotBlank() && eSubject.isNotBlank() && eTeacher.isNotBlank() && eStart.isNotBlank() && eEnd.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = { SchoolOSTextButton(onClick = { editingEntry = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun DropdownFieldSimple(label: String, value: String, options: List<String>, onSelect: (String) -> Unit) {
    DropdownField(label, value, options.map { it to it.prettyLabel() }, onSelect)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DropdownField(label: String, value: String, options: List<Pair<String, String>>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val selected = options.firstOrNull { it.first == value }?.second ?: value
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(value = selected, onValueChange = {}, readOnly = true, label = { Text(label) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) }, modifier = Modifier.menuAnchor().fillMaxWidth())
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (id, name) -> DropdownMenuItem(text = { Text(name) }, onClick = { onSelect(id); expanded = false }) }
        }
    }
}
