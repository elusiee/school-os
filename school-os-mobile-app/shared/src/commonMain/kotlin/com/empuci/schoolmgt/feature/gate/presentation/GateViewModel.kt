package com.empuci.schoolmgt.feature.gate.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.core.scanning.ScanCoordinator
import com.empuci.schoolmgt.core.scanning.ScanEvent
import com.empuci.schoolmgt.core.scanning.ScanInputSource
import com.empuci.schoolmgt.feature.academicsetup.domain.AcademicSetupRepository
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.feature.gate.data.*
import com.empuci.schoolmgt.feature.students.data.StudentApi
import com.empuci.schoolmgt.feature.students.data.model.StudentDto
import com.empuci.schoolmgt.feature.students.domain.StudentSearchCriteria
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlin.time.Clock

enum class GateMode(val label: String) { ARRIVING("Arriving"), LEAVING("Leaving") }
enum class GateAdminTab(val label: String) { ACTIVITY("Activity"), REPORTS("Reports"), SETTINGS("Settings"), PICKUP("Pickup"), CARDS("ID cards") }

data class GateState(
    val branchId: String? = null,
    val permissions: Set<String> = emptySet(),
    val mode: GateMode = GateMode.ARRIVING,
    val dashboard: GateDashboardDto? = null,
    val recent: List<GateActivityDto> = emptyList(),
    val classes: List<ClassOption> = emptyList(),
    val sections: List<SectionOption> = emptyList(),
    val loading: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val notice: String? = null,

    // Scanner
    val scannerOpen: Boolean = false,
    val pickupScanMode: Boolean = false,
    val scanProcessing: Boolean = false,
    val scanResult: StudentIdCardScanDto? = null,
    val scanError: String? = null,
    val dismissalPreview: GateDismissalPreviewDto? = null,
    val dismissalPhotoBytes: ByteArray? = null,
    val dismissalPhotoLoading: Boolean = false,
    val dismissalConfirmOpen: Boolean = false,
    val pickupPhotoBytes: ByteArray? = null,
    val pickupPhotoLoading: Boolean = false,

    // No-card lookup
    val noCardOpen: Boolean = false,
    val studentQuery: String = "",
    val selectedClassId: String = "",
    val selectedSectionId: String = "",
    val students: List<StudentDto> = emptyList(),
    val studentsLoading: Boolean = false,
    val selectedStudent: StudentDto? = null,
    val confirmOpen: Boolean = false,

    // Detail
    val selectedActivity: GateActivityDto? = null,
    val selectedActivityPhotoBytes: ByteArray? = null,
    val selectedActivityPhotoLoading: Boolean = false,

    // Admin sub-screens
    val adminTab: GateAdminTab? = null,
    val activity: GateActivityPageDto = GateActivityPageDto(),
    val pickupReport: GatePickupReportPageDto = GatePickupReportPageDto(),
    val reconciliation: GateReconciliationPageDto = GateReconciliationPageDto(),
    val settings: GateSettingsDto? = null,
    val dismissalPolicy: DismissalPolicyDto? = null,
    val studentDismissal: StudentDismissalStateDto? = null,
    val studentDismissalLoading: Boolean = false,
    val verification: PickupCredentialDto? = null,
    val releaseResult: PickupReleaseDto? = null,
    val cardSettings: StudentIdCardConfigDto? = null,
    val cardStatus: StudentIdCardStatusDto? = null,
    val issuedCard: StudentIdCardIssueDto? = null,
    val cardPhotoBytes: ByteArray? = null,
    val cardAssetBytes: Map<String, ByteArray> = emptyMap(),
    val cardStudentId: String = "",
    val cardSelectedStudentName: String = "",
    val cardStudents: List<StudentDto> = emptyList(),
    val cardStudentsLoading: Boolean = false,
    val cardClassId: String = "",
    val cardSectionId: String = "",
    val search: String = "",
    val eventType: String = "",
    val page: Int = 0,
) {
    fun can(code: String) = code in permissions
    val canArrive: Boolean get() = can("GATE_ARRIVAL_RECORD")
    val canLeave: Boolean get() = can("GATE_DEPARTURE_RECORD")
    val canUseGate: Boolean get() = permissions.any { it.startsWith("GATE_") || it.startsWith("PICKUP_") }
    val hasCardAccess: Boolean get() = can("SCHOOL_SETTINGS_VIEW") || can("STUDENT_VIEW") || can("STUDENT_UPDATE")
    val canManageStudentDismissal: Boolean get() = can("GATE_STUDENT_DISMISSAL_MANAGE")
}

data class ClassOption(val id: String, val name: String)
data class SectionOption(val id: String, val name: String, val classId: String)

class GateViewModel(
    private val api: GateApi,
    private val studentApi: StudentApi,
    private val academicSetup: AcademicSetupRepository,
    private val sessionManager: SessionManager,
) : ViewModel() {
    private val mutable = MutableStateFlow(GateState())
    val state: StateFlow<GateState> = mutable.asStateFlow()
    private var job: Job? = null
    private var generation = 0
    private val scanCoordinator = ScanCoordinator()
    val scanCoordinatorForInput: ScanCoordinator get() = scanCoordinator
    private var scanJob: Job? = null
    private var scanContext = GateQrContext.MOVEMENT
    private var pendingDismissalToken: String? = null
    private var verifiedPickupSecret: String? = null

    init {
        viewModelScope.launch {
            combine(sessionManager.state, sessionManager.activeBranchId) { st, branch ->
                val session = (st as? SessionState.SignedIn)?.session
                branch to session?.let { PermissionEvaluator.visiblePermissionCodes(it, branch).toSet() }.orEmpty()
            }.distinctUntilChanged().collect { (branch, permissions) ->
                job?.cancel(); scanJob?.cancel(); scanCoordinator.reset(); generation++
                pendingDismissalToken = null
                verifiedPickupSecret = null
                mutable.value = GateState(branchId = branch, permissions = permissions)
                if (permissions.any { it.startsWith("GATE_") || it.startsWith("PICKUP_") || it in setOf("SCHOOL_SETTINGS_VIEW","STUDENT_VIEW","STUDENT_UPDATE") }) {
                    refresh()
                    loadLookupData()
                }
            }
        }
    }

    private fun run(busy: Boolean = false, task: suspend () -> Unit) {
        if (mutable.value.loading || mutable.value.busy) return
        val token = generation
        mutable.value = mutable.value.copy(loading = !busy, busy = busy, error = null)
        job = viewModelScope.launch {
            try { task() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { if (token == generation) mutable.value = mutable.value.copy(error = e.message ?: "Request failed") }
            finally { if (token == generation) mutable.value = mutable.value.copy(loading = false, busy = false) }
        }
    }

    private fun requireBranch(): Boolean {
        if (mutable.value.branchId != null) return true
        mutable.value = mutable.value.copy(error = "Select a campus before using the gate.")
        return false
    }

    fun setMode(mode: GateMode) { mutable.value = mutable.value.copy(mode = mode, notice = null, error = null) }

    fun refresh() = run {
        val s = mutable.value
        if (s.can("GATE_DASHBOARD_VIEW") && requireBranch()) mutable.value = mutable.value.copy(dashboard = api.dashboard())
        if (s.can("GATE_HISTORY_VIEW") && requireBranch()) {
            val recent = api.activity(page = 0, size = 10)
            mutable.value = mutable.value.copy(recent = recent.content)
        }
    }

    private fun loadLookupData() = viewModelScope.launch {
        runCatching {
            val classes = academicSetup.classes(SchoolRequestScope.ACTIVE_BRANCH).mapNotNull { c -> c.id?.let { ClassOption(it, c.name ?: "Class") } }
            val sections = academicSetup.classSections().mapNotNull { s -> s.id?.let { SectionOption(it, s.name ?: "Section", s.classId.orEmpty()) } }
            mutable.value = mutable.value.copy(classes = classes, sections = sections)
        }
    }

    // Scanner ---------------------------------------------------------------
    fun openScanner() {
        openScanner(GateQrContext.MOVEMENT)
    }

    fun openPickupScanner() {
        verifiedPickupSecret = null
        mutable.value = mutable.value.copy(
            verification = null,
            pickupPhotoBytes = null,
            pickupPhotoLoading = false,
            releaseResult = null,
        )
        openScanner(GateQrContext.PICKUP)
    }

    private fun openScanner(context: GateQrContext) {
        scanJob?.cancel()
        scanJob = null
        pendingDismissalToken = null
        scanContext = context
        scanCoordinator.reset()
        mutable.value = mutable.value.copy(
            scannerOpen = true,
            pickupScanMode = context == GateQrContext.PICKUP,
            scanProcessing = false,
            scanResult = null,
            scanError = null,
            dismissalPreview = null,
            dismissalPhotoBytes = null,
            dismissalPhotoLoading = false,
            dismissalConfirmOpen = false,
            notice = null,
            error = null,
        )
    }

    fun closeScanner() {
        scanJob?.cancel()
        scanJob = null
        pendingDismissalToken = null
        scanCoordinator.reset()
        mutable.value = mutable.value.copy(
            scannerOpen = false,
            scanProcessing = false,
            scanResult = null,
            scanError = null,
            dismissalPreview = null,
            dismissalPhotoBytes = null,
            dismissalPhotoLoading = false,
            dismissalConfirmOpen = false,
        )
    }

    fun onQrDetected(raw: String) {
        if (!mutable.value.scannerOpen) return
        consumeScanEvent(scanCoordinator.offerPayload(raw, ScanInputSource.CAMERA, Clock.System.now().toEpochMilliseconds()))
    }

    fun onHidScanEvents(events: List<ScanEvent>) {
        events.forEach(::consumeScanEvent)
    }

    private fun consumeScanEvent(event: ScanEvent) {
        when (event) {
            is ScanEvent.Accepted -> {
                if (!mutable.value.scannerOpen || mutable.value.scanProcessing) {
                    scanCoordinator.fail(event.submissionId)
                    mutable.value = mutable.value.copy(scanError = "Another scan is still being processed. Wait, then scan again.")
                    return
                }
                processAcceptedScan(event.submissionId, event.result.payload)
            }
            ScanEvent.Duplicate -> Unit
            ScanEvent.Backpressure -> mutable.value = mutable.value.copy(scanError = "Wait for the current scan to finish, then retry.")
            is ScanEvent.Rejected -> mutable.value = mutable.value.copy(scanError = "The scan was incomplete or malformed. Resume scanner input and try again.")
        }
    }

    private fun processAcceptedScan(submissionId: Long, raw: String) {
        pendingDismissalToken = null
        mutable.value = mutable.value.copy(
            dismissalPreview = null,
            dismissalPhotoBytes = null,
            dismissalPhotoLoading = false,
            dismissalConfirmOpen = false,
        )
        when (val payload = dispatchGateQr(raw, scanContext)) {
            GateQrPayload.Invalid -> {
                scanCoordinator.fail(submissionId)
                val message = if (scanContext == GateQrContext.PICKUP) {
                    "This is not a pickup credential QR. Scan the collector's pickup QR code."
                } else {
                    "This QR code is not a valid student ID or pickup credential."
                }
                mutable.value = mutable.value.copy(scanError = message)
            }
            is GateQrPayload.PickupCredential -> processPickupQr(submissionId, payload)
            is GateQrPayload.StudentCard -> processStudentCard(submissionId, payload.token)
            is GateQrPayload.LegacyStudentLookup -> processLegacyStudentLookup(submissionId, payload.studentId)
        }
    }

    private fun processPickupQr(submissionId: Long, payload: GateQrPayload.PickupCredential) {
        mutable.value = mutable.value.copy(scanProcessing = true, scanError = null)
        scanJob = viewModelScope.launch {
            try {
                if (!requireBranch()) {
                    scanCoordinator.fail(submissionId)
                    mutable.value = mutable.value.copy(scanProcessing = false)
                    return@launch
                }
                if (!mutable.value.can("PICKUP_VERIFY")) {
                    scanCoordinator.fail(submissionId)
                    mutable.value = mutable.value.copy(
                        scanProcessing = false,
                        scanError = "You don't have permission to verify pickup credentials.",
                    )
                    return@launch
                }

                val verified = api.verifyPickup(PickupVerifyRequest(payload.code, payload.secret))
                verifiedPickupSecret = payload.secret
                mutable.value = mutable.value.copy(
                    verification = verified,
                    pickupPhotoBytes = null,
                    pickupPhotoLoading = !verified.studentProfileId.isNullOrBlank(),
                    scannerOpen = false,
                    scanProcessing = false,
                    scanResult = null,
                    dismissalPreview = null,
                    dismissalPhotoBytes = null,
                    dismissalConfirmOpen = false,
                    scanError = null,
                    adminTab = GateAdminTab.PICKUP,
                    notice = if (verified.status == "VALID") "ALLOWED TO PICKUP" else "NOT ALLOWED TO PICKUP",
                )
                scanCoordinator.complete(submissionId, Clock.System.now().toEpochMilliseconds())
                verified.studentProfileId?.takeIf { it.isNotBlank() }?.let(::loadPickupPhoto)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                scanCoordinator.fail(submissionId)
                mutable.value = mutable.value.copy(
                    scanProcessing = false,
                    scanError = e.message ?: "Could not verify this pickup credential.",
                )
            } finally {
                scanJob = null
            }
        }
    }

    private fun processStudentCard(submissionId: Long, token: String) {
        if (scanContext != GateQrContext.MOVEMENT) {
            scanCoordinator.fail(submissionId)
            mutable.value = mutable.value.copy(scanError = "A student ID QR is not a pickup authorization.")
            return
        }
        val mode = mutable.value.mode
        val permission = if (mode == GateMode.ARRIVING) "GATE_ARRIVAL_RECORD" else "GATE_DEPARTURE_RECORD"
        if (!mutable.value.can(permission)) {
            scanCoordinator.fail(submissionId)
            mutable.value = mutable.value.copy(scanError = "You don't have permission to record ${mode.label.lowercase()}.")
            return
        }
        mutable.value = mutable.value.copy(scanProcessing = true, scanError = null)
        scanJob = viewModelScope.launch {
            try {
                if (!requireBranch()) {
                    scanCoordinator.fail(submissionId)
                    mutable.value = mutable.value.copy(scanProcessing = false)
                    return@launch
                }
                if (mode == GateMode.LEAVING) {
                    previewDismissal(token, canConfirm = true)
                    scanCoordinator.complete(submissionId, Clock.System.now().toEpochMilliseconds())
                    return@launch
                }

                val scanned = api.scanCard(StudentIdCardScanRequest(token))
                val studentId = scanned.studentProfileId?.takeIf { it.isNotBlank() }
                    ?: error("The student card did not resolve to a student.")
                api.recordArrival(GateMovementRequest(studentId, method = "CARD"))
                scanCoordinator.complete(submissionId, Clock.System.now().toEpochMilliseconds())
                mutable.value = mutable.value.copy(
                    scanResult = scanned,
                    scanProcessing = false,
                    notice = "Arrival recorded for ${scanned.fullName}",
                )
                closeScanner()
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                scanCoordinator.fail(submissionId)
                mutable.value = mutable.value.copy(
                    scanProcessing = false,
                    scanError = e.message ?: if (mode == GateMode.LEAVING) {
                        "Could not preview this student dismissal."
                    } else {
                        "Could not verify or record this student arrival."
                    },
                )
            } finally {
                scanJob = null
            }
        }
    }

    private fun processLegacyStudentLookup(submissionId: Long, studentId: String) {
        if (mutable.value.mode != GateMode.LEAVING || !mutable.value.canLeave) {
            scanCoordinator.fail(submissionId)
            mutable.value = mutable.value.copy(
                scanError = "Legacy student QR codes can only look up departure status. Use an active student ID card.",
            )
            return
        }
        mutable.value = mutable.value.copy(scanProcessing = true, scanError = null)
        scanJob = viewModelScope.launch {
            try {
                if (!requireBranch()) {
                    scanCoordinator.fail(submissionId)
                    mutable.value = mutable.value.copy(scanProcessing = false)
                    return@launch
                }
                previewDismissal("GATE:$studentId", canConfirm = false)
                scanCoordinator.complete(submissionId, Clock.System.now().toEpochMilliseconds())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                scanCoordinator.fail(submissionId)
                mutable.value = mutable.value.copy(
                    scanProcessing = false,
                    scanError = e.message ?: "Could not look up this legacy student QR.",
                )
            } finally {
                scanJob = null
            }
        }
    }

    private suspend fun previewDismissal(rawToken: String, canConfirm: Boolean) {
        val response = api.previewDismissal(GateDismissalPreviewRequest(rawToken))
        val preview = if (canConfirm) response else response.copy(
            decision = response.decision.copy(
                allowed = false,
                code = "STUDENT_CARD_REQUIRED",
                explanation = response.decision.explanation
                    ?: "A current active student ID card is required to record departure.",
            ),
        )
        pendingDismissalToken = rawToken.takeIf { canConfirm && preview.decision.allowed }
        val photoBytes = preview.studentProfileId?.takeIf { it.isNotBlank() }?.let {
            try {
                api.dismissalStudentPhoto(it)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
        mutable.value = mutable.value.copy(
            dismissalPreview = preview,
            dismissalPhotoBytes = photoBytes,
            dismissalPhotoLoading = false,
            dismissalConfirmOpen = false,
            scanProcessing = false,
        )
    }

    fun requestDismissalConfirmation() {
        val preview = mutable.value.dismissalPreview ?: return
        if (!preview.decision.allowed || pendingDismissalToken == null || !mutable.value.canLeave) return
        mutable.value = mutable.value.copy(dismissalConfirmOpen = true)
    }

    fun cancelDismissalConfirmation() {
        mutable.value = mutable.value.copy(dismissalConfirmOpen = false)
    }

    fun confirmScannedDeparture() {
        val preview = mutable.value.dismissalPreview ?: return
        val token = pendingDismissalToken ?: return
        if (!preview.decision.allowed || !mutable.value.canLeave || mutable.value.scanProcessing) return
        scanJob = viewModelScope.launch {
            mutable.value = mutable.value.copy(scanProcessing = true, dismissalConfirmOpen = false, scanError = null)
            try {
                api.confirmDismissal(GateDismissalConfirmRequest(token))
                pendingDismissalToken = null
                mutable.value = mutable.value.copy(
                    scannerOpen = false,
                    scanProcessing = false,
                    dismissalPreview = null,
                    dismissalPhotoBytes = null,
                    dismissalPhotoLoading = false,
                    notice = "Departure recorded for ${preview.studentName ?: preview.admissionNumber ?: "student"}",
                )
                scanCoordinator.reset()
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutable.value = mutable.value.copy(scanProcessing = false, scanError = e.message ?: "Could not confirm this dismissal.")
            } finally {
                scanJob = null
            }
        }
    }

    private fun loadPickupPhoto(studentId: String) {
        viewModelScope.launch {
            val bytes = try {
                studentApi.getPhoto(studentId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (mutable.value.verification?.studentProfileId == studentId) {
                mutable.value = mutable.value.copy(pickupPhotoBytes = bytes, pickupPhotoLoading = false)
            }
        }
    }

    // No card ---------------------------------------------------------------
    fun openNoCard() { mutable.value = mutable.value.copy(noCardOpen = true, studentQuery = "", selectedClassId = "", selectedSectionId = "", students = emptyList(), selectedStudent = null, confirmOpen = false, error = null) }
    fun closeNoCard() { mutable.value = mutable.value.copy(noCardOpen = false, confirmOpen = false, selectedStudent = null) }
    fun setStudentQuery(v: String) { mutable.value = mutable.value.copy(studentQuery = v) }
    fun setStudentClass(v: String) { mutable.value = mutable.value.copy(selectedClassId = v, selectedSectionId = "") }
    fun setStudentSection(v: String) { mutable.value = mutable.value.copy(selectedSectionId = v) }

    fun searchStudents() {
        val s = mutable.value
        if (s.studentQuery.isBlank() && s.selectedClassId.isBlank() && s.selectedSectionId.isBlank()) {
            mutable.value = s.copy(error = "Enter a name or choose a class to search."); return
        }
        mutable.value = s.copy(studentsLoading = true, error = null)
        viewModelScope.launch {
            try {
                val result = studentApi.getDirectory(
                    criteria = StudentSearchCriteria(
                        nameOrId = s.studentQuery.ifBlank { null },
                        classId = s.selectedClassId.ifBlank { null },
                        classSectionId = s.selectedSectionId.ifBlank { null },
                    ),
                    page = 0, size = 20, scope = SchoolRequestScope.ACTIVE_BRANCH
                )
                mutable.value = mutable.value.copy(students = result.content, studentsLoading = false)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                mutable.value = mutable.value.copy(studentsLoading = false, error = e.message ?: "Could not search students.")
            }
        }
    }

    fun selectStudent(student: StudentDto) { mutable.value = mutable.value.copy(selectedStudent = student, confirmOpen = true) }
    fun dismissConfirm() { mutable.value = mutable.value.copy(confirmOpen = false, selectedStudent = null) }

    fun confirmNoCard() {
        val student = mutable.value.selectedStudent ?: return
        val id = student.id ?: return
        val mode = mutable.value.mode
        if (mode == GateMode.LEAVING) {
            mutable.value = mutable.value.copy(
                error = "Student self-dismissal requires a valid student ID card preview and server confirmation.",
            )
            return
        }
        viewModelScope.launch {
            mutable.value = mutable.value.copy(busy = true, error = null)
            try {
                if (!requireBranch()) { mutable.value = mutable.value.copy(busy = false); return@launch }
                api.recordArrival(GateMovementRequest(studentProfileId = id.trim(), method = "MANUAL"))
                mutable.value = mutable.value.copy(busy = false, confirmOpen = false, noCardOpen = false, selectedStudent = null,
                    notice = "${mode.label} recorded for ${student.displayName}")
                refresh()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                mutable.value = mutable.value.copy(busy = false, error = e.message ?: "Could not record gate event.")
            }
        }
    }

    // Detail / admin --------------------------------------------------------
    fun openActivity(item: GateActivityDto) {
        mutable.value = mutable.value.copy(
            selectedActivity = item,
            selectedActivityPhotoBytes = null,
            selectedActivityPhotoLoading = !item.studentProfileId.isNullOrBlank()
        )
        val studentId = item.studentProfileId?.takeIf { it.isNotBlank() } ?: return
        val expectedActivityId = item.id
        viewModelScope.launch {
            val bytes = runCatching { api.campusStudentPhoto(studentId) }.getOrNull()
            val cur = mutable.value.selectedActivity
            if (cur?.id == expectedActivityId && cur?.studentProfileId == studentId) {
                mutable.value = mutable.value.copy(
                    selectedActivityPhotoBytes = bytes,
                    selectedActivityPhotoLoading = false
                )
            }
        }
    }
    fun closeActivity() {
        mutable.value = mutable.value.copy(
            selectedActivity = null,
            selectedActivityPhotoBytes = null,
            selectedActivityPhotoLoading = false
        )
    }
    fun openAdmin(tab: GateAdminTab) { mutable.value = mutable.value.copy(adminTab = tab, search = "", page = 0, error = null, notice = null); loadAdmin(); if (tab == GateAdminTab.CARDS) loadCardStudents() }
    fun closeAdmin() { mutable.value = mutable.value.copy(adminTab = null) }

    private fun loadAdmin() = run {
        val s = mutable.value
        when (s.adminTab) {
            GateAdminTab.ACTIVITY -> if (s.can("GATE_HISTORY_VIEW") && requireBranch()) mutable.value = mutable.value.copy(activity = api.activity(search = s.search.ifBlank { null }, eventType = s.eventType.ifBlank { null }, page = s.page))
            GateAdminTab.REPORTS -> if (s.can("GATE_REPORT_VIEW") && requireBranch()) mutable.value = mutable.value.copy(pickupReport = api.pickupReport(search = s.search.ifBlank { null }, page = s.page), reconciliation = api.reconciliation(search = s.search.ifBlank { null }, page = s.page))
            GateAdminTab.SETTINGS -> if (s.can("GATE_SETTINGS_MANAGE") && requireBranch()) {
                val branchId = s.branchId ?: return@run
                mutable.value = mutable.value.copy(settings = api.settings(), dismissalPolicy = api.dismissalPolicy(branchId))
            }
            GateAdminTab.CARDS -> if (s.can("SCHOOL_SETTINGS_VIEW")) mutable.value = mutable.value.copy(cardSettings = api.cardSettings())
            GateAdminTab.PICKUP, null -> Unit
        }
    }

    fun searchAdmin(v: String) { mutable.value = mutable.value.copy(search = v, page = 0); loadAdmin() }
    fun filterEventType(value: String) { mutable.value = mutable.value.copy(eventType = value, page = 0); loadAdmin() }
    fun page(next: Boolean) { mutable.value = mutable.value.copy(page = (mutable.value.page + if (next) 1 else -1).coerceAtLeast(0)); loadAdmin() }

    fun saveSettings(request: GateSettingsUpdateRequest) = run(busy = true) {
        val branchId = mutable.value.branchId ?: return@run
        val settings = api.updateSettings(branchId, request)
        mutable.value = mutable.value.copy(settings = settings, notice = "Gate settings saved")
    }

    fun saveDismissalPolicy(request: GateDismissalPolicyUpdateRequest) = run(busy = true) {
        val branchId = mutable.value.branchId ?: return@run
        mutable.value = mutable.value.copy(
            dismissalPolicy = api.updateDismissalPolicy(branchId, request),
            notice = "Branch dismissal policy saved",
        )
    }

    private fun loadStudentDismissalState(studentId: String) {
        if (!mutable.value.canManageStudentDismissal) return
        mutable.value = mutable.value.copy(studentDismissal = null, studentDismissalLoading = true)
        viewModelScope.launch {
            try {
                val result = api.studentDismissalState(studentId)
                if (mutable.value.cardStudentId == studentId) {
                    mutable.value = mutable.value.copy(studentDismissal = result, studentDismissalLoading = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (mutable.value.cardStudentId == studentId) {
                    mutable.value = mutable.value.copy(studentDismissalLoading = false, error = e.message ?: "Could not load dismissal decisions.")
                }
            }
        }
    }

    fun saveStudentDismissal(
        status: String,
        effectiveStartDate: String?,
        effectiveEndDate: String?,
        windows: List<DismissalTimeWindowRequest>,
        reason: String,
    ) = run(busy = true) {
        val studentId = mutable.value.cardStudentId.trim()
        if (studentId.isBlank()) return@run
        if (reason.isBlank()) {
            mutable.value = mutable.value.copy(error = "Enter a reason for the school decision.")
            return@run
        }
        mutable.value = mutable.value.copy(
            studentDismissal = api.updateStudentDismissal(
                studentId,
                SchoolDismissalUpdateRequest(status, effectiveStartDate, effectiveEndDate, windows, reason.trim()),
            ),
            notice = "Student dismissal decision saved",
        )
    }

    fun suspendStudentDismissal(reason: String, suspendedThrough: String?) = run(busy = true) {
        val studentId = mutable.value.cardStudentId.trim()
        if (studentId.isBlank()) return@run
        if (reason.isBlank()) {
            mutable.value = mutable.value.copy(error = "Enter a reason for the suspension.")
            return@run
        }
        mutable.value = mutable.value.copy(
            studentDismissal = api.suspendStudentDismissal(
                studentId,
                StudentDismissalSuspensionRequest(reason.trim(), suspendedThrough?.ifBlank { null }),
            ),
            notice = "Independent dismissal suspended",
        )
    }

    fun reinstateStudentDismissal(reason: String) = run(busy = true) {
        val studentId = mutable.value.cardStudentId.trim()
        if (studentId.isBlank()) return@run
        if (reason.isBlank()) {
            mutable.value = mutable.value.copy(error = "Enter a reason for reinstatement.")
            return@run
        }
        mutable.value = mutable.value.copy(
            studentDismissal = api.reinstateStudentDismissal(
                studentId,
                StudentDismissalReinstatementRequest(reason.trim()),
            ),
            notice = "Independent dismissal reinstated",
        )
    }

    fun verifyPickup(rawCode: String, rawSecret: String) = run(busy = true) {
        val code = rawCode.trim(); val secret = rawSecret.trim()
        if (code.isBlank() || secret.isBlank()) { mutable.value = mutable.value.copy(error = "Enter the pickup code and its one-time secret."); return@run }
        val result = api.verifyPickup(PickupVerifyRequest(code, secret))
        verifiedPickupSecret = secret
        mutable.value = mutable.value.copy(
            verification = result,
            pickupPhotoBytes = null,
            pickupPhotoLoading = !result.studentProfileId.isNullOrBlank(),
            notice = if (result.status == "VALID") "ALLOWED TO PICKUP" else "NOT ALLOWED TO PICKUP",
        )
        result.studentProfileId?.takeIf { it.isNotBlank() }?.let(::loadPickupPhoto)
    }
    fun releasePickup(secret: String, collectorId: String, collectorName: String, verificationMethod: String) = run(busy = true) {
        val credential = mutable.value.verification ?: return@run
        if (credential.status != "VALID") {
            mutable.value = mutable.value.copy(error = "This pickup credential is not valid for release.")
            return@run
        }
        val id = credential.credentialId ?: return@run
        val verifiedSecret = secret.trim().ifBlank { verifiedPickupSecret.orEmpty() }
        if (verifiedSecret.isBlank()) {
            mutable.value = mutable.value.copy(error = "Verify the pickup QR code again before release.")
            return@run
        }
        val result = api.releasePickup(PickupReleaseRequest(id, verifiedSecret, "PICKUP_QR", collectorId.trim(), collectorName.ifBlank { null }, verificationMethod.ifBlank { null }))
        verifiedPickupSecret = null
        mutable.value = mutable.value.copy(
            releaseResult = result,
            verification = null,
            pickupPhotoBytes = null,
            pickupPhotoLoading = false,
            notice = "Student released",
        )
        refresh()
    }
    fun exceptionalRelease(authorizationId: String, collectorId: String, collectorName: String, verificationMethod: String, reason: String) = run(busy = true) {
        if (!requireBranch()) return@run
        val result = api.exceptionalRelease(PickupExceptionalReleaseRequest(authorizationId.trim(), collectorId.trim(), collectorName.trim(), verificationMethod.trim(), reason.trim()))
        mutable.value = mutable.value.copy(releaseResult = result, notice = "Exceptional release recorded"); refresh()
    }
    fun setCardClass(v: String) { mutable.value = mutable.value.copy(cardClassId = v, cardSectionId = ""); loadCardStudents() }
    fun setCardSection(v: String) { mutable.value = mutable.value.copy(cardSectionId = v); loadCardStudents() }
    fun loadCardStudents() {
        val s = mutable.value
        mutable.value = s.copy(cardStudentsLoading = true, error = null)
        viewModelScope.launch {
            try {
                val result = studentApi.getDirectory(
                    criteria = StudentSearchCriteria(
                        classId = s.cardClassId.ifBlank { mutable.value.cardClassId }.ifBlank { null },
                        classSectionId = s.cardSectionId.ifBlank { mutable.value.cardSectionId }.ifBlank { null },
                    ),
                    page = 0, size = 50, scope = SchoolRequestScope.ACTIVE_BRANCH
                )
                val sorted = result.content.sortedWith(compareBy({ it.lastName?.lowercase().orEmpty() }, { it.firstName?.lowercase().orEmpty() }))
                mutable.value = mutable.value.copy(cardStudents = sorted, cardStudentsLoading = false)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { mutable.value = mutable.value.copy(cardStudentsLoading = false, error = e.message ?: "Could not load students.") }
        }
    }
    fun selectCardStudent(student: StudentDto) {
        val id = student.id ?: return
        mutable.value = mutable.value.copy(
            cardStudentId = id,
            cardSelectedStudentName = student.displayName,
            cardStatus = null,
            issuedCard = null,
            cardPhotoBytes = null,
            cardAssetBytes = emptyMap(),
            studentDismissal = null,
            studentDismissalLoading = false,
        )
        if (mutable.value.hasCardAccess) {
            loadCardStatus()
            loadCardPhoto(id)
        }
        loadStudentDismissalState(id)
    }
    fun selectCardStudentId(id: String) {
        val student = mutable.value.cardStudents.firstOrNull { it.id == id } ?: return
        selectCardStudent(student)
    }
    fun cardStudentChanged(value: String) {
        mutable.value = mutable.value.copy(
            cardStudentId = value,
            cardSelectedStudentName = "",
            cardStatus = null,
            issuedCard = null,
            studentDismissal = null,
            studentDismissalLoading = false,
        )
    }
    fun loadCardStatus() = run { val id = mutable.value.cardStudentId.trim(); if (id.isBlank()) { mutable.value = mutable.value.copy(error = "Select a student first."); return@run }; mutable.value = mutable.value.copy(cardStatus = api.cardStatus(id)) }
    fun issueCard() = run(busy = true) {
        if (!requireBranch()) return@run
        val id = mutable.value.cardStudentId.trim(); if (id.isBlank()) { mutable.value = mutable.value.copy(error = "Select a student first."); return@run }
        val card = api.issueCard(id)
        mutable.value = mutable.value.copy(issuedCard = card, cardStatus = api.cardStatus(id), notice = "ID card issued")
        loadCardAssets(id, card)
        loadCardPhoto(id)
    }
    fun viewCard() = run {
        val id = mutable.value.cardStudentId.trim(); if (id.isBlank()) { mutable.value = mutable.value.copy(error = "Select a student first."); return@run }
        val card = api.viewCard(id)
        mutable.value = mutable.value.copy(issuedCard = card, notice = "Card loaded for reprint")
        loadCardAssets(id, card)
        loadCardPhoto(id)
    }
    fun revokeCard() = run(busy = true) { val id = mutable.value.cardStudentId.trim(); if (id.isBlank()) { mutable.value = mutable.value.copy(error = "Select a student first."); return@run }; api.revokeCard(id); mutable.value = mutable.value.copy(issuedCard = null, cardAssetBytes = emptyMap(), cardStatus = api.cardStatus(id), notice = "ID card revoked") }

    private fun loadCardPhoto(studentId: String) {
        viewModelScope.launch {
            val bytes = studentApi.getPhoto(studentId)
            if (mutable.value.cardStudentId == studentId) {
                mutable.value = mutable.value.copy(cardPhotoBytes = bytes)
            }
        }
    }

    private fun loadCardAssets(studentId: String, card: StudentIdCardIssueDto) {
        viewModelScope.launch {
            val ids = listOfNotNull(card.schoolLogoAssetId, card.teacherSignatureAssetId, card.headTeacherSignatureAssetId, card.schoolStampAssetId).distinct()
            val map = mutableMapOf<String, ByteArray>()
            ids.forEach { assetId ->
                api.getCardAsset(studentId, assetId)?.let { map[assetId] = it }
            }
            if (mutable.value.cardStudentId == studentId) {
                mutable.value = mutable.value.copy(cardAssetBytes = map)
            }
        }
    }
    fun saveCardSettings(request: StudentIdCardConfigRequest) = run(busy = true) { mutable.value = mutable.value.copy(cardSettings = api.saveCardSettings(request), notice = "Card design saved") }
    fun clearNotice() { mutable.value = mutable.value.copy(notice = null, error = null) }

    override fun onCleared() {
        scanJob?.cancel()
        pendingDismissalToken = null
        verifiedPickupSecret = null
        scanCoordinator.dispose()
        super.onCleared()
    }
}
