package com.empuci.schoolmgt.feature.gate.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.feature.gate.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class GateTab(val label: String) {
    DASHBOARD("Dashboard"), ON_CAMPUS("On campus"), ACTIVITY("Activity"),
    REPORTS("Reports"), SETTINGS("Settings"), PICKUP("Scanner & pickup"), CARDS("ID cards")
}

data class GateState(
    val branchId: String? = null,
    val permissions: Set<String> = emptySet(),
    val tab: GateTab = GateTab.DASHBOARD,
    val dashboard: GateDashboardDto? = null,
    val campus: List<GateCampusEntryDto> = emptyList(),
    val activity: GateActivityPageDto = GateActivityPageDto(),
    val lateArrivals: List<GateEventDto> = emptyList(),
    val pickupReport: GatePickupReportPageDto = GatePickupReportPageDto(),
    val reconciliation: GateReconciliationPageDto = GateReconciliationPageDto(),
    val settings: GateSettingsDto? = null,
    val verification: PickupCredentialDto? = null,
    val releaseResult: PickupReleaseDto? = null,
    val cardSettings: StudentIdCardConfigDto? = null,
    val cardStatus: StudentIdCardStatusDto? = null,
    val issuedCard: StudentIdCardIssueDto? = null,
    val scanResult: StudentIdCardScanDto? = null,
    val cardStudentId: String = "",
    val search: String = "",
    val eventType: String = "",
    val page: Int = 0,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val notice: String? = null
) {
    fun can(code: String) = code in permissions
    val hasGateAccess: Boolean get() = permissions.any {
        it in setOf("GATE_DASHBOARD_VIEW", "GATE_CAMPUS_VIEW", "GATE_HISTORY_VIEW", "GATE_REPORT_VIEW",
            "GATE_ARRIVAL_RECORD", "GATE_DEPARTURE_RECORD", "PICKUP_VERIFY", "PICKUP_RELEASE",
            "PICKUP_EXCEPTIONAL_RELEASE", "GATE_SETTINGS_MANAGE")
    }
    val hasCardAccess: Boolean get() = permissions.any {
        it in setOf("SCHOOL_SETTINGS_VIEW", "SCHOOL_SETTINGS_UPDATE", "STUDENT_VIEW", "STUDENT_UPDATE",
            "GATE_ARRIVAL_RECORD", "GATE_DEPARTURE_RECORD")
    }
}

class GateViewModel(
    private val api: GateApi,
    private val sessionManager: SessionManager
) : ViewModel() {
    private val mutable = MutableStateFlow(GateState())
    val state: StateFlow<GateState> = mutable.asStateFlow()
    private var job: Job? = null
    private var generation = 0

    init {
        viewModelScope.launch {
            combine(sessionManager.state, sessionManager.activeBranchId) { st, branch ->
                val session = (st as? SessionState.SignedIn)?.session
                branch to session?.let { PermissionEvaluator.visiblePermissionCodes(it, branch).toSet() }.orEmpty()
            }.distinctUntilChanged().collect { (branch, permissions) ->
                job?.cancel()
                generation++
                val initialTab = when {
                    "GATE_DASHBOARD_VIEW" in permissions || "GATE_HISTORY_VIEW" in permissions -> GateTab.DASHBOARD
                    "GATE_CAMPUS_VIEW" in permissions -> GateTab.ON_CAMPUS
                    "GATE_REPORT_VIEW" in permissions -> GateTab.REPORTS
                    "GATE_SETTINGS_MANAGE" in permissions -> GateTab.SETTINGS
                    "PICKUP_VERIFY" in permissions || "PICKUP_RELEASE" in permissions -> GateTab.PICKUP
                    "SCHOOL_SETTINGS_VIEW" in permissions || "STUDENT_VIEW" in permissions -> GateTab.CARDS
                    else -> GateTab.DASHBOARD
                }
                mutable.value = GateState(branchId = branch, permissions = permissions, tab = initialTab)
                if (permissions.any { it.startsWith("GATE_") || it.startsWith("PICKUP_") ||
                    it in setOf("SCHOOL_SETTINGS_VIEW", "STUDENT_VIEW", "STUDENT_UPDATE") }) refresh()
            }
        }
    }

    private fun run(busy: Boolean = false, task: suspend () -> Unit) {
        if (mutable.value.loading || mutable.value.busy) return
        val token = generation
        mutable.value = mutable.value.copy(loading = !busy, busy = busy, error = null)
        job = viewModelScope.launch {
            try {
                task()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (token == generation) mutable.value = mutable.value.copy(error = e.message ?: "Request failed")
            } finally {
                if (token == generation) mutable.value = mutable.value.copy(loading = false, busy = false)
            }
        }
    }

    private fun requireBranch(): Boolean {
        if (mutable.value.branchId != null) return true
        mutable.value = mutable.value.copy(error = "Select a campus before using the gate.")
        return false
    }

    fun selectTab(tab: GateTab) {
        mutable.value = mutable.value.copy(tab = tab, search = "", page = 0, error = null, notice = null)
        refresh()
    }

    fun refresh() = run {
        val s = mutable.value
        when (s.tab) {
            GateTab.DASHBOARD -> {
                if (s.can("GATE_DASHBOARD_VIEW") && requireBranch()) {
                    mutable.value = mutable.value.copy(dashboard = api.dashboard())
                }
                if (s.can("GATE_HISTORY_VIEW") && requireBranch()) {
                    mutable.value = mutable.value.copy(lateArrivals = api.lateArrivals())
                }
            }
            GateTab.ON_CAMPUS -> if (s.can("GATE_CAMPUS_VIEW") && requireBranch()) {
                mutable.value = mutable.value.copy(campus = api.campus(search = s.search.ifBlank { null }, page = s.page))
            }
            GateTab.ACTIVITY -> if (s.can("GATE_HISTORY_VIEW") && requireBranch()) {
                mutable.value = mutable.value.copy(activity = api.activity(
                    search = s.search.ifBlank { null }, eventType = s.eventType.ifBlank { null }, page = s.page))
            }
            GateTab.REPORTS -> if (s.can("GATE_REPORT_VIEW") && requireBranch()) {
                mutable.value = mutable.value.copy(
                    pickupReport = api.pickupReport(search = s.search.ifBlank { null }, page = s.page),
                    reconciliation = api.reconciliation(search = s.search.ifBlank { null }, page = s.page)
                )
            }
            GateTab.SETTINGS -> if (s.can("GATE_SETTINGS_MANAGE") && requireBranch()) {
                mutable.value = mutable.value.copy(settings = api.settings())
            }
            GateTab.CARDS -> if (s.can("SCHOOL_SETTINGS_VIEW")) {
                mutable.value = mutable.value.copy(cardSettings = api.cardSettings())
            }
            GateTab.PICKUP -> Unit
        }
    }

    fun search(value: String) {
        mutable.value = mutable.value.copy(search = value, page = 0)
        refresh()
    }

    fun filterEventType(value: String) {
        mutable.value = mutable.value.copy(eventType = value, page = 0)
        refresh()
    }

    fun page(next: Boolean) {
        val page = (mutable.value.page + if (next) 1 else -1).coerceAtLeast(0)
        mutable.value = mutable.value.copy(page = page)
        refresh()
    }

    fun recordMovement(studentId: String, arrival: Boolean, method: String) = run(busy = true) {
        if (!requireBranch()) return@run
        val request = GateMovementRequest(studentProfileId = studentId.trim(), method = method)
        if (arrival) api.recordArrival(request) else api.recordDeparture(request)
        mutable.value = mutable.value.copy(notice = if (arrival) "Arrival recorded" else "Departure recorded")
        refresh()
    }

    fun saveSettings(request: GateSettingsUpdateRequest) = run(busy = true) {
        val branchId = mutable.value.branchId ?: return@run
        mutable.value = mutable.value.copy(settings = api.updateSettings(branchId, request), notice = "Gate settings saved")
    }

    fun verifyPickup(rawCode: String, rawSecret: String) = run(busy = true) {
        val code = rawCode.trim()
        val secret = rawSecret.trim()
        if (code.isBlank() || secret.isBlank()) {
            mutable.value = mutable.value.copy(error = "Enter the pickup code and its one-time secret.")
            return@run
        }
        val result = api.verifyPickup(PickupVerifyRequest(code, secret))
        mutable.value = mutable.value.copy(
            verification = result,
            notice = if (result.status == "VALID") "Credential verified — confirm the collector in person" else "Credential status: ${result.status}"
        )
    }

    fun releasePickup(secret: String, collectorId: String, collectorName: String, verificationMethod: String) = run(busy = true) {
        val credential = mutable.value.verification ?: return@run
        val id = credential.credentialId ?: return@run
        val result = api.releasePickup(
            PickupReleaseRequest(
                credentialId = id,
                secret = secret.trim(),
                releaseMethod = "PICKUP_QR",
                collectorId = collectorId.trim(),
                collectorName = collectorName.ifBlank { null },
                collectorVerificationMethod = verificationMethod.ifBlank { null }
            )
        )
        mutable.value = mutable.value.copy(releaseResult = result, verification = null, notice = "Student released")
        refresh()
    }

    fun exceptionalRelease(authorizationId: String, collectorId: String, collectorName: String,
        verificationMethod: String, reason: String) = run(busy = true) {
        if (!requireBranch()) return@run
        val result = api.exceptionalRelease(
            PickupExceptionalReleaseRequest(authorizationId.trim(), collectorId.trim(), collectorName.trim(),
                verificationMethod.trim(), reason.trim())
        )
        mutable.value = mutable.value.copy(releaseResult = result, notice = "Exceptional release recorded")
        refresh()
    }

    fun scanCard(raw: String) = run(busy = true) {
        if (!requireBranch()) return@run
        val value = raw.trim()
        if (value.startsWith("GATE:")) {
            val studentId = value.removePrefix("GATE:").trim()
            api.recordArrival(GateMovementRequest(studentProfileId = studentId, method = "QR"))
            mutable.value = mutable.value.copy(notice = "Arrival recorded from legacy card")
        } else {
            val token = normalizeScannedValue(value)
            if (token.length !in 40..64) {
                mutable.value = mutable.value.copy(error = "Student card token must be 40–64 characters.")
                return@run
            }
            mutable.value = mutable.value.copy(scanResult = api.scanCard(StudentIdCardScanRequest(token)))
        }
        refresh()
    }

    fun cardStudentChanged(value: String) { mutable.value = mutable.value.copy(cardStudentId = value, cardStatus = null, issuedCard = null) }

    fun loadCardStatus() = run {
        val id = mutable.value.cardStudentId.trim()
        if (id.isBlank()) return@run
        mutable.value = mutable.value.copy(cardStatus = api.cardStatus(id))
    }

    fun issueCard() = run(busy = true) {
        if (!requireBranch()) return@run
        val id = mutable.value.cardStudentId.trim()
        if (id.isBlank()) return@run
        mutable.value = mutable.value.copy(issuedCard = api.issueCard(id), cardStatus = api.cardStatus(id), notice = "ID card issued")
    }

    fun viewCard() = run {
        val id = mutable.value.cardStudentId.trim()
        if (id.isBlank()) return@run
        mutable.value = mutable.value.copy(issuedCard = api.viewCard(id), notice = "Card loaded for reprint")
    }

    fun revokeCard() = run(busy = true) {
        val id = mutable.value.cardStudentId.trim()
        if (id.isBlank()) return@run
        api.revokeCard(id)
        mutable.value = mutable.value.copy(issuedCard = null, cardStatus = api.cardStatus(id), notice = "ID card revoked")
    }

    fun saveCardSettings(request: StudentIdCardConfigRequest) = run(busy = true) {
        mutable.value = mutable.value.copy(cardSettings = api.saveCardSettings(request), notice = "Card design saved")
    }

    fun clearNotice() { mutable.value = mutable.value.copy(notice = null, error = null) }

    fun clearPickupResult() { mutable.value = mutable.value.copy(verification = null, releaseResult = null) }
}
