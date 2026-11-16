package com.empuci.schoolmgt.feature.parents.presentation

import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.feature.parents.data.LinkedChildDto
import com.empuci.schoolmgt.feature.parents.data.ParentStudentChoiceDto
import org.koin.compose.viewmodel.koinViewModel

private val ink: Color @Composable get() = MaterialTheme.colorScheme.onSurface
private val subtle: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val surface: Color @Composable get() = MaterialTheme.colorScheme.background
private val cobalt: Color @Composable get() = MaterialTheme.colorScheme.primary

@Suppress("OPT_IN_USAGE", "OPT_IN_USAGE_ERROR")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParentRoute(onBack: () -> Unit) {
    val vm = koinViewModel<ParentViewModel>()
    val state by vm.state.collectAsStateWithLifecycle()
    var page by remember { mutableStateOf("children") }
    var chooseStudent by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var parentSearch by remember { mutableStateOf("") }
    var chosenStudent by remember { mutableStateOf<ParentStudentChoiceDto?>(null) }
    var relationship by remember { mutableStateOf("GUARDIAN") }
    var primary by remember { mutableStateOf(false) }
    var unlinkChild by remember { mutableStateOf<LinkedChildDto?>(null) }

    LaunchedEffect(state.canManage, state.branchId) {
        page = if (state.canManage) "manage" else "children"
        chooseStudent = false
        chosenStudent = null
        unlinkChild = null
    }

    fun back() {
        when {
            unlinkChild != null -> unlinkChild = null
            chooseStudent -> { chooseStudent = false; chosenStudent = null }
            state.selectedParentId != null -> vm.selectParent(null)
            else -> onBack()
        }
    }
    BackHandler { back() }

    val pending = unlinkChild
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { unlinkChild = null },
            title = { Text("Remove parent-child link?") },
            text = { Text("Unlink ${pending.displayName} from this parent? The student's account and records will not be deleted.") },
            confirmButton = {
                SchoolOSTextButton(enabled = !state.busy, onClick = {
                    pending.studentProfileId?.let(vm::unlink)
                    unlinkChild = null
                }) { Text("Remove link") }
            },
            dismissButton = { SchoolOSTextButton(onClick = { unlinkChild = null }) { Text("Cancel") } }
        )
    }

    SchoolOSScreen("Parents & children", onBack = ::back,
        subtitle = if (state.branchId == null) "Whole school" else "Selected campus",
        actions = {
            SchoolOSIconAction(onClick = {
                if (page == "children") vm.loadMyChildren()
                else if (state.selectedParentId != null) vm.loadChildren()
                else vm.loadParents()
            }, description = "Refresh", icon = Icons.Filled.Refresh)
        }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(12.dp))
            if (!state.canView) {
                Notice("Parent access is not granted in this context. Ask an administrator to grant PARENT_VIEW to the appropriate role.")
                return@Column
            }
            if (state.canManage && !chooseStudent && state.selectedParentId == null) {
                SchoolOSChoiceChips(listOf("manage" to "Manage links", "children" to "My children"), page, { page = it })
            }
            if (state.error != null) {
                Spacer(Modifier.height(8.dp))
                Notice(state.error ?: "Request failed")
            }
            if (state.message != null) {
                Spacer(Modifier.height(8.dp))
                Notice(state.message ?: "Saved", success = true)
            }
            Spacer(Modifier.height(8.dp))
            when {
                chooseStudent && state.selectedParentId != null -> {
                    StudentPicker(
                        query = query,
                        onQuery = { query = it },
                        onSearch = { vm.searchStudents(query) },
                        choices = state.studentChoices,
                        selected = chosenStudent,
                        onChoose = { chosenStudent = it },
                        relationship = relationship,
                        onRelationship = { relationship = it },
                        primary = primary,
                        onPrimary = { primary = it },
                        loading = state.studentsLoading,
                        canLoadMore = state.studentsMore,
                        onMore = { vm.searchStudents(query, more = true) },
                        busy = state.busy,
                        onSubmit = {
                            chosenStudent?.id?.let { studentId ->
                                vm.link(studentId, relationship, primary) {
                                    chooseStudent = false
                                    chosenStudent = null
                                    query = ""
                                }
                            }
                        }
                    )
                }
                state.selectedParentId != null -> {
                    val parent = state.parents.firstOrNull { it.id == state.selectedParentId }
                    val filtered = state.children
                    Column(Modifier.fillMaxSize()) {
                        SchoolOSSectionHeading(parent?.displayName ?: "Parent's linked children", parent?.email)
                        state.hasChildren?.let { linked ->
                            Spacer(Modifier.height(6.dp))
                            SchoolOSStatusPill(if (linked) "Has linked children" else "No children linked yet", if (linked) SchoolOSStatus.Success else SchoolOSStatus.Warning)
                        }
                        Spacer(Modifier.height(10.dp))
                        if (state.canLink) {
                            SchoolOSCenteredAction { SchoolOSButton(onClick = {
                                query = ""; chosenStudent = null
                                relationship = "GUARDIAN"; primary = false
                                vm.clearFeedback(); chooseStudent = true; vm.searchStudents("")
                            }, modifier = Modifier, enabled = !state.busy) {
                                Text("Link a student")
                            } }
                        }
                        Spacer(Modifier.height(10.dp))
                        if (state.childrenLoading) LoadingLine()
                        if (!state.childrenLoading && filtered.isEmpty()) Notice("No children linked to this parent in the current response.")
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                            items(filtered, key = { it.studentProfileId ?: it.displayName }) { child ->
                                ChildCard(child, showRemove = state.canUnlink && child.studentProfileId != null) {
                                    vm.clearFeedback(); unlinkChild = child
                                }
                            }
                        }
                    }
                }
                page == "manage" && state.canManage -> {
                    Column(Modifier.fillMaxSize()) {
                        SchoolOSSectionHeading("Parent accounts", "Select a parent to view or manage their linked children.")
                        Spacer(Modifier.height(10.dp))
                        SchoolOSSearchBar(parentSearch, { parentSearch = it }, "Find a parent by name or email")
                        Spacer(Modifier.height(10.dp))
                        if (state.parentsLoading && state.parents.isEmpty()) LoadingLine()
                        if (!state.parentsLoading && state.parents.isEmpty()) Notice("No parent accounts were returned for this campus.")
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                            items(state.parents.filter { parent ->
                                !parent.id.isNullOrBlank() && (parentSearch.isBlank() ||
                                    parent.displayName.contains(parentSearch.trim(), ignoreCase = true) ||
                                    (parent.email?.contains(parentSearch.trim(), ignoreCase = true) == true))
                            }, key = { it.id!! }) { parent ->
                                SchoolOSPersonRow(parent.displayName, subtitle = parent.email ?: parent.phone ?: "Parent account",
                                    onClick = { vm.clearFeedback(); vm.selectParent(parent.id) })
                            }
                            if (state.parentsMore) item {
                                SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = { vm.loadParents(more = true) }, enabled = !state.parentsLoading, modifier = Modifier) { Text("Load more parents") } }
                            }
                        }
                    }
                }
                else -> {
                    Column(Modifier.fillMaxSize()) {
                        SchoolOSSectionHeading("My children", "Linked children across your school's campuses.")
                        Spacer(Modifier.height(10.dp))
                        if (state.myChildrenLoading) LoadingLine()
                        if (state.myChildrenError != null) Notice(state.myChildrenError ?: "Unable to load")
                        if (!state.myChildrenLoading && state.myChildrenError == null && state.myChildren.isEmpty()) {
                            Notice("No linked children found. Ask your school administrator to link your account to your child.")
                        }
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                            items(state.myChildren, key = { it.studentProfileId ?: it.displayName }) { child ->
                                ChildCard(child, showRemove = false, onRemove = {})
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudentPicker(
    query: String,
    onQuery: (String) -> Unit,
    onSearch: () -> Unit,
    choices: List<ParentStudentChoiceDto>,
    selected: ParentStudentChoiceDto?,
    onChoose: (ParentStudentChoiceDto) -> Unit,
    relationship: String,
    onRelationship: (String) -> Unit,
    primary: Boolean,
    onPrimary: (Boolean) -> Unit,
    loading: Boolean,
    canLoadMore: Boolean,
    onMore: () -> Unit,
    busy: Boolean,
    onSubmit: () -> Unit
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SchoolOSSectionHeading("Link a student", "Find the student, then say how they are related.")
        SchoolOSSearchBar(query, onQuery, "Search by name or admission number", onSearch = onSearch, enabled = !loading)
        if (loading) LoadingLine()
        choices.filter { !it.id.isNullOrBlank() }.forEach { student ->
            val active = selected?.id == student.id
            SchoolOSPersonRow(student.displayName, subtitle = student.admissionNumber ?: "No admission number",
                status = if (active) "Selected" else null, statusKind = SchoolOSStatus.Success, onClick = { onChoose(student) })
        }
        if (canLoadMore) SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = onMore, enabled = !loading, modifier = Modifier) { Text("Load more students") } }
        SchoolOSChoiceField("Relationship", listOf("FATHER", "MOTHER", "GUARDIAN").map { it to it.lowercase().replaceFirstChar { c -> c.uppercase() } },
            relationship, onRelationship)
        SchoolOSSwitchRow("Primary contact", primary, onPrimary, description = "The main person the school reaches for this student.")
        SchoolOSCenteredAction { SchoolOSButton(onClick = onSubmit, enabled = selected?.id != null && !busy && !loading, modifier = Modifier) {
            if (busy) CircularProgressIndicator(Modifier.size(SchoolOSSize.buttonIcon), strokeWidth = 2.dp)
            else Text("Confirm parent-child link")
        } }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ChildCard(child: LinkedChildDto, showRemove: Boolean, onRemove: () -> Unit) {
    val location = listOfNotNull(child.branchName, child.classSectionName).joinToString(" • ")
    SchoolOSPersonRow(child.displayName,
        subtitle = listOfNotNull(child.admissionNumber?.let { "Admission $it" }, location.ifBlank { null }).joinToString("  ·  ").ifBlank { null },
        status = if (child.isPrimaryContact == true) "Primary" else child.relationship?.lowercase()?.replaceFirstChar { c -> c.uppercase() },
        statusKind = if (child.isPrimaryContact == true) SchoolOSStatus.Success else SchoolOSStatus.Neutral,
        trailing = if (showRemove) ({ SchoolOSIconAction(onClick = onRemove, description = "Remove link", icon = Icons.Filled.LinkOff) }) else null)
}

@Composable
private fun Notice(message: String, success: Boolean = false) {
    if (success) Surface(shape = SchoolOSShape.control, color = LocalSchoolOSStatus.current.success) {
        Text(message, modifier = Modifier.fillMaxWidth().padding(SchoolOSSpace.md), color = LocalSchoolOSStatus.current.onSuccess, style = MaterialTheme.typography.bodyMedium)
    }
    else SchoolOSStateCard("Heads up", message)
}

@Composable
private fun LoadingLine() {
    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) }
}
