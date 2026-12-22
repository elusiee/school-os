package com.empuci.schoolmgt.feature.students.presentation

import androidx.compose.material3.MaterialTheme
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.feature.students.data.model.StudentDto
import org.koin.compose.viewmodel.koinViewModel

private val navy: Color @Composable get() = MaterialTheme.colorScheme.onSurface
private val blue: Color @Composable get() = MaterialTheme.colorScheme.primary
private val grey: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val background: Color @Composable get() = MaterialTheme.colorScheme.background

@Suppress("OPT_IN_USAGE", "OPT_IN_USAGE_ERROR")
@Composable
fun StudentsRoute(onBack: () -> Unit) {
    val viewModel = koinViewModel<StudentsViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    SchoolOSNavigationDraftGuard(false, state.writeBusy || state.bulkBusy)
    var selectedId by remember { mutableStateOf<String?>(null) }
    var createOpen by remember { mutableStateOf(false) }
    var editOpen by remember { mutableStateOf(false) }
    var movementOpen by remember { mutableStateOf(false) }
    var bulkOpen by remember { mutableStateOf(false) }

    fun goBack() {
        when {
            bulkOpen -> { bulkOpen = false; viewModel.clearBulkData() }
            movementOpen -> { movementOpen = false; viewModel.clearMovementData() }
            createOpen -> createOpen = false
            editOpen -> editOpen = false
            selectedId != null -> selectedId = null
            else -> onBack()
        }
    }
    BackHandler { if (!state.writeBusy && !state.bulkBusy) goBack() }

    // Never keep showing a student from an old branch after context changes.
    LaunchedEffect(state.activeBranchId) {
        selectedId = null
        createOpen = false
        editOpen = false
        movementOpen = false
        bulkOpen = false
        viewModel.clearBulkData()
        viewModel.clearMovementData()
        viewModel.clearWriteFeedback()
    }
    LaunchedEffect(state.writeMessage) {
        when (state.writeMessage) {
            "Student enrolled successfully" -> {
                createOpen = false
                selectedId = state.createdStudent?.id
            }
            "Student profile updated" -> editOpen = false
        }
    }

    val selected = state.students.firstOrNull { it.id == selectedId }
        ?: state.createdStudent?.takeIf { it.id == selectedId }
    when {
        bulkOpen -> StudentBulkEnrollmentScreen(
            state = state,
            onBack = ::goBack,
            onLoadChoices = viewModel::loadEnrollmentChoices,
            onChooseSession = viewModel::chooseSession,
            onDownloadTemplate = viewModel::downloadBulkTemplate,
            onFilePicked = viewModel::setBulkFile,
            onFileError = viewModel::bulkFileError,
            onTemplateSaved = viewModel::bulkTemplateSaved,
            onUpload = viewModel::submitBulkEnrollment
        )
        createOpen -> StudentEditorScreen(
            student = null,
            state = state,
            onBack = ::goBack,
            onEnroll = viewModel::enrollStudent,
            onUpdate = { _, _ -> },
            onLoadChoices = viewModel::loadEnrollmentChoices,
            onChooseSession = viewModel::chooseSession,
            onClearError = viewModel::clearWriteFeedback
        )
        movementOpen && selected != null -> StudentMovementScreen(
            student = selected, state = state, onBack = ::goBack,
            onRefresh = { selected.id?.let(viewModel::openStudentMovement) },
            onReloadSections = viewModel::loadTransferSections,
            onTransfer = { sectionId -> selected.id?.let { viewModel.transferStudent(it, sectionId) } },
            onClearError = viewModel::clearWriteFeedback
        )
        editOpen && selected != null -> StudentEditorScreen(
            student = selected,
            state = state,
            onBack = ::goBack,
            onEnroll = { },
            onUpdate = viewModel::updateStudent,
            onLoadChoices = { },
            onChooseSession = { },
            onClearError = viewModel::clearWriteFeedback
        )
        selected != null -> StudentDetailScreen(
            loading = state.detailLoading, error = state.detailError,
            onRefresh = { selected.id?.let(viewModel::refreshStudent) },
            student = selected,
            onBack = ::goBack,
            onEdit = if (state.canEditStudent) ({
                viewModel.clearWriteFeedback()
                editOpen = true
            }) else null,
            onMovement = if (state.activeBranchId != null && state.canLoadDirectory) ({
                selected.id?.let {
                    movementOpen = true
                    viewModel.openStudentMovement(it)
                }
            }) else null,
            photoBytes = state.detailPhotoBytes,
            photoBusy = state.photoBusy,
            photoNotice = state.photoNotice,
            onUploadPhoto = if (state.canEditStudent) { name, bytes -> selected.id?.let { viewModel.uploadStudentPhoto(it, name, bytes) } } else null,
            onRemovePhoto = if (state.canEditStudent) { { selected.id?.let { viewModel.removeStudentPhoto(it) } } } else null,
            cardStatus = state.cardStatus,
            issuedCard = state.issuedCard,
            cardPhotoBytes = state.cardPhotoBytes,
            cardAssetBytes = state.cardAssetBytes,
            cardBusy = state.cardBusy,
            cardNotice = state.cardNotice,
            cardError = state.cardError,
            onLoadCard = { selected.id?.let { viewModel.loadCard(it) } },
            onIssueCard = { selected.id?.let { viewModel.issueCard(it) } },
            onViewCard = { selected.id?.let { viewModel.viewCard(it) } },
            onRevokeCard = { selected.id?.let { viewModel.revokeCard(it) } },
            onClearCardFeedback = viewModel::clearCardFeedback,
            onArchive = if (state.canEditStudent) ({ selected.id?.let(viewModel::archiveStudent) }) else null,
            onRestore = if (state.canEditStudent) ({ selected.id?.let(viewModel::restoreStudent) }) else null,
        )
        else -> StudentsScreen(
            state = state,
            onBack = ::goBack,
            onSearchTextChange = viewModel::changeSearch,
            onSearch = viewModel::applySearch,
            onStatusChange = viewModel::changeEnrollmentStatus,
            onRetry = viewModel::retry,
            onLoadMore = viewModel::loadNext,
            onOpenStudent = { selectedId = it.id; it.id?.let(viewModel::refreshStudent) },
            onEnrollClick = {
                viewModel.clearWriteFeedback()
                createOpen = true
            },
            onBulkClick = {
                viewModel.clearBulkData()
                bulkOpen = true
            }
        )
    }
}

@Composable
fun StudentsScreen(
    state: StudentsUiState,
    onBack: () -> Unit,
    onSearchTextChange: (String) -> Unit,
    onSearch: () -> Unit,
    onStatusChange: (String?) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenStudent: (StudentDto) -> Unit,
    onEnrollClick: () -> Unit,
    onBulkClick: () -> Unit
) {
    SchoolOSScreen("Students", onBack,
        subtitle = if (state.organizationWide) "All authorized campuses" else "Student directory",
        actions = {
            if (state.canEnroll) SchoolOSIconAction(onClick = onBulkClick, description = "Bulk enroll from spreadsheet", icon = Icons.Filled.Upload)
        },
        floatingAction = if (state.canEnroll) ({ SchoolOSFab("Enroll student", Icons.Filled.Add, onEnrollClick) }) else null) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = SchoolOSSpace.screen, end = SchoolOSSpace.screen, top = SchoolOSSpace.sm,
                bottom = SchoolOSSize.floatingActionClearance),
            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)
        ) {
            if (!state.canEnroll && state.organizationWide) {
                item { Text("Select a campus on Home to enroll or edit students.", style = MaterialTheme.typography.bodySmall, color = grey) }
            }
            item {
                SchoolOSSearchBar(state.searchText, onSearchTextChange, "Search by name or admission number",
                    onSearch = onSearch, enabled = state.canLoadDirectory)
            }
            item {
                SchoolOSChoiceChips(
                    listOf(null to "All", "ACTIVE" to "Active", "GRADUATED" to "Graduated", "WITHDRAWN" to "Withdrawn",
                        "SUSPENDED" to "Suspended", "EXPELLED" to "Expelled"),
                    state.enrollmentStatus, onStatusChange)
            }
            if (state.canLoadDirectory && state.error == null && !state.isLoading) {
                item {
                    Text("${state.totalElements} students  ·  Page ${state.page + 1} of ${state.totalPages.coerceAtLeast(1)}",
                        style = MaterialTheme.typography.labelMedium, color = grey)
                }
            }
            if (state.isLoading) {
                item { SchoolOSLoading(label = "Loading students…") }
            } else if (state.error != null) {
                item {
                    SchoolOSStateCard(if (state.forbidden) "Access denied" else "Students unavailable", state.error,
                        onRetry = if (state.canLoadDirectory && !state.forbidden) onRetry else null)
                }
            } else if (state.students.isEmpty()) {
                item { SchoolOSEmptyState("No students found", "Try another search or enrollment filter.", icon = Icons.Filled.People) }
            } else {
                items(state.students) { student ->
                    SchoolOSPersonRow(student.displayName, subtitle = student.admissionNumber ?: "No admission number",
                        status = student.enrollmentStatus?.lowercase()?.replaceFirstChar { it.uppercase() },
                        statusKind = when (student.enrollmentStatus) {
                            "ACTIVE" -> SchoolOSStatus.Success
                            "SUSPENDED" -> SchoolOSStatus.Warning
                            "EXPELLED", "WITHDRAWN" -> SchoolOSStatus.Error
                            else -> SchoolOSStatus.Neutral
                        }, onClick = { onOpenStudent(student) })
                }
                if (state.hasMore) {
                    item {
                        SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = onLoadMore, enabled = !state.isLoadingMore) {
                            if (state.isLoadingMore) CircularProgressIndicator(Modifier.size(SchoolOSSize.buttonIcon), strokeWidth = SchoolOSSize.progressStroke)
                            else Text("Load more")
                        } }
                    }
                }
            }
        }
    }
}
