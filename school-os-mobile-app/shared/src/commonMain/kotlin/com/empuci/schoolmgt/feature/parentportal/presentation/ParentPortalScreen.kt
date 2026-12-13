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
import com.empuci.schoolmgt.feature.parentportal.data.*
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun ParentPortalRoute(onBack: () -> Unit, vm: ParentPortalViewModel = koinViewModel(), initialChildId: String? = null, initialTab: String = "Timetable") {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refresh(initialChildId, initialTab) }
    ParentPortalScreen(state, vm, onBack)
}

@Composable
internal fun ParentPortalScreen(s: ParentPortalState, vm: ParentPortalViewModel, onBack: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf("Timetable") }
    LaunchedEffect(s.tab) { tab = s.tab }
    val ownTabs = buildList {
        if (s.canTimetable) add("Timetable")
        if (s.canAssessments) add("Assessments")
    }
    val childTabs = buildList {
        if (s.canTimetable) add("Timetable")
        if (s.canAssessments) add("Assessments")
        if (s.canAssignments) add("Assignments")
    }
    val tabs = if (s.childId == null) ownTabs else childTabs
    val active = tab.takeIf { it in tabs } ?: tabs.firstOrNull() ?: "Timetable"

    SchoolOSNavigationDraftGuard(false, s.busy)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
            SchoolOSTopBar("My schedule", leading = {
                SchoolOSIconAction(onClick = onBack, enabled = !s.busy, description = "Back", icon = Icons.Default.ArrowBack)
            }, actions = {
                SchoolOSIconAction(onClick = vm::refresh, enabled = !s.loading && !s.busy,
                    description = "Refresh schedule", icon = Icons.Default.Refresh)
            })
        }) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                if (s.loading || s.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (tabs.isNotEmpty() && tabs.size > 1) ScrollableTabRow(tabs.indexOf(active).coerceAtLeast(0),
                    containerColor = MaterialTheme.colorScheme.background, edgePadding = SchoolOSSpace.screen) {
                    tabs.forEach { name -> Tab(selected = active == name, onClick = { tab = name; vm.selectTab(name) }, text = { Text(name) }) }
                }
                LazyColumn(Modifier.fillMaxSize().widthIn(max = SchoolOSSize.contentMax).align(Alignment.CenterHorizontally),
                    contentPadding = PaddingValues(SchoolOSSpace.screen), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                    if (s.children.isNotEmpty()) {
                        item { SchoolOSSectionHeading("Whose schedule?", "Choose a linked child or view your own") }
                        item {
                            SchoolOSListRow("My schedule", "Your own classes and assessments",
                                icon = Icons.Default.Person, onClick = if (!s.loading) vm::selectMySchedule else null,
                                trailing = if (s.childId == null) ({ SchoolOSStatusPill("Selected", SchoolOSStatus.Success) }) else null)
                        }
                        items(s.children, key = { it.studentProfileId.orEmpty() }) { child ->
                            SchoolOSListRow(child.displayName,
                                listOfNotNull(child.admissionNumber, child.classSectionName, child.branchName).joinToString(" · "),
                                icon = Icons.Default.School, onClick = if (!s.loading) {{ child.studentProfileId?.let(vm::selectChild) }} else null,
                                trailing = if (s.childId == child.studentProfileId) ({ SchoolOSStatusPill("Selected", SchoolOSStatus.Success) }) else null)
                        }
                    }
                    s.error?.let { item { SchoolOSErrorBanner(it) } }
                    s.notice?.let { item { Text(it, style = MaterialTheme.typography.bodySmall) } }

                    when (active) {
                        "Timetable" -> {
                            if (s.timetables.isEmpty() && !s.loading) item {
                                Text("No published timetable is available yet.", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            s.timetables.forEach { timetable ->
                                item { SchoolOSSectionHeading(timetable.title, timetable.subtitle) }
                                if (timetable.entries.isEmpty()) item {
                                    Text("No periods published for this timetable.", style = MaterialTheme.typography.bodySmall)
                                }
                                items(timetable.entries, key = { it.id ?: it.subject ?: it.whenText }) { entry ->
                                    SchoolOSListRow(entry.subject,
                                        listOfNotNull(entry.whenText, entry.teacherName?.let { "Teacher: $it" },
                                            entry.venueName?.let { "Venue: $it" }).joinToString("\n"),
                                        icon = Icons.Default.Schedule)
                                }
                            }
                        }
                        "Assessments" -> {
                            if (s.assessments.isEmpty() && !s.loading) item {
                                Text("No scheduled assessments found.", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            items(s.assessments, key = { it.id ?: it.title + it.whenText }) { assessment ->
                                SchoolOSListRow(assessment.title,
                                    listOfNotNull(assessment.whenText, assessment.subjectName,
                                        assessment.venueName?.let { "Venue: $it" },
                                        assessment.candidateCount?.let { "$it candidates" },
                                        assessment.status).joinToString("\n"),
                                    icon = Icons.Default.FactCheck,
                                    trailing = { SchoolOSStatusPill(assessment.status?.replace('_', ' ') ?: "Scheduled") })
                            }
                        }
                        "Assignments" -> {
                            if (s.assignments.isEmpty() && !s.loading) item {
                                Text("No assignments have been shared for this child.", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            items(s.assignments, key = { it.id.orEmpty() }) { assignment ->
                                SchoolOSListRow(assignment.title ?: "Assignment", assignment.subtitle,
                                    icon = Icons.Default.Assignment,
                                    onClick = if (!s.loading) {{ assignment.id?.let(vm::openAssignment) }} else null,
                                    trailing = { SchoolOSStatusPill(assignment.completionStatus ?: assignment.status ?: "Assigned") })
                            }
                        }
                    }
                }
            }
        }
    }

    s.selectedAssignment?.let { assignment ->
        SchoolOSSheet(assignment.title ?: "Assignment", vm::closeAssignment) {
            SchoolOSKeyValueRow("Subject", assignment.subjectName ?: "—")
            SchoolOSKeyValueRow("Type", assignment.assignmentType ?: "—")
            SchoolOSKeyValueRow("Assigned", assignment.assignedDate?.take(10) ?: "—")
            SchoolOSKeyValueRow("Due", assignment.dueDate?.take(10) ?: "—")
            SchoolOSKeyValueRow("Marks", assignment.marksText ?: "—")
            SchoolOSKeyValueRow("Score", assignment.scoreText ?: "—")
            SchoolOSKeyValueRow("Status", assignment.completionStatus ?: assignment.status ?: "—")
            assignment.description?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            assignment.feedback?.takeIf { it.isNotBlank() }?.let { SchoolOSKeyValueRow("Feedback", it) }
            assignment.attachments.forEach { attachment ->
                val assetId = attachment.assetId
                val name = attachment.fileName ?: "Attachment"
                if (assetId != null) SchoolOSListRow(name,
                    listOfNotNull(attachment.contentType, attachment.sizeBytes?.let { "$it bytes" }).joinToString(" · "),
                    icon = Icons.Default.Attachment, onClick = { vm.downloadAttachment(assetId, name) })
            }
        }
    }

    s.attachment?.let { (name, bytes) ->
        androidx.compose.ui.window.Dialog(onDismissRequest = vm::clearAttachment,
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                    SchoolOSTopBar(name, leading = {
                        SchoolOSIconAction(onClick = vm::clearAttachment, description = "Close attachment", icon = Icons.Default.Close)
                    })
                    ReceiptPreview(bytes)
                }
            }
        }
    }
}

@Composable
fun PublicScheduleSettingsRoute(onBack: () -> Unit, vm: ParentPortalViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadSettings() }
    val settings = state.settings
    var timetableEnabled by remember(settings) { mutableStateOf(settings?.publicTimetableEnabled == true) }
    var teachers by remember(settings) { mutableStateOf(settings?.publicShowTeacherNames == true) }
    var rooms by remember(settings) { mutableStateOf(settings?.publicShowRoomNames == true) }
    var timetableIndex by remember(settings) { mutableStateOf(settings?.publicTimetableSearchEngineIndexing == true) }
    var assessmentsEnabled by remember(settings) { mutableStateOf(settings?.publicAssessmentsEnabled == true) }
    var invigilators by remember(settings) { mutableStateOf(settings?.publicAssessmentsShowInvigilatorNames == true) }
    var venues by remember(settings) { mutableStateOf(settings?.publicAssessmentsShowVenues == true) }
    var assessmentIndex by remember(settings) { mutableStateOf(settings?.publicAssessmentsSearchEngineIndexing == true) }
    var formsEnabled by remember(settings) { mutableStateOf(settings?.publicFormsEnabled == true) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
            SchoolOSTopBar("Public schedule & form access", leading = {
                SchoolOSIconAction(onClick = onBack, enabled = !state.busy, description = "Back", icon = Icons.Default.ArrowBack)
            })
        }) { padding ->
            LazyColumn(Modifier.padding(padding).fillMaxSize().widthIn(max = SchoolOSSize.contentMax),
                contentPadding = PaddingValues(SchoolOSSpace.screen), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                if (state.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                state.error?.let { item { SchoolOSErrorBanner(it) } }
                state.notice?.let { item { Text(it, style = MaterialTheme.typography.bodySmall) } }
                if (settings == null && !state.loading) item {
                    Text("Public schedule settings are not available for this campus.", style = MaterialTheme.typography.bodySmall)
                }
                if (settings != null) {
                    item { SchoolOSSectionHeading("Published timetable", "Control what visitors outside the school can see") }
                    item {
                        SwitchRow("Timetable is public", timetableEnabled) { timetableEnabled = it }
                        SwitchRow("Show teacher names", teachers) { teachers = it }
                        SwitchRow("Show room names", rooms) { rooms = it }
                        SwitchRow("Allow search indexing", timetableIndex) { timetableIndex = it }
                        SchoolOSCenteredAction {
                            SchoolOSOutlinedButton(onClick = {
                                vm.saveTimetableAccess(timetableEnabled, teachers, rooms, timetableIndex)
                            }, enabled = !state.busy && state.canManageTimetableAccess) { Text("Save timetable access") }
                        }
                    }
                    item { SchoolOSSectionHeading("Published forms", "Control whether published forms can be opened from a shared link") }
                item {
                    SwitchRow("Allow public form access", formsEnabled) { formsEnabled = it }
                    Text("Published standalone forms that allow public access can be opened and submitted from a shared link without signing in.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    SchoolOSCenteredAction {
                        SchoolOSOutlinedButton(onClick = {
                            vm.saveFormAccess(formsEnabled)
                        }, enabled = !state.busy && state.canManageFormAccess) { Text("Save form access") }
                    }
                }
                item { SchoolOSSectionHeading("Published assessments", "Applies to the public assessment schedule") }
                    item {
                        SwitchRow("Assessments are public", assessmentsEnabled) { assessmentsEnabled = it }
                        SwitchRow("Show invigilator names", invigilators) { invigilators = it }
                        SwitchRow("Show venues", venues) { venues = it }
                        SwitchRow("Allow search indexing", assessmentIndex) { assessmentIndex = it }
                        SchoolOSCenteredAction {
                            SchoolOSOutlinedButton(onClick = {
                                vm.saveAssessmentAccess(assessmentsEnabled, invigilators, venues, assessmentIndex)
                            }, enabled = !state.busy && state.canManageAssessmentAccess) { Text("Save assessment access") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked, onChange)
    }
}
