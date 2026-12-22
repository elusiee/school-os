package com.empuci.schoolmgt.feature.academicsetup.presentation

import androidx.compose.runtime.saveable.rememberSaveable
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.feature.academicsetup.data.SchoolClassDto
import com.empuci.schoolmgt.feature.academicsetup.data.SchoolClassSectionDto
import com.empuci.schoolmgt.feature.academicsetup.data.SchoolSubjectDto
import org.koin.compose.viewmodel.koinViewModel

private val ink: Color @Composable get() = MaterialTheme.colorScheme.onSurface
private val muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val background: Color @Composable get() = MaterialTheme.colorScheme.background
private val accent: Color @Composable get() = MaterialTheme.colorScheme.primary

private val categories = listOf(
    "CRECHE" to "Creche",
    "NURSERY" to "Nursery",
    "PRIMARY" to "Primary",
    "JUNIOR_SECONDARY" to "Junior secondary",
    "SENIOR_SECONDARY" to "Senior secondary"
)
private fun categoryName(value: String?): String =
    categories.firstOrNull { it.first == value }?.second ?: "Other"

private data class ConfirmDelete(val subject: String, val detail: String, val action: () -> Unit)

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("OPT_IN_USAGE", "OPT_IN_USAGE_ERROR")
@Composable
fun AcademicSetupRoute(onBack: () -> Unit) {
    val viewModel = koinViewModel<AcademicSetupViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    SchoolOSNavigationDraftGuard(false, state.busy)
    val feedback = remember { SnackbarHostState() }
    LaunchedEffect(state.message) { state.message?.let { feedback.showSnackbar(it) } }
    var tab by remember { mutableIntStateOf(0) }
    var editingClass by remember { mutableStateOf<SchoolClassDto?>(null) }
    var submittedForm by remember { mutableStateOf(false) }
    var creatingClass by remember { mutableStateOf(false) }
    var editingSection by remember { mutableStateOf<SchoolClassSectionDto?>(null) }
    var creatingSection by remember { mutableStateOf(false) }
    var editingSubject by remember { mutableStateOf<SchoolSubjectDto?>(null) }
    var creatingSubject by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf<ConfirmDelete?>(null) }
    var teachingSectionId by remember { mutableStateOf<String?>(null) }

    fun navigateBack() {
        when {
            delete != null -> delete = null
            teachingSectionId != null -> { teachingSectionId = null; viewModel.closeTeaching() }
            editingClass != null || creatingClass -> { editingClass = null; creatingClass = false }
            editingSection != null || creatingSection -> { editingSection = null; creatingSection = false }
            editingSubject != null || creatingSubject -> { editingSubject = null; creatingSubject = false }
            else -> onBack()
        }
    }
    BackHandler(enabled = teachingSectionId == null) { navigateBack() }
    LaunchedEffect(state.branchId) {
        // Editing must never carry across a campus switch.
        editingClass = null
        creatingClass = false
        editingSection = null
        creatingSection = false
        editingSubject = null
        creatingSubject = false
        delete = null
        teachingSectionId = null
        viewModel.closeTeaching()
    }

    if (teachingSectionId != null) {
        val current = state.sections.firstOrNull { it.id == teachingSectionId }
        if (current != null) {
            SectionTeachingScreen(
                section = current,
                state = state,
                onBack = { teachingSectionId = null; viewModel.closeTeaching() },
                onRefresh = { viewModel.openTeaching(current.id.orEmpty()) },
                onAssignClassTeacher = { teacherId -> viewModel.assignClassTeacher(current, teacherId) },
                onAddSubject = { subjectId, teacherId ->
                    viewModel.assignSectionSubject(current.id.orEmpty(), subjectId, teacherId)
                },
                onRemoveSubject = { subjectId ->
                    viewModel.removeSectionSubject(current.id.orEmpty(), subjectId)
                }
            )
        } else {
            // The section may have been deleted during refresh.
            LaunchedEffect(teachingSectionId) { teachingSectionId = null; viewModel.closeTeaching() }
        }
        return
    }

    Scaffold(
        snackbarHost = { SnackbarHost(feedback) },
        containerColor = background,
        topBar = {
            SchoolOSScreenHeader("Academic setup", onBack = { navigateBack() }, subtitle = "Classes · Sections · Subjects")
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.surface) {
                listOf("Classes", "Sections", "Subjects").forEachIndexed { index, label ->
                    Tab(
                        selected = tab == index,
                        onClick = { tab = index; viewModel.clearFeedback() },
                        text = { Text(label, fontWeight = if (tab == index) FontWeight.Bold else FontWeight.Normal) }
                    )
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(SchoolOSSpace.lg),
                verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)
            ) {
                item {
                    WhitePanel {
                        Text("School catalog", fontWeight = FontWeight.SemiBold, color = ink)
                        Text(
                            if (state.branchId == null)
                                "Whole-school context. Classes and subjects are shared; choose a campus for class sections."
                            else
                                "Classes and subjects are shared across the school. Class sections belong to the selected campus.",
                            fontSize = MaterialTheme.typography.bodySmall.fontSize, color = muted, lineHeight = MaterialTheme.typography.labelLarge.lineHeight
                        )
                    }
                }
                if (state.error != null) {
                    item {
                        WhitePanel {
                            Text("Could not complete everything", color = ink, fontWeight = FontWeight.SemiBold)
                            Text(state.error.orEmpty(), fontSize = MaterialTheme.typography.bodySmall.fontSize, color = muted)
                            SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = viewModel::refresh, enabled = !state.busy) { Text("Retry") } }
                        }
                    }
                }
                
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            when (tab) { 0 -> "Classes"; 1 -> "Class sections"; else -> "Subjects" },
                            color = ink, fontWeight = FontWeight.Bold, fontSize = MaterialTheme.typography.headlineSmall.fontSize,
                            modifier = Modifier.weight(1f)
                        )
                        SchoolOSIconAction(onClick = viewModel::refresh, enabled = !state.loading && !state.busy, description = "Refresh", icon = Icons.Filled.Refresh)
                    }
                }
                when (tab) {
                    0 -> {
                        if (state.canCreateClass) {
                            item { AddButton("Add class", state.busy) { creatingClass = true } }
                        }
                        if (!state.canViewClasses) {
                            item { Hint("CLASS_VIEW permission is required to view classes.") }
                        } else if (state.loading) {
                            item { BusyPanel() }
                        } else if (state.classes.isEmpty()) {
                            item { Hint("No classes yet. Create the first class above, or refresh.") }
                        } else {
                            items(state.classes, key = { it.id ?: "class-${it.name}-${it.sequence}" }) { schoolClass ->
                                CatalogEntry(
                                    title = schoolClass.name ?: "Unnamed class",
                                    details = "${categoryName(schoolClass.sectionCategory)} · Order ${schoolClass.sequence ?: "—"}",
                                    active = schoolClass.isActive,
                                    busy = state.busy,
                                    canEdit = state.canUpdateClass,
                                    canDelete = state.canDeleteClass,
                                    onEdit = { editingClass = schoolClass },
                                    onReactivate = { schoolClass.id?.let(viewModel::reactivateClass) },
                                    onDelete = {
                                        schoolClass.id?.let { id ->
                                            delete = ConfirmDelete("Delete class?", "Delete ${schoolClass.name}? The server may reject deletion when class sections or students depend on it.") {
                                                viewModel.deleteClass(id)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                    1 -> {
                        if (state.branchId == null) {
                            item { Hint("Select a campus from the Home dashboard to view or manage its class sections.") }
                        } else {
                            if (state.canCreateSection) {
                                item { AddButton("Add class section", state.busy) { creatingSection = true } }
                            }
                            if (!state.canViewSections) {
                                item { Hint("CLASS_SECTION_VIEW permission is required to view class sections.") }
                            } else if (state.loading) {
                                item { BusyPanel() }
                            } else if (state.sections.isEmpty()) {
                                item { Hint("No sections for this campus yet.") }
                            } else {
                                items(state.sections, key = { it.id ?: "section-${it.name}-${it.className}" }) { section ->
                                    CatalogEntry(
                                        title = "${section.className ?: "Class"} · ${section.name ?: "Section"}",
                                        details = buildString {
                                            append(section.academicSessionName ?: "Academic session unavailable")
                                            append(" · Capacity ${section.capacity ?: "—"}")
                                            if (!section.classTeacherName.isNullOrBlank()) append(" · ${section.classTeacherName}")
                                        },
                                        active = section.isActive,
                                        busy = state.busy,
                                        canEdit = state.canUpdateSection,
                                        canDelete = state.canDeleteSection,
                                        onEdit = { editingSection = section },
                                        onReactivate = { section.id?.let(viewModel::reactivateSection) },
                                        onTeaching = {
                                            section.id?.let { id ->
                                                teachingSectionId = id
                                                viewModel.openTeaching(id)
                                            }
                                        },
                                        onDelete = {
                                            section.id?.let { id ->
                                                delete = ConfirmDelete("Delete class section?", "Delete ${section.name ?: "this section"}? The server may reject deletion when student enrollments depend on it.") {
                                                    viewModel.deleteSection(id)
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        if (state.canCreateSubject) {
                            item { AddButton("Add subject", state.busy) { creatingSubject = true } }
                        }
                        if (!state.canViewSubjects) {
                            item { Hint("SUBJECT_VIEW permission is required to view subjects.") }
                        } else if (state.loading) {
                            item { BusyPanel() }
                        } else if (state.subjects.isEmpty()) {
                            item { Hint("No subjects yet. Create the first subject above, or refresh.") }
                        } else {
                            items(state.subjects, key = { it.id ?: "subject-${it.code}" }) { subject ->
                                CatalogEntry(
                                    title = subject.name ?: "Unnamed subject",
                                    details = "Code: ${subject.code ?: "—"}",
                                    active = subject.isActive,
                                    busy = state.busy,
                                    canEdit = state.canUpdateSubject,
                                    canDelete = state.canDeleteSubject,
                                    onEdit = { editingSubject = subject },
                                    onReactivate = { subject.id?.let(viewModel::reactivateSubject) },
                                    onDelete = {
                                        subject.id?.let { id ->
                                            delete = ConfirmDelete("Delete subject?", "Delete ${subject.name}? This may affect subject assignments and results.") {
                                                viewModel.deleteSubject(id)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(submittedForm, state.message, state.busy) {
        if (submittedForm && !state.busy && state.message != null && state.error == null) {
            editingClass = null; creatingClass = false
            editingSubject = null; creatingSubject = false
            editingSection = null; creatingSection = false
            submittedForm = false
        }
    }
    if (creatingClass || editingClass != null) {
        ClassEditorDialog(
            busy = state.busy, error = state.error,
            existing = editingClass,
            onDismiss = { editingClass = null; creatingClass = false; submittedForm = false },
            onSave = { id, name, category, sequence, active ->
                viewModel.clearFeedback(); submittedForm = true
                viewModel.saveClass(id, name, category, sequence, active)

            }
        )
    }
    if (creatingSubject || editingSubject != null) {
        SubjectEditorDialog(
            busy = state.busy, error = state.error,
            existing = editingSubject,
            onDismiss = { editingSubject = null; creatingSubject = false; submittedForm = false },
            onSave = { id, name, code, active ->
                viewModel.clearFeedback(); submittedForm = true
                viewModel.saveSubject(id, name, code, active)

            }
        )
    }
    if (creatingSection || editingSection != null) {
        SectionEditorDialog(
            busy = state.busy, error = state.error,
            existing = editingSection,
            classes = state.classes,
            sessions = state.sessions.mapNotNull { entry -> entry.id?.let { id -> id to (entry.name ?: "Session") } },
            canSelectClass = state.canViewClasses,
            canSelectSession = state.canViewSessions,
            onDismiss = { editingSection = null; creatingSection = false; submittedForm = false },
            onSave = { id, name, classId, sessionId, capacity, active ->
                viewModel.clearFeedback(); submittedForm = true
                viewModel.saveSection(id, name, classId, sessionId, capacity, active)

            }
        )
    }
    delete?.let { pending ->
        AlertDialog(
            onDismissRequest = { delete = null },
            title = { Text(pending.subject) },
            text = { Text(pending.detail) },
            confirmButton = {
                SchoolOSButton(onClick = { delete = null; pending.action() }, enabled = !state.busy) { Text("Delete") }
            },
            dismissButton = { SchoolOSTextButton(onClick = { delete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun WhitePanel(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = SchoolOSShape.card,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(SchoolOSSpace.lg), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm), content = content)
    }
}

@Composable
private fun BusyPanel() {
    WhitePanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(SchoolOSSpace.lg), strokeWidth = SchoolOSSize.progressStroke)
            Spacer(Modifier.width(SchoolOSSpace.md))
            Text("Loading records…", color = muted)
        }
    }
}

@Composable
private fun Hint(message: String) {
    WhitePanel { Text(message, fontSize = MaterialTheme.typography.labelLarge.fontSize, lineHeight = MaterialTheme.typography.bodyMedium.lineHeight, color = muted) }
}

@Composable
private fun AddButton(text: String, busy: Boolean, onClick: () -> Unit) {
    SchoolOSButton(onClick = onClick, enabled = !busy, modifier = Modifier) {
        SchoolOSButtonIcon(Icons.Filled.Add, null)
        Spacer(Modifier.width(SchoolOSSpace.sm))
        Text(text)
    }
}

@Composable
private fun CatalogEntry(
    title: String,
    details: String,
    active: Boolean?,
    busy: Boolean,
    canEdit: Boolean,
    canDelete: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onTeaching: (() -> Unit)? = null,
    onReactivate: (() -> Unit)? = null
) {
    WhitePanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                Text(title, fontWeight = FontWeight.SemiBold, color = ink)
                Text(details, fontSize = MaterialTheme.typography.bodySmall.fontSize, color = muted)
            }
            if (active == false) {
                Surface(shape = SchoolOSShape.control, color = LocalSchoolOSStatus.current.warning) {
                    Text("Inactive", color = LocalSchoolOSStatus.current.onWarning, fontSize = MaterialTheme.typography.labelSmall.fontSize, modifier = Modifier.padding(SchoolOSSpace.xs))
                }
            }
        }
        if (onTeaching != null) {
            SchoolOSIconAction(onClick = onTeaching, enabled = !busy, modifier = Modifier, description = "Subjects & teachers", icon = Icons.Filled.School)
        }
        if (active == false && canEdit && onReactivate != null) {
            SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = onReactivate, enabled = !busy) { Text("Reactivate") } }
        }
        if (canEdit || canDelete) {
            SchoolOSActionGroup() {
                if (canEdit) {
                    SchoolOSIconAction(onClick = onEdit, enabled = !busy, description = "Edit", icon = Icons.Filled.Edit)
                }
                if (canDelete) {
                    SchoolOSIconAction(onClick = onDelete, enabled = !busy, description = "Delete", icon = Icons.Filled.Delete)
                }
            }
        }
    }
}

/** The dropdown contains names, never raw UUIDs. IDs are passed only to the API. */
@Composable
private fun NamePicker(
    title: String,
    value: String,
    choices: List<Pair<String, String>>,
    onSelect: (String) -> Unit
) {
    SchoolOSDropdownField(title, choices.firstOrNull { it.first == value }?.second ?: "Select $title",
        choices, onSelect, enabled = choices.isNotEmpty())
}

@Composable
private fun StatusToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, modifier = Modifier.weight(1f), color = ink)
        Switch(checked = checked, onCheckedChange = onChange, enabled = !LocalSchoolOSFormBusy.current)
    }
}

@Composable
private fun ClassEditorDialog(
    busy: Boolean, error: String?,
    existing: SchoolClassDto?,
    onDismiss: () -> Unit,
    onSave: (String?, String, String, Int, Boolean) -> Unit
) {
    var name by rememberSaveable(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var category by rememberSaveable(existing) { mutableStateOf(existing?.sectionCategory ?: "PRIMARY") }
    var sequence by rememberSaveable(existing) { mutableStateOf(existing?.sequence?.toString().orEmpty()) }
    var active by rememberSaveable(existing) { mutableStateOf(existing?.isActive ?: true) }
    val valid = name.isNotBlank() && (sequence.toIntOrNull() ?: 0) > 0
    SchoolOSFormContainer(
        title = if (existing == null) "Add class" else "Edit class", onDismissRequest = onDismiss,
        onSave = { onSave(existing?.id, name, category, sequence.toInt(), active) }, valid = valid,
        changed = name != existing?.name.orEmpty() || category != (existing?.sectionCategory ?: "PRIMARY") || sequence != existing?.sequence?.toString().orEmpty() || active != (existing?.isActive ?: true), busy = busy, error = error, saveLabel = "Save"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                SchoolOSTextField(name, { name = it }, "Class name", modifier = Modifier.fillMaxWidth())
                NamePicker("Section category", category, categories, { category = it })
                SchoolOSTextField(sequence, { sequence = it.filter(Char::isDigit) }, "Display order (e.g. 1)", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                if (existing != null) StatusToggle("Class is active", active) { active = it }
            }
    }
}

@Composable
private fun SubjectEditorDialog(
    busy: Boolean, error: String?,
    existing: SchoolSubjectDto?,
    onDismiss: () -> Unit,
    onSave: (String?, String, String, Boolean) -> Unit
) {
    var name by rememberSaveable(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var code by rememberSaveable(existing) { mutableStateOf(existing?.code.orEmpty()) }
    var active by rememberSaveable(existing) { mutableStateOf(existing?.isActive ?: true) }
    SchoolOSFormContainer(
        title = if (existing == null) "Add subject" else "Edit subject", onDismissRequest = onDismiss,
        onSave = { onSave(existing?.id, name, code, active) }, valid = name.isNotBlank() && code.isNotBlank(),
        changed = name != existing?.name.orEmpty() || code != existing?.code.orEmpty() || active != (existing?.isActive ?: true), busy = busy, error = error, saveLabel = "Save"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                SchoolOSTextField(name, { name = it }, "Subject name", modifier = Modifier.fillMaxWidth())
                SchoolOSTextField(code, { code = it }, "Subject code (e.g. MTH)", modifier = Modifier.fillMaxWidth())
                if (existing != null) StatusToggle("Subject is active", active) { active = it }
            }
    }
}

@Composable
private fun SectionEditorDialog(
    busy: Boolean, error: String?,
    existing: SchoolClassSectionDto?,
    classes: List<SchoolClassDto>,
    sessions: List<Pair<String, String>>,
    canSelectClass: Boolean,
    canSelectSession: Boolean,
    onDismiss: () -> Unit,
    onSave: (String?, String, String, String, Int, Boolean) -> Unit
) {
    var name by rememberSaveable(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var classId by rememberSaveable(existing) { mutableStateOf(existing?.classId.orEmpty()) }
    var sessionId by rememberSaveable(existing) { mutableStateOf(existing?.academicSessionId.orEmpty()) }
    var capacity by rememberSaveable(existing) { mutableStateOf((existing?.capacity ?: 40).toString()) }
    var active by rememberSaveable(existing) { mutableStateOf(existing?.isActive ?: true) }
    val classChoices = classes.filter { it.id != null && it.isActive != false }
        .mapNotNull { entry -> entry.id?.let { id -> id to (entry.name ?: "Class") } }
    val valid = name.isNotBlank() && (capacity.toIntOrNull() ?: 0) > 0 &&
        (existing != null || (classId.isNotEmpty() && sessionId.isNotEmpty()))
    SchoolOSFormContainer(
        title = if (existing == null) "Add class section" else "Edit class section", onDismissRequest = onDismiss,
        onSave = { onSave(existing?.id, name, classId, sessionId, capacity.toInt(), active) }, valid = valid &&
                (existing != null || (canSelectClass && canSelectSession && classChoices.isNotEmpty() && sessions.isNotEmpty())),
        changed = name != existing?.name.orEmpty() || classId != existing?.classId.orEmpty() || sessionId != existing?.academicSessionId.orEmpty() || capacity != (existing?.capacity ?: 40).toString() || active != (existing?.isActive ?: true), busy = busy, error = error, saveLabel = "Save"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                if (existing == null) {
                    if (canSelectClass) NamePicker("Class", classId, classChoices) { classId = it }
                    else Text("You need CLASS_VIEW permission to select a class.", color = muted, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                    if (canSelectSession) NamePicker("Academic session", sessionId, sessions) { sessionId = it }
                    else Text("You need ACADEMIC_SESSION_VIEW permission to select a session.", color = muted, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                } else {
                    Text("${existing.className ?: "Class"} · ${existing.academicSessionName ?: "Academic session"}", color = muted)
                    if (!existing.classTeacherName.isNullOrBlank()) {
                        Text("Class teacher: ${existing.classTeacherName}", color = muted, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                    }
                }
                SchoolOSTextField(name, { name = it }, "Section name (e.g. A)", modifier = Modifier.fillMaxWidth())
                SchoolOSTextField(capacity, { capacity = it.filter(Char::isDigit) }, "Maximum students", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                if (existing != null) StatusToggle("Section is active", active) { active = it }
            }
    }
}


/** Phase 3.6C: selected-campus teaching management, within the existing Academic setup route. */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("OPT_IN_USAGE", "OPT_IN_USAGE_ERROR")
@Composable
private fun SectionTeachingScreen(
    section: SchoolClassSectionDto,
    state: AcademicSetupState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onAssignClassTeacher: (String) -> Unit,
    onAddSubject: (String, String?) -> Unit,
    onRemoveSubject: (String) -> Unit
) {
    val sectionId = section.id.orEmpty()
    var teacherId by remember(sectionId) { mutableStateOf("") }
    var subjectId by remember(sectionId) { mutableStateOf("") }
    var subjectTeacherId by remember(sectionId) { mutableStateOf("") }
    var confirmation by remember(sectionId) { mutableStateOf<String?>(null) }
    BackHandler {
        if (confirmation != null) confirmation = null else onBack()
    }
    val staffChoices = state.staff.mapNotNull { staff -> staff.id?.let { id ->
        id to "${staff.displayName}${staff.email?.let { " · $it" } ?: ""}"
    } }
    val assignedIds = state.sectionAssignments.mapNotNull { it.resolvedSubjectId }.toSet()
    val availableSubjects = state.subjects.filter {
        it.id != null && it.isActive != false && it.id !in assignedIds
    }.mapNotNull { it.id?.let { id -> id to (it.name ?: "Unnamed subject") } }
    val currentTeacher = section.classTeacherName ?: state.staff.firstOrNull { it.id == section.classTeacherId }?.displayName

    Scaffold(
        containerColor = background,
        topBar = {
            SchoolOSScreenHeader("Teaching assignments", onBack = onBack, subtitle = "${section.className ?: "Class"} · ${section.name ?: "Section"}",
                actions = { SchoolOSIconAction(onClick = onRefresh, enabled = !state.busy, description = "Refresh", icon = Icons.Filled.Refresh) })
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(SchoolOSSpace.lg),
            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)
        ) {
            WhitePanel {
                Text("Campus-specific", color = ink, fontWeight = FontWeight.SemiBold)
                Text(
                    "Manage subjects and staff for this class section. All selections use names, not IDs.",
                    color = muted, fontSize = MaterialTheme.typography.labelLarge.fontSize
                )
            }
            if (state.loadingTeaching) BusyPanel()
            if (state.error != null) Hint(state.error.orEmpty())
            if (state.teachingError != null) Hint("Subjects: ${state.teachingError}")
            if (state.staffError != null) Hint("Staff: ${state.staffError}")
            if (state.message != null) {
                WhitePanel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, null, tint = LocalSchoolOSStatus.current.onSuccess)
                        Spacer(Modifier.width(SchoolOSSpace.sm))
                        Text(state.message.orEmpty(), color = ink)
                    }
                }
            }
            WhitePanel {
                Text("Class teacher", fontWeight = FontWeight.Bold, fontSize = MaterialTheme.typography.headlineSmall.fontSize, color = ink)
                Text("Current: ${currentTeacher ?: "Not assigned"}", fontSize = MaterialTheme.typography.labelLarge.fontSize, color = muted)
                if (state.canUpdateSection && state.canViewStaff) {
                    NamePicker("Select staff member", teacherId, staffChoices) { teacherId = it }
                    SchoolOSCenteredAction { SchoolOSButton(onClick = { confirmation = "CLASS" }, enabled = !state.busy && !state.loadingTeaching && teacherId.isNotBlank() && teacherId != section.classTeacherId, modifier = Modifier) { Text("Assign class teacher") } }
                } else if (!state.canViewStaff) {
                    Text("STAFF_VIEW permission is required to select staff members.", color = muted, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                } else {
                    Text("CLASS_SECTION_UPDATE permission is required to change the class teacher.", color = muted, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                }
            }
            WhitePanel {
                Text("Assigned subjects", fontWeight = FontWeight.Bold, fontSize = MaterialTheme.typography.headlineSmall.fontSize, color = ink)
                if (state.sectionAssignments.isEmpty() && !state.loadingTeaching && state.teachingError == null) {
                    Text("No subjects assigned to this class section yet.", color = muted, fontSize = MaterialTheme.typography.labelLarge.fontSize)
                }
                state.sectionAssignments.forEach { mapping ->
                    val label = mapping.resolvedSubjectName
                    val mappedSubjectId = mapping.resolvedSubjectId
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(label, fontWeight = FontWeight.SemiBold, color = ink)
                            Text(
                                "Teacher: ${mapping.resolvedTeacherName(state.staff)}",
                                color = muted, fontSize = MaterialTheme.typography.bodySmall.fontSize
                            )
                        }
                        if (state.canManageTeaching && mappedSubjectId != null) {
                            SchoolOSIconAction(
                                onClick = { onRemoveSubject(mappedSubjectId) },
                                enabled = !state.busy && !state.loadingTeaching,
                                description = "Remove $label",
                                icon = Icons.Filled.Delete
                            )
                        }
                    }
                    HorizontalDivider()
                }
            }
            if (state.canManageTeaching && state.canViewSubjects) {
                WhitePanel {
                    Text("Add subject", fontWeight = FontWeight.Bold, fontSize = MaterialTheme.typography.headlineSmall.fontSize, color = ink)
                    if (availableSubjects.isEmpty() && !state.loadingTeaching) {
                        Text("No additional active subjects available.", color = muted, fontSize = MaterialTheme.typography.labelLarge.fontSize)
                    } else {
                        NamePicker("Subject", subjectId, availableSubjects) { subjectId = it }
                        if (state.canViewStaff) {
                            NamePicker(
                                "Subject teacher (optional)", subjectTeacherId,
                                listOf("" to "Not assigned yet") + staffChoices
                            ) { subjectTeacherId = it }
                        } else {
                            Text("Teacher selection requires STAFF_VIEW. Subject can be added without a teacher.", color = muted, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                        }
                        SchoolOSCenteredAction { SchoolOSButton(onClick = { confirmation = "SUBJECT" }, modifier = Modifier, enabled = !state.busy && !state.loadingTeaching && state.teachingError == null &&
                                subjectId.isNotBlank() && availableSubjects.any { it.first == subjectId }) { Text("Add to class section") } }
                    }
                }
            }
            Hint("The current API supports adding subjects, but does not document removing mappings. " +
                "If you need to change an existing subject teacher, we can verify whether the POST action updates mappings.")
            Spacer(Modifier.height(SchoolOSSpace.md))
        }
    }
    confirmation?.let { action ->
        val description = if (action == "CLASS") {
            val name = staffChoices.firstOrNull { it.first == teacherId }?.second ?: "this staff member"
            "Assign $name as class teacher for ${section.name ?: "this section"}?"
        } else {
            val subject = availableSubjects.firstOrNull { it.first == subjectId }?.second ?: "this subject"
            "Add $subject to ${section.name ?: "this section"}?"
        }
        AlertDialog(
            onDismissRequest = { confirmation = null },
            title = { Text(if (action == "CLASS") "Confirm class teacher" else "Confirm subject assignment") },
            text = { Text(description) },
            confirmButton = {
                SchoolOSButton(onClick = {
                    confirmation = null
                    if (action == "CLASS") onAssignClassTeacher(teacherId)
                    else onAddSubject(subjectId, subjectTeacherId.ifBlank { null })
                }, enabled = !state.busy) { Text("Confirm") }
            },
            dismissButton = { SchoolOSTextButton(onClick = { confirmation = null }) { Text("Cancel") } }
        )
    }
}
