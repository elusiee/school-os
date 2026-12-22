package com.empuci.schoolmgt.feature.attendance.presentation

import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import com.empuci.schoolmgt.core.ui.components.*
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.feature.academicsetup.data.AcademicSetupApi
import com.empuci.schoolmgt.feature.attendance.data.AttendanceAssignedSubject
import com.empuci.schoolmgt.feature.attendance.data.AttendanceApi
import com.empuci.schoolmgt.feature.attendance.data.AttendanceHistoryLine
import com.empuci.schoolmgt.feature.attendance.data.AttendanceInsightsApi
import com.empuci.schoolmgt.feature.attendance.data.AttendanceOverview
import com.empuci.schoolmgt.feature.attendance.data.AttendanceStudentDto
import com.empuci.schoolmgt.feature.attendance.data.AttendanceStudentHistory
import com.empuci.schoolmgt.feature.attendance.data.AttendanceSyncCoordinator
import com.empuci.schoolmgt.feature.attendance.data.attendanceDaySummaries
import com.empuci.schoolmgt.feature.attendance.data.AttendanceDaySummary
import com.empuci.schoolmgt.feature.attendance.data.AttendanceReportMark
import com.empuci.schoolmgt.feature.attendance.data.nowAttendanceMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** Secondary attendance workspace. All writes pass through the same durable idempotent sync queue. */
internal enum class AttendanceWorkspace(val title: String, val hint: String) {
    SUBJECT("Subject register", "Attendance for a lesson"),
    HISTORY("Student history", "A student's attendance record"),
    REPORTS("Reports", "Attendance trends and exports")
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun AttendanceInsightsRoute(
    view: AttendanceWorkspace, daily: AttendanceUiState, onBack: () -> Unit
) {
    val sessionManager: SessionManager = koinInject()
    val apiClient: AuthenticatedSchoolApiClient = koinInject()
    val attendanceApi: AttendanceApi = koinInject()
    val coordinator: AttendanceSyncCoordinator = koinInject()
    val api = remember(apiClient) { AttendanceInsightsApi(apiClient) }
    val teachingDirectoryApi = remember(apiClient) { AcademicSetupApi(apiClient) }
    val operations by coordinator.operations.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val branch = daily.branchId
    val owner = daily.ownerKey
    val session = (sessionManager.state.value as? SessionState.SignedIn)?.session
    val permissions = session?.let { PermissionEvaluator.visiblePermissionCodes(it, branch).toSet() } ?: emptySet()
    val canHistory = branch != null && "ATTENDANCE_VIEW" in permissions && daily.canReadStudents
    val canReport = branch != null && "ATTENDANCE_REPORT" in permissions
    val canExport = branch != null && "ATTENDANCE_EXPORT" in permissions
    val canSubject = branch != null && daily.canMark && daily.canReadStudents && daily.canReadSections && "CURRICULUM_VIEW" in permissions
    val today = remember { AttendanceCalendar.isoFromEpochMillis(nowAttendanceMillis()) }

    var sectionId by remember(branch, view) { mutableStateOf(daily.selectedSectionId) }
    var subjectId by remember(branch, view) { mutableStateOf<String?>(null) }
    var studentId by remember(branch, view) { mutableStateOf<String?>(null) }
    var selectedDate by remember(branch, view) { mutableStateOf(today) }
    var from by remember(branch, view) { mutableStateOf(today) }
    var to by remember(branch, view) { mutableStateOf(today) }
    var marks by remember(branch, view) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var roster by remember(branch, view) { mutableStateOf<List<AttendanceStudentDto>>(emptyList()) }
    var subjects by remember(branch, view) { mutableStateOf<List<AttendanceAssignedSubject>>(emptyList()) }
    var history by remember(branch, view) { mutableStateOf<AttendanceStudentHistory?>(null) }
    var report by remember(branch, view) { mutableStateOf<AttendanceOverview?>(null) }
    var loading by remember(branch, view) { mutableStateOf(false) }
    var saving by remember(branch, view) { mutableStateOf(false) }
    SchoolOSNavigationDraftGuard(marks.isNotEmpty(), saving)
    var note by remember(branch, view) { mutableStateOf<String?>(null) }
    var failure by remember(branch, view) { mutableStateOf<String?>(null) }
    var dateDialog by remember { mutableStateOf<String?>(null) }
    var sectionPicker by remember { mutableStateOf(false) }
    var subjectPicker by remember { mutableStateOf(false) }
    var studentPicker by remember { mutableStateOf(false) }
    var saveConfirm by remember { mutableStateOf(false) }
    var leaveConfirm by remember { mutableStateOf(false) }
    var bulkConfirm by remember { mutableStateOf<String?>(null) }
    var historyTick by remember(branch, view) { mutableStateOf(0) }
    var editRecord by remember { mutableStateOf<AttendanceHistoryLine?>(null) }
    var deleteRecord by remember { mutableStateOf<AttendanceHistoryLine?>(null) }
    val canEditRecords = branch != null && daily.canMark
    val isBusy = saving || loading
    val canUse = when (view) {
        AttendanceWorkspace.SUBJECT -> canSubject
        AttendanceWorkspace.HISTORY -> canHistory
        AttendanceWorkspace.REPORTS -> canReport
    }

    val sheetOps = operations.filter { it.ownerKey == owner && it.classSectionId == sectionId &&
        it.subjectId == subjectId && it.date == selectedDate && subjectId != null }
    val unsynced = sheetOps.count { it.state != "SYNCED" }
    fun baseline(student: String) = sheetOps.lastOrNull { it.studentId == student }
    fun editable(student: String): Boolean {
        val existing = baseline(student)
        return existing == null || existing.state == "SAVED_LOCALLY" && existing.attempts == 0 ||
            existing.state == "SYNCED" && "ATTENDANCE_UPDATE" in permissions
    }
    fun mark(student: String, status: String) {
        if (!editable(student)) {
            failure = "This mark is awaiting server confirmation. Resolve it from the daily attendance queue first."
            return
        }
        val old = baseline(student)
        marks = if (old?.status == status) marks - student else marks + (student to status)
        failure = null
    }
    fun markAll(status: String) {
        val editableStudents = roster.mapNotNull { it.id }.filter(::editable)
        val changed = editableStudents.filter { baseline(it)?.status != status }.associateWith { status }
        marks = marks.filterKeys { it !in editableStudents } + changed
        note = if (changed.isEmpty()) "These students already have that status." else null
    }
    fun saveSubject() {
        val sub = subjectId ?: return
        val sec = sectionId ?: return
        val key = owner ?: return
        if (marks.isEmpty() || saving) return
        val toSave = marks
        saving = true
        failure = null
        scope.launch {
            try {
                // Durable encrypted write completes before any upload.
                coordinator.saveBatch(key, branch!!, sec, selectedDate, toSave, subjectId = sub)
                marks = emptyMap()
                note = "Saved ${toSave.size} subject mark(s) on this device. Sync is automatic when online."
                try { coordinator.syncAvailable(key) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { /* durable queue retained; teacher can use Retry all on Daily */ }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { failure = "Not safely saved: ${e.message ?: "Please try again"}" }
            finally { saving = false }
        }
    }

    LaunchedEffect(branch, sectionId, view) {
        if (view == AttendanceWorkspace.REPORTS || sectionId == null || !canUse) return@LaunchedEffect
        val target = sectionId ?: return@LaunchedEffect
        loading = true
        failure = null
        roster = emptyList()
        subjects = emptyList()
        subjectId = null
        studentId = null
        marks = emptyMap()
        try {
            roster = attendanceApi.students(target)
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { failure = "Could not load students: ${e.message}" }
        if (view == AttendanceWorkspace.SUBJECT && owner != null) {
            try {
                val sectionSubjects = runCatching { api.assignedSubjects(target) }.getOrNull()
                subjects = if (!sectionSubjects.isNullOrEmpty()) sectionSubjects
                else runCatching { api.subjectAllocations() }.getOrDefault(emptyList())
                // Teacher display names are not included in the current assignment response.
                // Enrich only if the account is authorized to view campus staff. Subjects
                // themselves remain visible with CURRICULUM_VIEW when staff lookup fails.
                if ("STAFF_VIEW" in permissions && subjects.any { it.teacher == null && it.teacherId != null }) {
                    try {
                        val names = teachingDirectoryApi.staffInCampus()
                            .mapNotNull { person -> person.id?.let { it to person.displayName } }.toMap()
                        subjects = subjects.map { assignment ->
                            if (assignment.teacher != null) assignment
                            else assignment.copy(teacher = assignment.teacherId?.let(names::get))
                        }
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) {
                        note = "Subjects loaded. Teacher names could not be loaded from Staff."
                    }
                }
                coordinator.cacheSubjects(owner, target, subjects)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                subjects = coordinator.cachedSubjects(owner, target).orEmpty()
                if (subjects.isEmpty()) failure = "Load subject assignments online first: ${e.message}"
                else note = "Using saved subject assignments; the server will recheck your access."
            }
        }
        loading = false
    }

    LaunchedEffect(view, branch, studentId, from, to, historyTick) {
        if (view != AttendanceWorkspace.HISTORY || !canHistory || studentId == null) return@LaunchedEffect
        if (from > to) { history = null; failure = "From date must be on or before To date."; return@LaunchedEffect }
        loading = true
        failure = null
        history = null
        try { history = api.studentHistory(studentId!!, from, to) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { failure = "Could not load attendance history: ${e.message}" }
        finally { loading = false }
    }
    LaunchedEffect(view, branch, from, to) {
        if (view != AttendanceWorkspace.REPORTS || !canReport) return@LaunchedEffect
        if (from > to) { report = null; failure = "From date must be on or before To date."; return@LaunchedEffect }
        loading = true
        failure = null
        report = null
        try { report = api.report(from, to) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { failure = "Could not load report: ${e.message}" }
        finally { loading = false }
    }

    editRecord?.let { rec ->
        var newStatus by remember(rec.id) { mutableStateOf(rec.status) }
        var newDate by remember(rec.id) { mutableStateOf(rec.date) }
        AlertDialog(onDismissRequest = { if (!saving) editRecord = null },
            title = { Text("Edit attendance record") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Correct the status or date of this record.", style = MaterialTheme.typography.bodySmall)
                    SchoolOSChoiceChips(listOf("PRESENT", "ABSENT", "LATE", "EXCUSED").map { it to formatStatus(it) }, newStatus, { newStatus = it }, enabled = !saving)
                    SchoolOSDateField(newDate, { newDate = it }, "Date", enabled = !saving)
                }
            },
            dismissButton = { SchoolOSTextButton(onClick = { editRecord = null }, enabled = !saving) { Text("Cancel") } },
            confirmButton = {
                SchoolOSButton(onClick = {
                    val recordId = rec.id
                    if (recordId != null) scope.launch {
                        saving = true; failure = null
                        try {
                            api.updateRecord(recordId, newStatus, newDate.takeIf { it != rec.date })
                            editRecord = null; note = "Attendance record updated"; historyTick++
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) { failure = "Could not update the record: ${e.message}" }
                        finally { saving = false }
                    }
                }, enabled = !saving && (newStatus != rec.status || newDate != rec.date)) { Text(if (saving) "Saving…" else "Save") }
            })
    }
    deleteRecord?.let { rec ->
        AlertDialog(onDismissRequest = { if (!saving) deleteRecord = null },
            title = { Text("Delete this record?") },
            text = { Text("The ${formatStatus(rec.status).lowercase()} mark for ${AttendanceCalendar.friendly(rec.date)} will be removed. This cannot be undone.") },
            dismissButton = { SchoolOSTextButton(onClick = { deleteRecord = null }, enabled = !saving) { Text("Keep") } },
            confirmButton = {
                SchoolOSButton(onClick = {
                    val recordId = rec.id
                    if (recordId != null) scope.launch {
                        saving = true; failure = null
                        try {
                            api.deleteRecord(recordId)
                            deleteRecord = null; note = "Attendance record deleted"; historyTick++
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) { failure = "Could not delete the record: ${e.message}" }
                        finally { saving = false }
                    }
                }, enabled = !saving) { Text(if (saving) "Deleting…" else "Delete") }
            })
    }

    if (dateDialog != null) {
        val picker = dateDialog!!
        val current = when (picker) { "from" -> from; "to" -> to; else -> selectedDate }
        AttendanceChooseDate(current, onDismiss = { dateDialog = null }, onChoose = { date ->
            dateDialog = null
            if (picker == "from") from = date
            else if (picker == "to") to = date
            else if (marks.isEmpty()) selectedDate = date
            else { failure = "Save your draft subject marks before changing the date." }
        })
    }
    if (sectionPicker) AttendanceSectionPicker(daily.sections, sectionId,
        onDismiss = { sectionPicker = false }, onChoose = { id ->
            sectionPicker = false
            if (marks.isEmpty()) sectionId = id else failure = "Save your draft marks before switching classes."
        })
    if (subjectPicker) AttendanceSimplePicker("Choose a subject", subjects.map { subject -> subject.id to (subject.name + (subject.teacher?.let { " - ($it)" } ?: if (subject.teacherId != null) " - (Teacher assigned)" else " - (Not assigned)")) },
        onDismiss = { subjectPicker = false }, onChoose = { id ->
            subjectPicker = false
            if (marks.isEmpty()) subjectId = id else failure = "Save your draft marks before switching subjects."
        })
    if (studentPicker) AttendanceSimplePicker("Choose a student", roster.mapNotNull { s -> s.id?.let { it to s.label } },
        onDismiss = { studentPicker = false }, onChoose = { studentPicker = false; studentId = it })
    if (saveConfirm) AttendanceConfirm("Save subject register?",
        "Save ${marks.size} changed mark(s) on this device for ${AttendanceCalendar.friendly(selectedDate)}. Each mark will be safely synchronized with the server.",
        "Save locally", { saveConfirm = false }, { saveConfirm = false; saveSubject() })
    if (leaveConfirm) AttendanceConfirm("Discard unsaved changes?",
        "${marks.size} unsaved subject mark(s) will be lost. Already queued and synced records remain safe.",
        "Leave screen", { leaveConfirm = false }, { leaveConfirm = false; onBack() })
    bulkConfirm?.let { status ->
        AttendanceConfirm("Update confirmed marks?",
            "This could change previously synced attendance. The server will check revisions and permissions and reject conflicts.",
            "Continue", { bulkConfirm = null }, { bulkConfirm = null; markAll(status) })
    }

    BackHandler { if (marks.isNotEmpty()) leaveConfirm = true else onBack() }
    Scaffold(containerColor = AttendancePalette.canvas,
        topBar = {
            SchoolOSScreenHeader(view.title, onBack = { if (marks.isNotEmpty()) leaveConfirm = true else onBack() }, subtitle = view.hint)
        },
        bottomBar = {
            if (view == AttendanceWorkspace.SUBJECT && canUse && roster.isNotEmpty()) {
                Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 9.dp) {
                    Column(Modifier.fillMaxWidth().padding(15.dp)) {
                        SchoolOSCenteredAction { SchoolOSButton(onClick = { saveConfirm = true }, enabled = !saving && marks.isNotEmpty() && subjectId != null, modifier = Modifier) {
                            Text(if (saving) "Saving..." else "Save ${marks.size} changes locally")
                        } }
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (!canUse) item { AttendanceNotice("Your selected campus or permissions do not allow this view.", true) }
            else {
                item {
                    AttendancePanel {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(when (view) {
                                AttendanceWorkspace.SUBJECT -> "Your lesson register"
                                AttendanceWorkspace.HISTORY -> "Know every student's attendance"
                                AttendanceWorkspace.REPORTS -> "Your campus at a glance"
                            }, style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold, color = AttendancePalette.navy)
                            Text(when (view) {
                                AttendanceWorkspace.SUBJECT -> "Mark a subject in seconds—even offline after its roster has been cached."
                                AttendanceWorkspace.HISTORY -> "Search a student and view their dated attendance record."
                                AttendanceWorkspace.REPORTS -> "Compare attendance totals and export the selected date range."
                            }, style = MaterialTheme.typography.bodySmall, color = AttendancePalette.muted)
                        }
                    }
                }
                if (view != AttendanceWorkspace.REPORTS) {
                    item {
                        AttendancePanel {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                InsightsPickRow("CLASS SECTION", daily.sections.firstOrNull { it.id == sectionId }?.label ?: "Choose class section", onClick = { sectionPicker = true })
                                if (view == AttendanceWorkspace.SUBJECT) {
                                    InsightsPickRow("SUBJECT", subjects.firstOrNull { it.id == subjectId }?.let { assignment -> assignment.name + (assignment.teacher?.let { " - ($it)" } ?: if (assignment.teacherId != null) " - (Teacher assigned)" else " - (Not assigned)") } ?: "Choose assigned subject", onClick = { if (subjects.isNotEmpty()) subjectPicker = true })
                                    InsightsPickRow("ATTENDANCE DATE", AttendanceCalendar.friendly(selectedDate), onClick = { dateDialog = "date" })
                                } else {
                                    InsightsPickRow("STUDENT", roster.firstOrNull { it.id == studentId }?.label ?: "Choose student", onClick = { if (roster.isNotEmpty()) studentPicker = true })
                                }
                            }
                        }
                    }
                }
                if (view != AttendanceWorkspace.SUBJECT) item {
                    AttendancePanel {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Date range", fontWeight = FontWeight.Bold, color = AttendancePalette.navy)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(Modifier.weight(1f)) { InsightsPickRow("FROM", AttendanceCalendar.friendly(from), onClick = { dateDialog = "from" }) }
                                Box(Modifier.weight(1f)) { InsightsPickRow("TO", AttendanceCalendar.friendly(to), onClick = { dateDialog = "to" }) }
                            }
                            if (from > to) Text("Choose a From date on or before the To date.", color = AttendancePalette.danger)
                        }
                    }
                }
                failure?.let { item { AttendanceNotice(it, true) } }
                note?.let { item { AttendanceNotice(it, false) } }
                if (loading) item {
                    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AttendancePalette.primary)
                    }
                }
                if (view == AttendanceWorkspace.SUBJECT && !loading) {
                    if (sectionId != null && subjects.isEmpty()) item {
                        AttendanceNotice("No assigned subjects found for this class. Ask an administrator to assign a subject in Academic Setup.", false)
                    }
                    if (subjectId != null) {
                        item {
                            AttendancePanel {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text("Quick mark everyone", style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold, color = AttendancePalette.navy)
                                    Text("Mark the class, then adjust individual exceptions.", color = AttendancePalette.muted,
                                        style = MaterialTheme.typography.bodySmall)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        AttendanceBulkButton(AttendanceMark.PRESENT, !saving, {
                                            if (roster.any { it.id?.let { id -> baseline(id) }?.state == "SYNCED" }) bulkConfirm = "PRESENT"
                                            else markAll("PRESENT")
                                        }, Modifier.weight(1f))
                                        AttendanceBulkButton(AttendanceMark.ABSENT, !saving, {
                                            if (roster.any { it.id?.let { id -> baseline(id) }?.state == "SYNCED" }) bulkConfirm = "ABSENT"
                                            else markAll("ABSENT")
                                        }, Modifier.weight(1f))
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        AttendanceBulkButton(AttendanceMark.LATE, !saving, {
                                            if (roster.any { it.id?.let { id -> baseline(id) }?.state == "SYNCED" }) bulkConfirm = "LATE"
                                            else markAll("LATE")
                                        }, Modifier.weight(1f))
                                        AttendanceBulkButton(AttendanceMark.EXCUSED, !saving, {
                                            if (roster.any { it.id?.let { id -> baseline(id) }?.state == "SYNCED" }) bulkConfirm = "EXCUSED"
                                            else markAll("EXCUSED")
                                        }, Modifier.weight(1f))
                                    }
                                    Text("${marks.size} unsaved • $unsynced waiting for sync", style = MaterialTheme.typography.bodySmall,
                                        color = AttendancePalette.muted)
                                }
                            }
                        }
                        items(roster, key = { it.id ?: it.label }) { student ->
                            val id = student.id
                            val existing = id?.let(::baseline)
                            val selected = id?.let { marks[it] } ?: existing?.status
                            AttendancePanel {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(student.label, fontWeight = FontWeight.SemiBold, color = AttendancePalette.navy)
                                    if (existing != null) {
                                        val statusText = when (existing.state) {
                                            "SYNCED" -> "Synced"
                                            "FAILED" -> "Needs review"
                                            "SYNCING" -> "Syncing"
                                            else -> "Saved locally"
                                        }
                                        Text(statusText, color = if (existing.state == "FAILED") AttendancePalette.danger else AttendancePalette.muted,
                                            style = MaterialTheme.typography.labelSmall)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        AttendanceMark.entries.forEach { option ->
                                            AttendanceMarkChoice(option, selected == option.code,
                                                enabled = !saving && id != null && editable(id),
                                                onClick = { if (id != null) mark(id, option.code) },
                                                modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            AttendanceNotice("Subject marks use the encrypted offline queue and server revision checks. Use Retry all in Daily Attendance if a mark needs another attempt.", false)
                        }
                    }
                }
                if (view == AttendanceWorkspace.HISTORY && !loading) {
                    history?.let { data ->
                        item { InsightsSummary(data.present, data.absent, data.late, data.excused) }
                        if (data.records.isEmpty()) item { AttendanceNotice("No records for this date range.", false) }
                        items(data.records, key = { it.id ?: it.date + it.status }) { row ->
                            InsightsRecordRow(row, null,
                                onEdit = if (canEditRecords && row.id != null) ({ editRecord = row }) else null,
                                onDelete = if (canEditRecords && row.id != null) ({ deleteRecord = row }) else null)
                        }
                    }
                }
                if (view == AttendanceWorkspace.REPORTS && !loading) {
                    report?.let { data ->
                        item { InsightsSummary(data.present, data.absent, data.late, data.excused) }
                        if (canExport) item {
                            SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = {
                                scope.launch {
                                    try {
                                        val csv = api.exportCsv(from, to)
                                        clipboard.setText(AnnotatedString(csv))
                                        note = "Report CSV copied. Paste it into a secure file or spreadsheet."
                                    } catch (e: Exception) { failure = "Export failed: ${e.message}" }
                                }
                            }, modifier = Modifier) { Text("Copy CSV report") } }
                        }
                        TextRecordsHeader(data.records.size)
                        if (data.records.isEmpty()) item { AttendanceNotice("No attendance records in this date range.", false) }
                        val daily = attendanceDaySummaries(data.records.map { AttendanceReportMark(it.date, it.status) })
                        items(daily, key = { it.date }) { day -> InsightsDayCard(day) }
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun InsightsPickRow(label: String, value: String, onClick: () -> Unit) {
    Surface(Modifier.fillMaxWidth().clickable(onClick = onClick),
        color = AttendancePalette.canvas, shape = RoundedCornerShape(13.dp),
        border = BorderStroke(1.dp, AttendancePalette.outline)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = AttendancePalette.muted)
            Text(value, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium, color = AttendancePalette.navy,
                fontWeight = FontWeight.SemiBold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AttendanceSimplePicker(title: String, options: List<Pair<String, String>>,
    onDismiss: () -> Unit, onChoose: (String) -> Unit) {
    var search by remember { mutableStateOf("") }
    val results = remember(options, search) {
        options.filter { it.second.contains(search.trim(), ignoreCase = true) }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold, color = AttendancePalette.navy)
            SchoolOSTextField(search, { search = it }, "Search by name", singleLine = true, modifier = Modifier.fillMaxWidth())
            LazyColumn(Modifier.height(350.dp), contentPadding = PaddingValues(bottom = 25.dp)) {
                if (results.isEmpty()) item {
                    Text("No matching results", Modifier.padding(14.dp), color = AttendancePalette.muted)
                }
                items(results, key = { it.first }) { (id, name) ->
                    SchoolOSTextButton(onClick = { onChoose(id) }, modifier = Modifier) {
                        Text(name, modifier = Modifier.fillMaxWidth())
                    }
                    HorizontalDivider(color = AttendancePalette.outline)
                }
            }
        }
    }
}

@Composable
private fun InsightsSummary(p: Long, a: Long, l: Long, e: Long) {
    AttendancePanel {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Attendance summary", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold, color = AttendancePalette.navy)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AttendanceCountItem(p.toInt(), "Present", AttendancePalette.good, Modifier.weight(1f))
                AttendanceCountItem(a.toInt(), "Absent", AttendancePalette.danger, Modifier.weight(1f))
                AttendanceCountItem(l.toInt(), "Late", AttendancePalette.warning, Modifier.weight(1f))
                AttendanceCountItem(e.toInt(), "Excused", AttendancePalette.purple, Modifier.weight(1f))
            }
        }
    }
}

private fun formatStatus(value: String): String = when (value) {
    "PRESENT" -> "Present"
    "ABSENT" -> "Absent"
    "LATE" -> "Late"
    "EXCUSED" -> "Excused"
    else -> value
}

@Composable
private fun InsightsRecordRow(record: AttendanceHistoryLine, studentId: String?,
    onEdit: (() -> Unit)? = null, onDelete: (() -> Unit)? = null) {
    AttendancePanel {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(AttendanceCalendar.friendly(record.date),
                    fontWeight = FontWeight.SemiBold, color = AttendancePalette.navy)
                Text(if (record.subjectId == null) "Daily attendance" else record.subjectName ?: "Subject attendance",
                    style = MaterialTheme.typography.bodySmall, color = AttendancePalette.muted)
            }
            val m = AttendanceMark.from(record.status)
            AttendancePill(formatStatus(record.status), m?.tint ?: AttendancePalette.muted,
                m?.soft ?: AttendancePalette.canvas)
            if (onEdit != null) SchoolOSIconAction(onClick = onEdit, description = "Edit record", icon = androidx.compose.material.icons.Icons.Default.Edit)
            if (onDelete != null) SchoolOSIconAction(onClick = onDelete, description = "Delete record", icon = androidx.compose.material.icons.Icons.Default.Delete)
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.TextRecordsHeader(count: Int) {
    item { Text("Recent records ($count)", fontWeight = FontWeight.Bold, color = AttendancePalette.navy) }
}

@Composable
private fun InsightsDayCard(day: AttendanceDaySummary) {
    AttendancePanel {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(AttendanceCalendar.friendly(day.date), modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.Bold, color = AttendancePalette.navy)
                Text("${day.total} marks", style = MaterialTheme.typography.labelMedium, color = AttendancePalette.muted)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${day.present} present", style = MaterialTheme.typography.labelSmall, color = AttendancePalette.good)
                Text("${day.absent} absent", style = MaterialTheme.typography.labelSmall, color = AttendancePalette.danger)
                Text("${day.late} late", style = MaterialTheme.typography.labelSmall, color = AttendancePalette.warning)
                Text("${day.excused} excused", style = MaterialTheme.typography.labelSmall, color = AttendancePalette.purple)
            }
        }
    }
}
