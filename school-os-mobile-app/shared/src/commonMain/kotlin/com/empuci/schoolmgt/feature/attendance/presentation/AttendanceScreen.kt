package com.empuci.schoolmgt.feature.attendance.presentation

import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.core.scanning.ScanCoordinator
import com.empuci.schoolmgt.core.scanning.ScanEvent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.feature.attendance.data.AttendanceStudentDto
import com.empuci.schoolmgt.feature.attendance.data.OfflineAttendanceOperation
import org.koin.compose.viewmodel.koinViewModel

/** SchoolOS teacher-first attendance sheet. Preserves all existing offline safety guarantees. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AttendanceRoute(onBack: () -> Unit) {
    val vm = koinViewModel<AttendanceViewModel>()
    val state by vm.state.collectAsStateWithLifecycle()
    val cameraPermission = rememberCameraPermissionState()
    SchoolOSNavigationDraftGuard(state.markedCount > 0, state.busy)
    var showSections by remember { mutableStateOf(false) }
    var showDate by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var workspace by remember { mutableStateOf<AttendanceWorkspace?>(null) }
    var missedOpen by remember { mutableStateOf(false) }
    var saveConfirm by remember { mutableStateOf(false) }
    var pendingSection by remember { mutableStateOf<String?>(null) }
    var pendingDate by remember { mutableStateOf<String?>(null) }
    var pendingBulk by remember { mutableStateOf<AttendanceMark?>(null) }
    var pendingDiscard by remember { mutableStateOf<String?>(null) }
    var leaveConfirm by remember { mutableStateOf(false) }
    var scannerMode by remember { mutableStateOf("hid") }

    LaunchedEffect(state.branchId) {
        showSections = false
        showDate = false
        saveConfirm = false
    }
    BackHandler(enabled = workspace == null && !state.busy && !showSections && !showDate) {
        if (saveConfirm || leaveConfirm) {
            saveConfirm = false
            leaveConfirm = false
        } else if (state.markedCount > 0) leaveConfirm = true
        else onBack()
    }

    if (showSections) {
        AttendanceSectionPicker(state.sections, state.selectedSectionId,
            onDismiss = { showSections = false },
            onChoose = { id ->
                showSections = false
                if (state.selectedSectionId != id) {
                    if (state.markedCount > 0) pendingSection = id else vm.selectSection(id)
                }
            })
    }
    if (showDate) {
        AttendanceChooseDate(state.date, onDismiss = { showDate = false }, onChoose = { date ->
            showDate = false
            if (date != state.date) {
                if (state.markedCount > 0) pendingDate = date else vm.setDate(date)
            }
        })
    }
    pendingDate?.let { date ->
        AttendanceConfirm("Change attendance date?",
            "You have ${state.markedCount} unsaved edits. Changing the date will clear only these drafts; previously saved offline entries stay safe.",
            "Change date", { pendingDate = null }, {
                pendingDate = null
                vm.setDate(date)
            })
    }
    pendingSection?.let { id ->
        AttendanceConfirm("Switch class?",
            "You have unsaved marks in this class. Switching will clear those drafts but will not delete saved offline attendance.",
            "Switch class", { pendingSection = null }, {
                pendingSection = null
                vm.selectSection(id)
            })
    }
    pendingBulk?.let { mark ->
        val count = vm.syncedMarksAffectedByBulk(mark.code)
        AttendanceConfirm("Update confirmed attendance?",
            "This will change $count already-synced mark(s) to ${mark.title.lowercase()}. The server may require additional permission or reject a conflicting edit.",
            "Apply to editable students", { pendingBulk = null }, {
                pendingBulk = null
                vm.markAll(mark.code)
            })
    }
    if (leaveConfirm) {
        AttendanceConfirm("Leave this attendance sheet?",
            "${state.markedCount} unsaved mark(s) will be cleared. Marks already saved on this device will remain in the offline queue.",
            "Leave screen", { leaveConfirm = false }, {
                leaveConfirm = false
                onBack()
            })
    }
    if (saveConfirm) {
        AttendanceConfirm("Save this attendance sheet?",
            "Save ${state.markedCount} edited mark(s) for ${state.currentSectionLabel} on ${AttendanceCalendar.friendly(state.date)}. " +
                "Marks are secured on this device first, then uploaded when possible.",
            "Save on device", { saveConfirm = false }, {
                saveConfirm = false
                vm.submit()
            })
    }
    pendingDiscard?.let { opId ->
        AttendanceConfirm("Remove local record?",
            "Only remove an unsynced entry after verifying the backend record or speaking with an administrator. " +
                "A timed-out upload could already have succeeded.",
            "Remove local copy", { pendingDiscard = null }, {
                pendingDiscard = null
                vm.discard(opId)
            })
    }

    if (missedOpen) {
        AttendanceMissedRoute(daily = state, onBack = { missedOpen = false })
        return
    }
    if (workspace != null) {
        AttendanceInsightsRoute(view = workspace!!, daily = state, onBack = { workspace = null })
        return
    }

    val hasAccess = state.branchId != null && state.canMark && state.canReadSections && state.canReadStudents
    Scaffold(containerColor = AttendancePalette.canvas,
        topBar = {
            SchoolOSScreenHeader("Attendance", onBack = { if (state.markedCount > 0) leaveConfirm = true else onBack() },
                subtitle = "Daily class register",
                actions = {
                    SchoolOSIconAction(onClick = { if (state.selectedSectionId == null) vm.loadSections() else vm.loadRoster() },
                        enabled = hasAccess && !state.busy, description = "Refresh class roster", icon = Icons.Filled.Refresh)
                })
        },
        bottomBar = {
            if (hasAccess && state.students.isNotEmpty()) {
                Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 12.dp,
                    border = BorderStroke(1.dp, AttendancePalette.outline)) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        SchoolOSCenteredAction { SchoolOSButton(onClick = { saveConfirm = true }, modifier = Modifier, enabled = !state.busy && state.markedCount > 0 && state.date.isNotBlank() &&
                                state.storageError == null) {
                            if (state.busy) CircularProgressIndicator(Modifier.size(SchoolOSSize.buttonIcon), strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary)
                            else Text(if (state.markedCount > 0) "Save ${state.markedCount} changes on device"
                                else "All changes saved")
                        } }
                        Text("Safe on your device before syncing to school",
                            modifier = Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.labelSmall,
                            color = AttendancePalette.muted,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        }
    ) { scaffoldPadding ->
        LazyColumn(Modifier.fillMaxSize().padding(scaffoldPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (state.branchId == null) {
                item { AttendanceNotice("Choose a campus on Home to take attendance.", danger = false) }
            } else if (!hasAccess) {
                item { AttendanceMoreLinks(onOpenMissed = { missedOpen = true }) { workspace = it } }
                item { AttendanceNotice("You need ATTENDANCE_MARK, CLASS_SECTION_VIEW and STUDENT_VIEW access for this campus.", danger = true) }
            } else {
                item {
                    AttendanceWelcome(state)
                }
                item { AttendanceMoreLinks(onOpenMissed = { missedOpen = true }) { workspace = it } }
                item {
                    AttendanceQueuePanel(state, showQueue, onToggleDetails = { showQueue = !showQueue },
                        onRetry = vm::retryAll, onDiscard = { pendingDiscard = it })
                }
                item {
                    AttendanceSelectionPanel(state,
                        onChooseSection = { showSections = true },
                        onChooseDate = { showDate = true })
                }
                item {
                    AttendanceScannerPanel(
                        state = state,
                        permissionGranted = cameraPermission.granted,
                        requestPermission = cameraPermission.request,
                        mode = scannerMode,
                        coordinator = vm.scanCoordinatorForInput,
                        onMode = { mode ->
                            vm.rearmScanInput()
                            scannerMode = mode
                            if (mode == "camera" && !cameraPermission.granted) cameraPermission.request()
                        },
                        onCameraScan = vm::onAttendanceQrDetected,
                        onHidEvents = vm::onAttendanceHidScanEvents,
                    )
                }
                state.storageError?.let { item { AttendanceNotice(it, true) } }
                state.error?.let { item { AttendanceNotice(it, true) } }
                state.scanError?.let { item { AttendanceNotice(it, true) } }
                state.message?.let { item { AttendanceNotice(it, false) } }
                if (state.rosterLoading) item {
                    Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AttendancePalette.primary)
                    }
                }
                if (!state.rosterLoading && state.selectedSectionId != null && state.students.isEmpty()) {
                    item { AttendanceNotice("No students found. Connect once while online to cache this class roster.", false) }
                }
                if (state.students.isNotEmpty()) {
                    if (state.date.isBlank()) item {
                        AttendanceNotice("Choose your attendance date above to begin marking this class.", false)
                    }
                    item {
                        AttendanceMarkingHeader(state, onBulk = { mark ->
                            if (vm.syncedMarksAffectedByBulk(mark.code) > 0) pendingBulk = mark
                            else vm.markAll(mark.code)
                        })
                    }
                    items(state.students, key = { it.id ?: it.label }) { student ->
                        val id = student.id
                        val savedOp = id?.let { studentId ->
                            state.sectionOperations.lastOrNull { it.studentId == studentId }
                        }
                        val draft = id?.let { state.selectedStatuses[it] }
                        AttendanceStudentCard(student = student, mark = draft ?: savedOp?.status,
                            savedOp = savedOp, isDraft = draft != null,
                            isScanned = id != null && id in state.scannedStudentIds,
                            enabled = id != null && !state.busy && state.date.isNotBlank() &&
                                (savedOp == null || savedOp.state == "SAVED_LOCALLY" && savedOp.attempts == 0 ||
                                    savedOp.state == "SYNCED" && state.canUpdate),
                            onMark = { status -> id?.let { vm.mark(it, status) } })
                    }
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }
}

@Composable
private fun AttendanceScannerPanel(
    state: AttendanceUiState,
    permissionGranted: Boolean,
    requestPermission: () -> Unit,
    mode: String,
    coordinator: ScanCoordinator,
    onMode: (String) -> Unit,
    onCameraScan: (String) -> Unit,
    onHidEvents: (List<ScanEvent>) -> Unit,
) {
    AttendancePanel {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Student ID scan", style = MaterialTheme.typography.titleMedium,
                color = AttendancePalette.navy, fontWeight = FontWeight.Bold)
            Text("A valid card identifies a student on this class roster. Scanning does not mark or submit attendance.",
                style = MaterialTheme.typography.bodySmall, color = AttendancePalette.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SchoolOSOutlinedButton(onClick = { onMode("hid") }) { Text("USB/Bluetooth scanner") }
                SchoolOSOutlinedButton(onClick = {
                    onMode("camera")
                    if (!permissionGranted) requestPermission()
                }) { Text("Phone camera") }
            }
            if (mode == "hid") {
                key(state.selectedSectionId, state.date) {
                    HidScanInput(
                        label = "Student ID card QR",
                        coordinator = coordinator,
                        onEvents = onHidEvents,
                        enabled = state.selectedSectionId != null && state.date.isNotBlank() && state.students.isNotEmpty()
                            && state.scanPendingCount < 16,
                    )
                }
            } else if (permissionGranted) {
                SchoolOSQrScanner(
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                    active = state.selectedSectionId != null && state.date.isNotBlank() && state.students.isNotEmpty()
                        && state.scanPendingCount == 0,
                    onDetected = onCameraScan,
                )
            } else {
                SchoolOSButton("Allow camera", onClick = requestPermission)
            }
            if (state.scanPendingCount > 0) {
                Text("Verifying ${state.scanPendingCount} scan(s)…", style = MaterialTheme.typography.bodySmall)
            }
            if (state.scanPendingCount >= 16) {
                Text("Scan queue is full. Wait for verification to finish before scanning again.",
                    style = MaterialTheme.typography.bodySmall, color = AttendancePalette.warning)
            }
        }
    }
}

@Composable
private fun AttendanceWelcome(state: AttendanceUiState) {
    SchoolOSHeroCard {
        Text("TEACHER WORKSPACE", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(SchoolOSSpace.sm))
        Text("A simpler way to take the register.", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(SchoolOSSpace.xs))
        Text(if (state.offlineRoster) "You're working with a saved class list. You can record attendance offline."
            else "Tap once, save safely, and get on with your day.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun AttendanceSelectionPanel(state: AttendanceUiState, onChooseSection: () -> Unit, onChooseDate: () -> Unit) {
    AttendancePanel {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Your class & date", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold, color = AttendancePalette.navy)
            AttendanceSelector("CLASS SECTION", state.currentSectionLabel, enabled = !state.busy && !state.sectionsLoading,
                onClick = onChooseSection, calendar = false)
            AttendanceSelector("ATTENDANCE DATE", AttendanceCalendar.friendly(state.date),
                enabled = !state.busy, onClick = onChooseDate, calendar = true)
            if (state.sectionsLoading) Text("Loading your classes…", color = AttendancePalette.muted)
            if (!state.sectionsLoading && state.sections.isEmpty()) Text(
                "No class sections loaded. Connect to the server once to download your classes.",
                style = MaterialTheme.typography.bodySmall, color = AttendancePalette.muted)
            if (state.offlineRoster) AttendancePill("Using saved roster", AttendancePalette.warning, AttendancePalette.warningSoft)
        }
    }
}

@Composable
private fun AttendanceSelector(label: String, value: String, calendar: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Surface(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(15.dp),
        border = BorderStroke(1.dp, AttendancePalette.outline)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = AttendancePalette.muted)
                Text(value, style = MaterialTheme.typography.bodyLarge, color = AttendancePalette.navy,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(if (calendar) Icons.Filled.DateRange else Icons.Filled.KeyboardArrowDown,
                contentDescription = if (calendar) "Open calendar" else "Choose section",
                tint = AttendancePalette.primary)
        }
    }
}

@Composable
private fun AttendanceMarkingHeader(state: AttendanceUiState, onBulk: (AttendanceMark) -> Unit) {
    AttendancePanel {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Class register", style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold, color = AttendancePalette.navy)
                    Text("${state.classMarkedCount} of ${state.students.size} students marked",
                        style = MaterialTheme.typography.bodySmall, color = AttendancePalette.muted)
                }
                AttendancePill("${state.students.size} students", AttendancePalette.primary, AttendancePalette.primarySoft)
            }
            AttendanceProgress(if (state.students.isEmpty()) 0f
                else state.classMarkedCount.toFloat() / state.students.size)
            val statuses = state.students.mapNotNull { student ->
                student.id?.let { id -> state.selectedStatuses[id] ?:
                    state.sectionOperations.lastOrNull { it.studentId == id }?.status }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AttendanceMark.entries.forEach { option ->
                    Text("${option.title}: ${statuses.count { it == option.code }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = option.tint)
                }
            }
            HorizontalDivider(color = AttendancePalette.outline)
            Text("Quick mark everyone", style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold, color = AttendancePalette.navy)
            Text("Start with the whole class, then tap any student's exception.",
                style = MaterialTheme.typography.bodySmall, color = AttendancePalette.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AttendanceBulkButton(AttendanceMark.PRESENT, !state.busy && state.date.isNotBlank(), { onBulk(AttendanceMark.PRESENT) }, Modifier.weight(1f))
                AttendanceBulkButton(AttendanceMark.ABSENT, !state.busy && state.date.isNotBlank(), { onBulk(AttendanceMark.ABSENT) }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AttendanceBulkButton(AttendanceMark.LATE, !state.busy && state.date.isNotBlank(), { onBulk(AttendanceMark.LATE) }, Modifier.weight(1f))
                AttendanceBulkButton(AttendanceMark.EXCUSED, !state.busy && state.date.isNotBlank(), { onBulk(AttendanceMark.EXCUSED) }, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AttendanceStudentCard(
    student: AttendanceStudentDto, mark: String?, savedOp: OfflineAttendanceOperation?,
    isDraft: Boolean, isScanned: Boolean, enabled: Boolean, onMark: (String) -> Unit
) {
    AttendancePanel {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                Surface(shape = RoundedCornerShape(14.dp), color = AttendancePalette.primarySoft,
                    modifier = Modifier.size(44.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(student.label.take(1).uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            color = AttendancePalette.primary, fontWeight = FontWeight.Bold)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(student.label, style = MaterialTheme.typography.titleMedium,
                        color = AttendancePalette.navy, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    student.admissionNumber?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = AttendancePalette.muted)
                    }
                    if (isScanned) {
                       Text("Student ID verified for this register", style = MaterialTheme.typography.labelSmall,
                           color = AttendancePalette.primary)
                    }
                }
                val label = when {
                    isDraft -> "Not saved yet"
                    savedOp?.state == "SYNCED" -> "Synced"
                    savedOp?.state == "SYNCING" -> "Syncing"
                    savedOp?.state == "FAILED" -> "Needs review"
                    savedOp?.state == "SAVED_LOCALLY" -> "Saved on device"
                    else -> "Not marked"
                }
                val color = when {
                    isDraft -> AttendancePalette.primary
                    savedOp?.state == "SYNCED" -> AttendancePalette.good
                    savedOp?.state == "FAILED" -> AttendancePalette.danger
                    savedOp?.state == "SAVED_LOCALLY" -> AttendancePalette.warning
                    else -> AttendancePalette.muted
                }
                AttendancePill(label, color, when {
                    isDraft -> AttendancePalette.primarySoft
                    savedOp?.state == "SYNCED" -> AttendancePalette.goodSoft
                    savedOp?.state == "FAILED" -> AttendancePalette.dangerSoft
                    savedOp?.state == "SAVED_LOCALLY" -> AttendancePalette.warningSoft
                    else -> AttendancePalette.canvas
                })
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AttendanceMark.entries.forEach { status ->
                    AttendanceMarkChoice(status, selected = status.code == mark,
                        enabled = enabled, onClick = { onMark(status.code) }, modifier = Modifier.weight(1f))
                }
            }
            if (savedOp?.state == "FAILED" && savedOp.error != null) {
                Text("Needs review: ${savedOp.error}", style = MaterialTheme.typography.bodySmall,
                    color = AttendancePalette.danger)
            } else if (savedOp?.state == "SAVED_LOCALLY" && savedOp.error != null) {
                Text("Waiting to reconnect. Your mark is safe on this device.",
                    style = MaterialTheme.typography.labelSmall, color = AttendancePalette.warning)
            }
        }
    }
}

@Composable
private fun AttendanceQueuePanel(
    state: AttendanceUiState, expanded: Boolean, onToggleDetails: () -> Unit,
    onRetry: () -> Unit, onDiscard: (String) -> Unit
) {
    AttendancePanel {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Attendance sync", style = MaterialTheme.typography.titleMedium,
                        color = AttendancePalette.navy, fontWeight = FontWeight.Bold)
                    Text("Campus queue Â· Automatic while app is open",
                        color = AttendancePalette.muted, style = MaterialTheme.typography.bodySmall)
                }
                AttendancePill(if (state.unsyncedCount == 0) "Up to date" else "${state.unsyncedCount} to check",
                    if (state.unsyncedCount == 0) AttendancePalette.good else AttendancePalette.warning,
                    if (state.unsyncedCount == 0) AttendancePalette.goodSoft else AttendancePalette.warningSoft)
            }
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                AttendanceCountItem(state.pendingCount, "Saved locally", AttendancePalette.warning, Modifier.weight(1f))
                AttendanceCountItem(state.syncingCount, "Syncing", AttendancePalette.primary, Modifier.weight(1f))
                AttendanceCountItem(state.syncedCount, "Synced", AttendancePalette.good, Modifier.weight(1f))
                AttendanceCountItem(state.failedCount, "Needs review", AttendancePalette.danger, Modifier.weight(1f))
            }
            if (state.failedCount > 0) Text(
                "Some records need attention. A retry will never override a server conflict or a locked session.",
                style = MaterialTheme.typography.bodySmall, color = AttendancePalette.danger)
            if (state.storageError != null) Text(state.storageError,
                style = MaterialTheme.typography.bodySmall, color = AttendancePalette.danger)
            SchoolOSActionGroup() {
                SchoolOSOutlinedButton(onClick = onRetry, modifier = Modifier, enabled = !state.queueBusy && !state.busy &&
                        state.pendingCount + state.failedCount > 0 && state.storageError == null) {
                    if (state.queueBusy) CircularProgressIndicator(Modifier.size(SchoolOSSize.buttonIcon), strokeWidth = 2.dp)
                    else SchoolOSButtonIcon(Icons.Filled.Refresh, contentDescription = null, Modifier.size(SchoolOSSize.buttonIcon))
                    Spacer(Modifier.width(SchoolOSSpace.sm))
                    Text(if (state.queueBusy) "Syncing queue" else "Retry all")
                }
                SchoolOSOutlinedButton(onClick = onToggleDetails, enabled = state.operations.isNotEmpty()) {
                    Text(if (expanded) "Hide details" else "Review queue")
                    SchoolOSButtonIcon(Icons.Filled.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(SchoolOSSize.buttonIcon))
                }
            }
            if (expanded) {
                HorizontalDivider(color = AttendancePalette.outline)
                val unsynced = state.operations.filter { it.state != "SYNCED" }.asReversed()
                if (unsynced.isEmpty()) Text("Everything here has been confirmed by the server.",
                    style = MaterialTheme.typography.bodySmall, color = AttendancePalette.muted)
                unsynced.take(12).forEach { op ->
                    val student = state.students.firstOrNull { it.id == op.studentId }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(student?.label ?: "Saved student entry", Modifier.weight(1f),
                                color = AttendancePalette.navy,
                                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            val label = when(op.state) {
                                "FAILED" -> "Needs review"
                                "SYNCING" -> "Syncing"
                                else -> "Saved locally"
                            }
                            AttendancePill(label,
                                if (op.state == "FAILED") AttendancePalette.danger else AttendancePalette.warning,
                                if (op.state == "FAILED") AttendancePalette.dangerSoft else AttendancePalette.warningSoft)
                        }
                        Text("${AttendanceCalendar.friendly(op.date)} Â· ${AttendanceMark.from(op.status)?.title ?: op.status}",
                            style = MaterialTheme.typography.bodySmall, color = AttendancePalette.muted)
                        op.error?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                            color = if (op.state == "FAILED") AttendancePalette.danger else AttendancePalette.muted) }
                        if (op.state == "FAILED") {
                            SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = { onDiscard(op.operationId) }) {
                                Text("Review / remove local copy")
                            } }
                        }
                    }
                    HorizontalDivider(color = AttendancePalette.outline)
                }
                if (unsynced.size > 12) Text("${unsynced.size - 12} more queued records. Retry all covers the entire campus queue.",
                    style = MaterialTheme.typography.bodySmall, color = AttendancePalette.muted)
            }
        }
    }
}

@Composable
internal fun AttendanceNotice(message: String, danger: Boolean) {
    Surface(color = if (danger) AttendancePalette.dangerSoft else AttendancePalette.primarySoft,
        shape = RoundedCornerShape(15.dp)) {
        Text(message, Modifier.fillMaxWidth().padding(14.dp),
            color = if (danger) AttendancePalette.danger else AttendancePalette.navy,
            style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun AttendanceMoreLinks(onOpenMissed: () -> Unit, onOpen: (AttendanceWorkspace) -> Unit) {
    AttendancePanel {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("More from attendance", color = AttendancePalette.navy,
                fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text("Subject lessons, individual history, and campus reports.",
                style = MaterialTheme.typography.bodySmall, color = AttendancePalette.muted)
            SchoolOSCenteredAction {
                SchoolOSOutlinedButton(onClick = onOpenMissed) { Text("Missed attendance") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "Subjects" to AttendanceWorkspace.SUBJECT,
                    "History" to AttendanceWorkspace.HISTORY,
                    "Reports" to AttendanceWorkspace.REPORTS
                ).forEach { (label, destination) ->
                    SchoolOSOutlinedButton(onClick = { onOpen(destination) }, modifier = Modifier) {
                        Text(label,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1, softWrap = false,
                            overflow = TextOverflow.Clip)
                    }
                }
            }
        }
    }
}

