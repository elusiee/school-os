package com.empuci.schoolmgt.feature.parentportal.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.platform.ReceiptPreview
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun ChildScheduleRoute(onBack: () -> Unit, initialChildId: String? = null, vm: ParentPortalViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refresh(initialChildId, "Timetable") }
    ChildScheduleScreen(state, vm, onBack)
}

@Composable
internal fun ChildScheduleScreen(s: ParentPortalState, vm: ParentPortalViewModel, onBack: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf("Timetable") }
    LaunchedEffect(s.tab) { if (s.tab in listOf("Timetable","Assessments")) tab = s.tab }
    val tabs = buildList { if (s.canTimetable) add("Timetable"); if (s.canAssessments) add("Assessments") }
    val active = tab.takeIf { it in tabs } ?: tabs.firstOrNull() ?: "Timetable"
    SchoolOSNavigationDraftGuard(false, s.busy)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
            SchoolOSTopBar("Child schedule", leading = { SchoolOSIconAction(onClick = onBack, enabled = !s.busy, description = "Back", icon = Icons.Default.ArrowBack) },
                actions = { SchoolOSIconAction(onClick = vm::refresh, enabled = !s.loading && !s.busy, description = "Refresh", icon = Icons.Default.Refresh) })
        }) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                if (s.loading || s.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (tabs.size > 1) ScrollableTabRow(tabs.indexOf(active).coerceAtLeast(0), containerColor = MaterialTheme.colorScheme.background, edgePadding = SchoolOSSpace.screen) {
                    tabs.forEach { name -> Tab(selected = active == name, onClick = { tab = name; vm.selectTab(name) }, text = { Text(name) }) }
                }
                LazyColumn(Modifier.fillMaxSize().widthIn(max = SchoolOSSize.contentMax).align(Alignment.CenterHorizontally),
                    contentPadding = PaddingValues(SchoolOSSpace.screen), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                    if (s.children.isNotEmpty()) {
                        item { SchoolOSSectionHeading("Child", "Published timetable and assessment dates for a linked child") }
                        items(s.children, key = { "child-" + it.studentProfileId.orEmpty() }) { child ->
                            val selected = s.childId == child.studentProfileId
                            SchoolOSListRow(child.displayName, listOfNotNull(child.admissionNumber, child.classSectionName, child.branchName).joinToString(" · "),
                                icon = Icons.Default.School, onClick = if (!s.loading) {{ child.studentProfileId?.let(vm::selectChild) }} else null,
                                trailing = if (selected) ({ SchoolOSStatusPill("Selected", SchoolOSStatus.Success) }) else null)
                        }
                    } else if (!s.loading) {
                        item { SchoolOSEmptyState("No children linked", "Ask the school office to link your account to your children. Once linked, their schedules appear here.") }
                    }
                    s.error?.let { item { SchoolOSErrorBanner(it) } }
                    when (active) {
                        "Timetable" -> {
                            if (s.timetables.isEmpty() && !s.loading && s.childId != null) item { Text("No published timetable is available yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            s.timetables.forEach { timetable ->
                                item { SchoolOSSectionHeading(timetable.title, timetable.subtitle) }
                                if (timetable.entries.isEmpty()) item { Text("No periods published for this timetable.", style = MaterialTheme.typography.bodySmall) }
                                items(timetable.entries, key = { "tt-" + (it.id ?: it.subject ?: it.whenText) }) { entry ->
                                    SchoolOSListRow(entry.subject, listOfNotNull(entry.whenText, entry.teacherName?.let { "Teacher: $it" }, entry.venueName?.let { "Venue: $it" }).joinToString("\n"), icon = Icons.Default.Schedule)
                                }
                            }
                        }
                        "Assessments" -> {
                            if (s.assessments.isEmpty() && !s.loading && s.childId != null) item { Text("No scheduled assessments found.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            items(s.assessments, key = { "as-" + (it.id ?: it.title + it.whenText) }) { assessment ->
                                SchoolOSListRow(assessment.title, listOfNotNull(assessment.whenText, assessment.subjectName, assessment.venueName?.let { "Venue: $it" }, assessment.candidateCount?.let { "$it candidates" }, assessment.status).joinToString("\n"),
                                    icon = Icons.Default.FactCheck, trailing = { SchoolOSStatusPill(assessment.status?.replace('_', ' ') ?: "Scheduled") })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChildAssignmentsRoute(onBack: () -> Unit, initialChildId: String? = null, vm: ParentPortalViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refresh(initialChildId, "Assignments") }
    ChildAssignmentsScreen(state, vm, onBack)
}

@Composable
internal fun ChildAssignmentsScreen(s: ParentPortalState, vm: ParentPortalViewModel, onBack: () -> Unit) {
    var filter by rememberSaveable { mutableStateOf("ALL") }
    val rows = s.assignments.filter { filter == "ALL" || it.completionStatus == filter }
    SchoolOSNavigationDraftGuard(false, s.busy)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
            SchoolOSTopBar("Assignments", leading = { SchoolOSIconAction(onClick = onBack, enabled = !s.busy, description = "Back", icon = Icons.Default.ArrowBack) },
                actions = { SchoolOSIconAction(onClick = vm::refresh, enabled = !s.loading && !s.busy, description = "Refresh", icon = Icons.Default.Refresh) })
        }) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                if (s.loading || s.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                LazyColumn(Modifier.fillMaxSize().widthIn(max = SchoolOSSize.contentMax).align(Alignment.CenterHorizontally),
                    contentPadding = PaddingValues(SchoolOSSpace.screen), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                    if (s.children.isNotEmpty()) {
                        item { SchoolOSSectionHeading("Child", "Homework, classwork and projects published for your children") }
                        items(s.children, key = { "child-" + it.studentProfileId.orEmpty() }) { child ->
                            val selected = s.childId == child.studentProfileId
                            SchoolOSListRow(child.displayName, listOfNotNull(child.admissionNumber, child.classSectionName, child.branchName).joinToString(" · "),
                                icon = Icons.Default.School, onClick = if (!s.loading) {{ child.studentProfileId?.let(vm::selectChild); vm.selectTab("Assignments") }} else null,
                                trailing = if (selected) ({ SchoolOSStatusPill("Selected", SchoolOSStatus.Success) }) else null)
                        }
                        item { SchoolOSChoiceChips(listOf("ALL" to "All", "PENDING" to "Pending", "SUBMITTED" to "Submitted"), filter, { filter = it }, enabled = !s.loading) }
                    } else if (!s.loading) {
                        item { SchoolOSEmptyState("No linked children", "Once a child is linked to your account, their assignments will appear here.") }
                    }
                    s.error?.let { item { SchoolOSErrorBanner(it) } }
                    if (s.childId != null && rows.isEmpty() && !s.loading) item {
                        Text(if (filter == "ALL") "No assignments have been published for this child." else "No ${filter.lowercase()} assignments for this child.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items(rows, key = { "a-" + it.id.orEmpty() }) { assignment ->
                        SchoolOSListRow(assignment.title ?: "Assignment", assignment.subtitle, icon = Icons.Default.Assignment,
                            onClick = if (!s.loading) {{ assignment.id?.let(vm::openAssignment) }} else null,
                            trailing = { SchoolOSStatusPill(assignment.completionStatus ?: assignment.status ?: "Assigned") })
                    }
                }
            }
        }
    }

    s.selectedAssignment?.let { assignment ->
        SchoolOSSheet(assignment.title ?: "Assignment", vm::closeAssignment) {
            SchoolOSKeyValueRow("Subject", assignment.subjectName ?: "-")
            SchoolOSKeyValueRow("Type", assignment.assignmentType ?: "-")
            SchoolOSKeyValueRow("Assigned", assignment.assignedDate?.take(10) ?: "-")
            SchoolOSKeyValueRow("Due", assignment.dueDate?.take(10) ?: "-")
            SchoolOSKeyValueRow("Marks", assignment.marksText ?: "-")
            SchoolOSKeyValueRow("Score", assignment.scoreText ?: "-")
            SchoolOSKeyValueRow("Status", assignment.completionStatus ?: assignment.status ?: "-")
            assignment.description?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            assignment.feedback?.takeIf { it.isNotBlank() }?.let { SchoolOSKeyValueRow("Feedback", it) }
            assignment.attachments.forEach { attachment ->
                val assetId = attachment.assetId
                val name = attachment.fileName ?: "Attachment"
                if (assetId != null) SchoolOSListRow(name, listOfNotNull(attachment.contentType, attachment.sizeBytes?.let { "$it bytes" }).joinToString(" · "),
                    icon = Icons.Default.Attachment, onClick = { vm.downloadAttachment(assetId, name) })
            }
        }
    }

    s.attachment?.let { (name, bytes) ->
        androidx.compose.ui.window.Dialog(onDismissRequest = vm::clearAttachment, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                    SchoolOSTopBar(name, leading = { SchoolOSIconAction(onClick = vm::clearAttachment, description = "Close attachment", icon = Icons.Default.Close) })
                    ReceiptPreview(bytes)
                }
            }
        }
    }
}
