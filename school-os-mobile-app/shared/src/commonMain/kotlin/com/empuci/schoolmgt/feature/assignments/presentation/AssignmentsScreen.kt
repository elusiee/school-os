package com.empuci.schoolmgt.feature.assignments.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.platform.ReceiptPicker
import com.empuci.schoolmgt.core.platform.ReceiptPreview
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.assignments.data.*
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun AssignmentsRoute(onBack: () -> Unit, vm: AssignmentsViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    AssignmentsScreen(state = state, onBack = onBack, vm = vm)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AssignmentsScreen(state: AssignmentsState, onBack: () -> Unit, vm: AssignmentsViewModel) {
    val draft = state.draft
    val selected = state.selected
    var search by remember(state.search) { mutableStateOf(state.search) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SchoolOSTopBar(
                title = when {
                    draft != null -> if (draft.id == null) "New assignment" else "Edit assignment"
                    selected != null -> "Assignment"
                    else -> "Assignments"
                },
                leading = { SchoolOSIconAction(onClick = {
                    when {
                        draft != null -> vm.cancelDraft()
                        selected != null -> vm.closeDetail()
                        else -> onBack()
                    }
                }, enabled = !state.busy, description = "Back", icon = Icons.Default.ArrowBack) },
                actions = {
                    if (draft == null && selected == null) {
                        if (state.can("ASSIGNMENT_CREATE")) SchoolOSIconAction(onClick = vm::startCreate, enabled = !state.loading, description = "Create assignment", icon = Icons.Default.Add)
                        SchoolOSIconAction(onClick = vm::refresh, enabled = !state.loading && !state.busy, description = "Refresh", icon = Icons.Default.Refresh)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(SchoolOSSpace.lg), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            state.notice?.let { item { AssistChip(onClick = vm::clearNotice, label = { Text(it) }) } }
            state.error?.let { item { SchoolOSErrorBanner(it) } }
            if (state.loading || state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }

            when {
                draft != null -> item { AssignmentDraftCard(draft, state, vm) }
                selected != null -> {
                    item { AssignmentDetailCard(selected, state, vm) }
                    if (state.can("ASSIGNMENT_TRACK")) {
                        item { SchoolOSSectionHeading("Roster", "Track submission and marks") }
                        state.stats?.let { stats -> item { Text("Submitted ${stats.submitted}/${stats.total} · ${stats.completionPercentage}% · Avg ${stats.averageAwardedScore.asText() ?: "-"}", style = MaterialTheme.typography.bodySmall) } }
                        item {
                            var q by remember(state.selected?.id) { mutableStateOf(state.rosterSearch) }
                            OutlinedTextField(q, { q = it; vm.setRosterSearch(it) }, label = { Text("Search student") }, modifier = Modifier.fillMaxWidth(), singleLine = true, trailingIcon = { IconButton(onClick = vm::applyRosterSearch) { Icon(Icons.Default.Search, contentDescription = "Search roster") } })
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                                listOf("" to "All", "PENDING" to "Pending", "SUBMITTED" to "Submitted").forEach { (v,l) ->
                                    FilterChip(selected = state.rosterStatus == v, onClick = { vm.setRosterStatus(v) }, label = { Text(l) })
                                }
                            }
                        }
                        items(state.roster, key = { it.studentProfileId ?: it.name }) { entry -> RosterRow(entry, state, vm) }
                        if (state.rosterHasMore) item { SchoolOSOutlinedButton(onClick = vm::loadMoreRoster, enabled = !state.loading && !state.busy) { Text("Load more") } }
                        if (state.roster.isEmpty() && !state.loading) item { Text("No roster entries yet.", style = MaterialTheme.typography.bodySmall) }
                    }
                }
                else -> {
                    item {
                        OutlinedTextField(search, { search = it }, label = { Text("Search assignments") }, modifier = Modifier.fillMaxWidth(), singleLine = true, trailingIcon = {
                            IconButton(onClick = { vm.setSearch(search); vm.applyFilters(state.statusFilter) }, enabled = !state.loading) { Icon(Icons.Default.Search, contentDescription = "Search") }
                        })
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                            listOf("" to "All", "DRAFT" to "Draft", "PUBLISHED" to "Published", "ARCHIVED" to "Archived").forEach { (value, label) ->
                                FilterChip(selected = state.statusFilter == value, onClick = { vm.setSearch(search); vm.applyFilters(value) }, label = { Text(label) })
                            }
                        }
                    }
                    state.overview?.let { o -> item { SchoolOSCard { Column(Modifier.padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Overview", style = MaterialTheme.typography.titleSmall)
                        Text("Total ${o.total} · Drafts ${o.drafts} · Published ${o.published} · Archived ${o.archived}", style = MaterialTheme.typography.bodySmall)
                        Text("Recipients ${o.recipients} · Submitted ${o.submitted} · Pending ${o.pending}", style = MaterialTheme.typography.bodySmall)
                    } } } }
                    if (state.rows.isEmpty() && !state.loading) item { Text("No assignments found for this campus.", style = MaterialTheme.typography.bodySmall) }
                    items(state.rows, key = { it.id ?: it.title.orEmpty() }) { row ->
                        SchoolOSListRow(
                            title = row.title ?: "Untitled assignment",
                            subtitle = listOfNotNull(row.assignmentType?.prettyLabel(), row.status?.prettyLabel(), row.subjectName, row.dueDate?.let { "Due $it" }, "${row.submittedCount}/${row.recipientCount} submitted").joinToString(" · "),
                            icon = Icons.Default.Assignment,
                            onClick = { row.id?.let(vm::open) }
                        )
                    }
                    if (state.hasMore) item { SchoolOSOutlinedButton(onClick = vm::loadMore, enabled = !state.loading && !state.busy) { Text("Load more") } }
                }
            }
        }
    }
}

@Composable
private fun AssignmentDetailCard(detail: AssignmentDetailDto, state: AssignmentsState, vm: AssignmentsViewModel) {
    SchoolOSCard {
        Column(Modifier.padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            Text(detail.title ?: "Assignment", style = MaterialTheme.typography.titleMedium)
            Text(listOfNotNull(detail.assignmentType?.prettyLabel(), detail.audience?.prettyLabel(), detail.status?.prettyLabel()).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            detail.description?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            InfoLine("Subject", detail.subjectName)
            InfoLine("Session", detail.academicSessionName)
            InfoLine("Assigned", detail.assignedDate)
            InfoLine("Due", detail.dueDate)
            InfoLine("Marks", detail.allottedMarks.asText())
            InfoLine("Recipients", detail.recipientCount.toString())
            if (detail.targets.isNotEmpty()) Text("Targets: " + detail.targets.mapNotNull { it.targetLabel ?: it.targetType }.joinToString(), style = MaterialTheme.typography.bodySmall)
            if (detail.attachments.isNotEmpty()) {
                Text("Attachments", style = MaterialTheme.typography.titleSmall)
                detail.attachments.forEach { att ->
                    val assetId = att.assetId
                    if (assetId != null) {
                        TextButton(onClick = { vm.openAttachment(att.fileName ?: "Attachment", assetId) }, enabled = !state.busy) { Text(att.fileName ?: "Attachment") }
                    } else {
                        Text(att.fileName ?: "Attachment", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                if (state.can("ASSIGNMENT_UPDATE") && detail.status == "DRAFT") SchoolOSOutlinedButton(onClick = vm::startEdit, enabled = !state.busy) { Text("Edit") }
                if (state.can("ASSIGNMENT_PUBLISH") && detail.status == "DRAFT") SchoolOSButton(onClick = vm::publish, enabled = !state.busy) { Text("Publish") }
                if (state.can("ASSIGNMENT_ARCHIVE") && detail.status != "ARCHIVED") SchoolOSOutlinedButton(onClick = vm::archive, enabled = !state.busy) { Text("Archive") }
            }
        }
    }
}

@Composable
private fun RosterRow(entry: RosterEntryDto, state: AssignmentsState, vm: AssignmentsViewModel) {
    var score by remember(entry.studentProfileId, entry.awardedScore) { mutableStateOf(entry.awardedScore.asText().orEmpty()) }
    var feedback by remember(entry.studentProfileId, entry.feedback) { mutableStateOf(entry.feedback.orEmpty()) }
    var status by remember(entry.studentProfileId, entry.status) { mutableStateOf(entry.status ?: "PENDING") }
    SchoolOSCard {
        Column(Modifier.padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
            Text(entry.name, style = MaterialTheme.typography.titleSmall)
            Text(listOfNotNull(entry.classSectionName, entry.admissionNumber, status.prettyLabel()).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            if (state.can("ASSIGNMENT_TRACK") || state.can("ASSIGNMENT_SCORE")) {
                Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                    FilterChip(selected = status == "PENDING", onClick = { status = "PENDING" }, label = { Text("Pending") })
                    FilterChip(selected = status == "SUBMITTED", onClick = { status = "SUBMITTED" }, label = { Text("Submitted") })
                }
                OutlinedTextField(value = score, onValueChange = { score = it }, label = { Text("Score") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = feedback, onValueChange = { feedback = it }, label = { Text("Feedback") }, modifier = Modifier.fillMaxWidth())
                SchoolOSOutlinedButton(onClick = { entry.studentProfileId?.let { vm.recordCompletion(it, status, score, feedback) } }, enabled = !state.busy && entry.studentProfileId != null) { Text("Save") }
            } else {
                InfoLine("Score", entry.awardedScore.asText())
                InfoLine("Feedback", entry.feedback)
            }
        }
    }
}

@Composable
private fun AssignmentDraftCard(draft: AssignmentDraft, state: AssignmentsState, vm: AssignmentsViewModel) {
    val sectionOptions = state.sections.filter { draft.classId.isBlank() || it.classId == draft.classId }
    SchoolOSCard {
        Column(Modifier.padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            OutlinedTextField(draft.title, { vm.updateDraft { d -> d.copy(title = it) } }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(draft.description, { vm.updateDraft { d -> d.copy(description = it) } }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            DropdownFieldSimple("Type", draft.assignmentType, listOf("HOMEWORK","CLASSWORK","PROJECT","HOLIDAY_PROJECT","RESEARCH","REVISION","OTHER")) { vm.updateDraft { d -> d.copy(assignmentType = it) } }
            DropdownFieldSimple("Audience", draft.audience, listOf("CLASS_SECTION","CLASS_SECTIONS","CLASS","SUBJECT","BRANCH","SCHOOL")) { vm.updateDraft { d -> d.copy(audience = it) } }
            DropdownField("Session", draft.academicSessionId, state.sessions.map { it.id.orEmpty() to (it.name ?: it.id.orEmpty()) }) { vm.updateDraft { d -> d.copy(academicSessionId = it) } }
            DropdownField("Subject (optional)", draft.subjectId, listOf("" to "None") + state.subjects.map { it.id.orEmpty() to (it.name ?: it.id.orEmpty()) }) { vm.updateDraft { d -> d.copy(subjectId = it) } }
            DropdownField("Class (optional)", draft.classId, listOf("" to "None") + state.classes.map { it.id.orEmpty() to (it.name ?: it.id.orEmpty()) }) { vm.updateDraft { d -> d.copy(classId = it, classSectionIds = emptySet()) } }
            if (draft.audience in listOf("CLASS_SECTION", "CLASS_SECTIONS", "SUBJECT")) {
                Text("Class sections", style = MaterialTheme.typography.titleSmall)
                sectionOptions.forEach { section ->
                    val id = section.id ?: return@forEach
                    val selected = id in draft.classSectionIds
                    Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                        FilterChip(selected = selected, onClick = { vm.toggleSection(id) }, label = { Text(section.name ?: id) })
                    }
                }
                if (sectionOptions.isEmpty()) Text("No class sections available.", style = MaterialTheme.typography.bodySmall)
            }
            OutlinedTextField(draft.assignedDate, { vm.updateDraft { d -> d.copy(assignedDate = it) } }, label = { Text("Assigned date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(draft.dueDate, { vm.updateDraft { d -> d.copy(dueDate = it) } }, label = { Text("Due date (optional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(draft.allottedMarks, { vm.updateDraft { d -> d.copy(allottedMarks = it) } }, label = { Text("Marks (optional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)

            Text("Attachments", style = MaterialTheme.typography.titleSmall)
            draft.attachmentNames.forEachIndexed { index, name ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.removeAttachment(index) }, enabled = !state.busy) { Text("Remove") }
                }
            }
            ReceiptPicker(enabled = !state.busy, onPicked = { name, bytes -> vm.uploadAttachment(name, bytes) }, onError = { vm.clearNotice(); })

            Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                SchoolOSOutlinedButton(onClick = vm::cancelDraft, enabled = !state.busy) { Text("Cancel") }
                SchoolOSButton(onClick = vm::saveDraft, enabled = !state.busy) { Text("Save") }
            }
            Text("MVP+: supports section multi-select and attachment upload. Student-specific targeting can be added next.", style = MaterialTheme.typography.bodySmall)
        }
    }

    state.attachment?.let { (name, bytes) ->
        androidx.compose.ui.window.Dialog(onDismissRequest = vm::clearAttachment) {
            Surface(shape = MaterialTheme.shapes.large, tonalElevation = 2.dp) {
                Column(Modifier.padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                    Text(name, style = MaterialTheme.typography.titleSmall)
                    ReceiptPreview(bytes = bytes)
                    SchoolOSOutlinedButton(onClick = vm::clearAttachment) { Text("Close") }
                }
            }
        }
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
        OutlinedTextField(
            value = selected, onValueChange = {}, readOnly = true, label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.menuAnchor().fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (id, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = { onSelect(id); expanded = false })
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String?) {
    if (!value.isNullOrBlank()) Text("$label: $value", style = MaterialTheme.typography.bodySmall)
}
