package com.empuci.schoolmgt.feature.attendance.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.scanning.ScanCoordinator
import com.empuci.schoolmgt.core.scanning.ScanEvent
import com.empuci.schoolmgt.core.scanning.ScanInputSource
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.feature.attendance.data.*
import com.empuci.schoolmgt.feature.attendance.domain.AttendanceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Clock

private val statuses = setOf("PRESENT", "ABSENT", "LATE", "EXCUSED")

private fun isIsoDate(value: String): Boolean {
    val match = Regex("(\\d{4})-(\\d{2})-(\\d{2})").matchEntire(value) ?: return false
    val year = match.groupValues[1].toIntOrNull() ?: return false
    val month = match.groupValues[2].toIntOrNull() ?: return false
    val day = match.groupValues[3].toIntOrNull() ?: return false
    if (year !in 1900..2100 || month !in 1..12) return false
    val leap = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0
    return day in 1..when (month) { 2 -> if (leap) 29 else 28; 4, 6, 9, 11 -> 30; else -> 31 }
}

data class AttendanceUiState(
    val branchId: String? = null,
    val ownerKey: String? = null,
    val canMark: Boolean = false,
    val canUpdate: Boolean = false,
    val canReadStudents: Boolean = false,
    val canReadSections: Boolean = false,
    val sections: List<AttendanceSectionDto> = emptyList(),
    val selectedSectionId: String? = null,
    val date: String = "",
    val students: List<AttendanceStudentDto> = emptyList(),
    val selectedStatuses: Map<String, String> = emptyMap(),
    val scannedStudentIds: Set<String> = emptySet(),
    val scanPendingCount: Int = 0,
    val scanError: String? = null,
    val operations: List<OfflineAttendanceOperation> = emptyList(),
    val storageError: String? = null,
    val offlineRoster: Boolean = false,
    val sectionsLoading: Boolean = false,
    val rosterLoading: Boolean = false,
    val busy: Boolean = false,
    val queueBusy: Boolean = false,
    val error: String? = null,
    val message: String? = null
) {
    val markedCount: Int get() = selectedStatuses.size
    val pendingCount: Int get() = operations.count { it.state == "SAVED_LOCALLY" }
    val syncingCount: Int get() = operations.count { it.state == "SYNCING" }
    val unsyncedCount: Int get() = pendingCount + syncingCount + failedCount
    val failedCount: Int get() = operations.count { it.state == "FAILED" }
    val syncedCount: Int get() = operations.count { it.state == "SYNCED" }
    val sectionOperations: List<OfflineAttendanceOperation> get() = operations.filter {
        it.classSectionId == selectedSectionId && it.date == date
    }
    val classMarkedCount: Int get() = students.count { student ->
        val id = student.id
        id != null && (selectedStatuses.containsKey(id) || sectionOperations.any { it.studentId == id })
    }
    val currentSectionLabel: String get() = sections.firstOrNull { it.id == selectedSectionId }?.label ?: "Choose a class"
}

class AttendanceViewModel(
    private val repository: AttendanceRepository,
    private val sessionManager: SessionManager,
    private val coordinator: AttendanceSyncCoordinator
) : ViewModel() {
    private val _state = MutableStateFlow(AttendanceUiState())
    val state = _state.asStateFlow()
    private var fetchJob: Job? = null
    private var saveJob: Job? = null
    private val scanCoordinator = ScanCoordinator()
    val scanCoordinatorForInput: ScanCoordinator get() = scanCoordinator
    private val scanJobs = mutableSetOf<Job>()

    init {
        viewModelScope.launch {
            coordinator.operations.collect { ops ->
                val owner = _state.value.ownerKey
                _state.value = _state.value.copy(operations = ops.filter { it.ownerKey == owner })
            }
        }
        viewModelScope.launch {
            coordinator.storageError.collect { text ->
                _state.value = _state.value.copy(storageError = text)
            }
        }
        viewModelScope.launch {
            sessionManager.activeBranchId.collect { branch ->
                fetchJob?.cancel()
                saveJob?.cancel()
                cancelScanJobs()
                scanCoordinator.reset()
                val session = (sessionManager.state.value as? SessionState.SignedIn)?.session
                val perms = session?.let { PermissionEvaluator.visiblePermissionCodes(it, branch).toSet() }
                    ?: emptySet()
                val owner = if (branch != null && session != null)
                    attendanceOwner(session.schoolSlug, session.user.id, branch) else null
                _state.value = AttendanceUiState(
                    branchId = branch, ownerKey = owner,
                    canMark = branch != null && "ATTENDANCE_MARK" in perms,
                    canUpdate = branch != null && "ATTENDANCE_UPDATE" in perms,
                    canReadStudents = branch != null && "STUDENT_VIEW" in perms,
                    canReadSections = branch != null && "CLASS_SECTION_VIEW" in perms,
                    operations = coordinator.operations.value.filter { it.ownerKey == owner },
                    storageError = coordinator.storageError.value
                )
                if (branch != null && "CLASS_SECTION_VIEW" in perms) loadSections()
            }
        }
    }

    fun clearMessage() { _state.value = _state.value.copy(error = null, message = null, scanError = null) }

    fun onAttendanceQrDetected(raw: String) {
        consumeScanEvent(scanCoordinator.offerPayload(raw, ScanInputSource.CAMERA, Clock.System.now().toEpochMilliseconds()))
    }

    fun onAttendanceHidScanEvents(events: List<ScanEvent>) {
        events.forEach(::consumeScanEvent)
    }

    fun rearmScanInput() {
        scanCoordinator.rearm()
    }

    private fun consumeScanEvent(event: ScanEvent) {
        when (event) {
            is ScanEvent.Accepted -> processAttendanceScan(event.submissionId, event.result.payload)
            ScanEvent.Duplicate -> Unit
            ScanEvent.Backpressure -> _state.value = _state.value.copy(
                scanError = "Too many scans are being checked. Wait for verification to finish and retry.",
            )
            is ScanEvent.Rejected -> _state.value = _state.value.copy(
                scanError = "The scan was incomplete or malformed. Resume scanner input and try again.",
            )
        }
    }

    private fun processAttendanceScan(submissionId: Long, raw: String) {
        val snapshot = _state.value
        val branch = snapshot.branchId
        val section = snapshot.selectedSectionId
        val date = snapshot.date
        if (!snapshot.canMark || branch == null || section == null || snapshot.rosterLoading
            || !isIsoDate(snapshot.date)) {
            scanCoordinator.fail(submissionId)
            _state.value = snapshot.copy(scanError = "Choose an authorized class and load its roster before scanning.")
            return
        }
        val token = raw.trim().removePrefix("SCHOOL-OS-ID:")
        if (!Regex("^[A-Za-z0-9_-]{40,64}$").matches(token)) {
            scanCoordinator.fail(submissionId)
            _state.value = snapshot.copy(scanError = "This QR code is not a valid student ID card.")
            return
        }
        _state.value = snapshot.copy(scanPendingCount = snapshot.scanPendingCount + 1, scanError = null)
        val scanJob = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                val resolved = repository.resolveStudentCard(
                    AttendanceStudentCardScanRequest(token, section),
                )
                if (_state.value.branchId == branch && _state.value.selectedSectionId == section
                    && _state.value.date == date) {
                    if (_state.value.students.any { it.id == resolved.studentProfileId }) {
                        _state.value = _state.value.copy(
                            scannedStudentIds = _state.value.scannedStudentIds + resolved.studentProfileId,
                            message = "Student identified. Review the highlighted roster row; attendance was not changed.",
                        )
                    } else {
                        _state.value = _state.value.copy(
                            scanError = "This student is not on the selected active class roster.",
                        )
                    }
                    scanCoordinator.complete(submissionId, Clock.System.now().toEpochMilliseconds())
                } else {
                    scanCoordinator.fail(submissionId)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                scanCoordinator.fail(submissionId)
                if (_state.value.branchId == branch && _state.value.selectedSectionId == section
                    && _state.value.date == date) {
                    _state.value = _state.value.copy(
                        scanError = "The student ID card could not be verified for this register. Try again.",
                    )
                }
            } finally {
                if (_state.value.branchId == branch && _state.value.selectedSectionId == section
                    && _state.value.date == date) {
                    _state.value = _state.value.copy(
                        scanPendingCount = (_state.value.scanPendingCount - 1).coerceAtLeast(0),
                    )
                }
            }
        }
        scanJobs += scanJob
        scanJob.invokeOnCompletion { scanJobs.remove(scanJob) }
        scanJob.start()
    }

    private fun cancelScanJobs() {
        scanJobs.toList().forEach(Job::cancel)
        scanJobs.clear()
    }

    fun loadSections() {
        val current = _state.value
        if (!current.canReadSections || current.busy) return
        fetchJob?.cancel()
        val branch = current.branchId
        val owner = current.ownerKey ?: return
        fetchJob = viewModelScope.launch {
            _state.value = _state.value.copy(sectionsLoading = true, error = null)
            try {
                val sections = repository.sections().filter { it.id != null && it.isActive != false }.sortedBy { it.label }
                if (_state.value.branchId == branch) {
                    coordinator.cacheSections(owner, sections)
                    _state.value = _state.value.copy(sections = sections, sectionsLoading = false)
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val cached = coordinator.cachedSections(owner)
                if (_state.value.branchId == branch) _state.value = _state.value.copy(
                    sections = cached ?: emptyList(), sectionsLoading = false,
                    message = if (cached != null) "Offline: using cached class sections. Server will recheck access before syncing." else null,
                    error = if (cached == null) "Cannot load sections. Connect once to cache your classes. ${e.message}" else null
                )
            }
        }
    }

    fun selectSection(id: String) {
        if (_state.value.busy || _state.value.selectedSectionId == id) return
        cancelScanJobs()
        scanCoordinator.reset()
        fetchJob?.cancel()
        _state.value = _state.value.copy(
            selectedSectionId = id, students = emptyList(), selectedStatuses = emptyMap(),
            scannedStudentIds = emptySet(), scanPendingCount = 0, scanError = null,
            rosterLoading = false, error = null, message = null
        )
        loadRoster()
    }

    fun setDate(value: String) {
        if (_state.value.busy) return
        cancelScanJobs()
        scanCoordinator.reset()
        _state.value = _state.value.copy(date = value.trim(), selectedStatuses = emptyMap(),
            scannedStudentIds = emptySet(), scanPendingCount = 0, scanError = null, error = null, message = null)
    }

    fun loadRoster() {
        val snapshot = _state.value
        val section = snapshot.selectedSectionId ?: return
        val owner = snapshot.ownerKey ?: return
        if (!snapshot.canReadStudents || snapshot.busy) return
        fetchJob?.cancel()
        val branch = snapshot.branchId
        fetchJob = viewModelScope.launch {
            _state.value = _state.value.copy(rosterLoading = true, error = null,
                students = emptyList(), selectedStatuses = emptyMap(), message = null)
            try {
                val students = repository.students(section)
                if (_state.value.branchId == branch && _state.value.selectedSectionId == section) {
                    coordinator.cacheRoster(owner, section, students)
                    _state.value = _state.value.copy(students = students, rosterLoading = false, offlineRoster = false)
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val cached = coordinator.cachedRoster(owner, section)
                if (_state.value.branchId == branch && _state.value.selectedSectionId == section)
                    _state.value = _state.value.copy(rosterLoading = false,
                        students = cached ?: emptyList(), offlineRoster = cached != null,
                        message = if (cached != null) "Offline roster. Changes will be checked against the current class on sync." else null,
                        error = if (cached == null) "Cannot load roster. Connect once before recording offline attendance. ${e.message}" else null)
            }
        }
    }

    fun mark(studentId: String, status: String?) {
        val current = _state.value
        if (current.busy || !current.canMark || current.rosterLoading ||
            current.students.none { it.id == studentId }) return
        if (current.date.isBlank()) {
            _state.value = current.copy(error = "Choose an attendance date before marking students.")
            return
        }
        if (status != null && status !in statuses) return
        val existing = current.sectionOperations.lastOrNull { it.studentId == studentId }
        if (existing != null && (existing.state == "SYNCING" ||
            (existing.state != "SYNCED" && existing.attempts > 0))) {
            _state.value = current.copy(error = "An earlier mark for this student is awaiting server confirmation. Do not overwrite it.")
            return
        }
        if (existing?.state == "SYNCED" && !current.canUpdate) {
            _state.value = current.copy(error = "ATTENDANCE_UPDATE permission is needed to edit an existing mark.")
            return
        }
        // Avoid submitting a redundant edit when the selected mark equals the saved mark.
        val next = if (status == null || status == existing?.status)
            current.selectedStatuses - studentId
        else current.selectedStatuses + (studentId to status)
        _state.value = current.copy(selectedStatuses = next, error = null, message = null)
    }

    /** Bulk marking changes drafts only; records that have been transmitted are protected.
     * Already-synced marks may be edited only with ATTENDANCE_UPDATE permission.
     */
    fun markAll(status: String) {
        val current = _state.value
        if (status !in statuses || current.busy || !current.canMark ||
            current.rosterLoading || current.students.isEmpty()) return
        if (current.date.isBlank()) {
            _state.value = current.copy(error = "Choose an attendance date before marking students.")
            return
        }
        val editable = current.students.mapNotNull { student ->
            val id = student.id ?: return@mapNotNull null
            val existing = current.sectionOperations.lastOrNull { it.studentId == id }
            if (existing != null && (existing.state == "SYNCING" ||
                (existing.state != "SYNCED" && existing.attempts > 0) ||
                (existing.state == "SYNCED" && !current.canUpdate))) null else id
        }.toSet()
        if (editable.isEmpty()) {
            _state.value = current.copy(error = "No editable marks in this class. Review pending or locked records first.")
            return
        }
        // Compare against the SAVED baseline, not the draft. Repeating a bulk action
        // must not unexpectedly erase previously unsaved drafts.
        val changed = editable.filter { id ->
            current.sectionOperations.lastOrNull { it.studentId == id }?.status != status
        }.associateWith { status }
        _state.value = current.copy(
            selectedStatuses = current.selectedStatuses.filterKeys { it !in editable } + changed,
            error = null, message = if (changed.isEmpty())
                "This class already has those marks. Nothing new to save." else null
        )
    }

    fun syncedMarksAffectedByBulk(status: String): Int {
        val current = _state.value
        return current.students.count { student ->
            val id = student.id ?: return@count false
            current.sectionOperations.lastOrNull { it.studentId == id }
                ?.let { it.state == "SYNCED" && it.status != status && current.canUpdate } == true
        }
    }

    fun markAllPresent() = markAll("PRESENT")

    fun submit() {
        val snapshot = _state.value
        val section = snapshot.selectedSectionId ?: return
        val owner = snapshot.ownerKey ?: return
        val branch = snapshot.branchId ?: return
        if (snapshot.busy || !snapshot.canMark || snapshot.storageError != null ||
            snapshot.rosterLoading || snapshot.sectionsLoading) return
        if (!isIsoDate(snapshot.date)) {
            _state.value = snapshot.copy(error = "Enter a valid date in YYYY-MM-DD format.")
            return
        }
        if (snapshot.selectedStatuses.isEmpty()) {
            _state.value = snapshot.copy(error = "Mark at least one student before saving.")
            return
        }
        if (snapshot.selectedStatuses.keys.any { id -> snapshot.students.none { it.id == id } }) {
            _state.value = snapshot.copy(error = "Roster changed. Reload the section and mark again.")
            return
        }
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, error = null, message = null)
            try {
                coordinator.saveBatch(owner, branch, section, snapshot.date, snapshot.selectedStatuses)
                if (_state.value.ownerKey == owner) {
                    _state.value = _state.value.copy(busy = false, selectedStatuses = emptyMap(),
                        message = "Saved locally for ${snapshot.selectedStatuses.size} student(s). Sync will run when online; check status below.")
                }
                coordinator.syncOnce()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (_state.value.ownerKey == owner) _state.value = _state.value.copy(busy = false,
                    error = "Attendance was not safely queued: ${e.message}")
            }
        }
    }

    /** One teacher action retries the whole selected-campus queue. UUIDs and payloads are unchanged. */
    fun retryAll() {
        val owner = _state.value.ownerKey ?: return
        if (_state.value.queueBusy || _state.value.storageError != null) return
        viewModelScope.launch {
            _state.value = _state.value.copy(queueBusy = true, error = null)
            try {
                coordinator.retryAll(owner)
                coordinator.syncAvailable(owner)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(error = "Could not retry attendance: ${e.message}")
            } finally {
                _state.value = _state.value.copy(queueBusy = false)
            }
        }
    }

    fun discard(operationId: String) = viewModelScope.launch {
        try { coordinator.discard(operationId) }
        catch (e: Exception) { _state.value = _state.value.copy(error = "Could not remove local entry: ${e.message}") }
    }

    fun syncNow() = retryAll()

    override fun onCleared() {
        cancelScanJobs()
        scanCoordinator.dispose()
        super.onCleared()
    }
}
