package com.empuci.schoolmgt.feature.childsafety.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.feature.childsafety.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlin.random.Random
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray

data class ChildSafetyState(
    val permissions: Set<String> = emptySet(),
    val children: List<ChildSummaryDto> = emptyList(),
    val selectedStudentId: String = "",
    val summary: ParentGateSummaryDto? = null,
    val timeline: List<ParentGateTimelineItemDto> = emptyList(),
    val authorizations: List<ParentGateAuthorizationDto> = emptyList(),
    val pickupPreferences: ParentPickupPreferencesDto? = null,
    val childPhotoBytes: ByteArray? = null,
    val issued: PickupAuthorizationDto? = null,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
    val pickupConflictReason: String? = null,
    val pickupConflictTitle: String = "Restricted to leave by School",
) {
    fun can(code: String) = code in permissions
    val selectedChild: ChildSummaryDto? get() = children.firstOrNull { it.studentProfileId == selectedStudentId }
}

class ChildSafetyViewModel(
    private val api: ChildSafetyApi,
    private val sessionManager: SessionManager
) : ViewModel() {
    private val mutable = MutableStateFlow(ChildSafetyState())
    val state: StateFlow<ChildSafetyState> = mutable.asStateFlow()
    private var job: Job? = null
    private var generation = 0
    private var retryablePreferenceRequest: ParentPickupPreferenceRequest? = null

    init {
        viewModelScope.launch {
            combine(sessionManager.state, sessionManager.activeBranchId) { st, _ ->
                (st as? SessionState.SignedIn)?.session
                    ?.let { PermissionEvaluator.visiblePermissionCodes(it, null).toSet() }.orEmpty()
            }.distinctUntilChanged().collect { permissions ->
                job?.cancel()
                generation++
                mutable.value = ChildSafetyState(permissions = permissions)
                if ("PARENT_PORTAL_VIEW" in permissions) loadChildren()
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

    private fun loadChildren() = run {
        val children = api.children()
        val current = mutable.value.selectedStudentId.takeIf { id -> children.any { it.studentProfileId == id } }
            ?: children.firstOrNull()?.studentProfileId.orEmpty()
        mutable.value = mutable.value.copy(children = children, selectedStudentId = current)
        if (current.isNotBlank()) loadChild(current)
    }

    fun refresh() = run {
        val children = api.children()
        mutable.value = mutable.value.copy(children = children)
        val id = mutable.value.selectedStudentId
        if (id.isNotBlank()) loadChild(id)
    }

    fun selectChild(studentId: String) = run {
        mutable.value = mutable.value.copy(selectedStudentId = studentId, summary = null, timeline = emptyList(),
            authorizations = emptyList(), childPhotoBytes = null, issued = null)
        loadChild(studentId)
    }

    private suspend fun loadChild(studentId: String) {
        val photo = runCatching { api.childPhoto(studentId) }.getOrNull()
        mutable.value = mutable.value.copy(
            summary = api.summary(studentId),
            timeline = api.timeline(studentId),
            authorizations = api.authorizations(studentId),
            pickupPreferences = api.pickupPreferences(),
            childPhotoBytes = photo
        )
    }

    fun authorize(
        authorizationType: String,
        collectorName: String,
        collectorRelationship: String,
        collectorPhone: String,
        validDays: Int
    ) = run(busy = true) {
        val studentId = mutable.value.selectedStudentId
        if (studentId.isBlank()) {
            mutable.value = mutable.value.copy(error = "Select a child first.")
            return@run
        }
        val result = api.authorize(studentId, PickupAuthorizeRequest(
            studentProfileId = studentId,
            authorizationType = authorizationType,
            collectorName = collectorName.ifBlank { null },
            collectorRelationship = collectorRelationship.ifBlank { null },
            collectorPhone = collectorPhone.ifBlank { null },
            validDays = validDays
        ))
        mutable.value = mutable.value.copy(
            issued = result,
            authorizations = api.authorizations(studentId),
            timeline = api.timeline(studentId),
            notice = "Pickup authorized — save the code and QR now"
        )
    }

    fun cancel(authorizationId: String, reason: String? = null) = run(busy = true) {
        api.cancel(authorizationId, reason)
        val studentId = mutable.value.selectedStudentId
        mutable.value = mutable.value.copy(
            authorizations = if (studentId.isBlank()) emptyList() else api.authorizations(studentId),
            notice = "Authorization cancelled"
        )
    }

    fun dismissIssued() { mutable.value = mutable.value.copy(issued = null) }

    fun updatePickupPreference(
        enabled: Boolean,
        allChildren: Boolean,
        weekdays: Set<Int>,
        startTime: String?,
        endTime: String?,
    ) = run(busy = true) {
        mutable.value = mutable.value.copy(pickupConflictReason = null)
        val studentIds = if (allChildren) {
            mutable.value.children.mapNotNull { it.studentProfileId }
        } else {
            listOfNotNull(mutable.value.selectedStudentId.takeIf { it.isNotBlank() })
        }
        if (studentIds.isEmpty()) {
            mutable.value = mutable.value.copy(error = "Select at least one linked child.")
            return@run
        }
        if (enabled && weekdays.isEmpty()) {
            mutable.value = mutable.value.copy(error = "Choose at least one day for the pickup preference.")
            return@run
        }
        val timePattern = Regex("(?:[01]\\d|2[0-3]):[0-5]\\d")
        if (enabled && (
                (startTime == null) != (endTime == null)
                    || startTime != null && (
                    !timePattern.matches(startTime)
                        || !timePattern.matches(endTime.orEmpty())
                        || startTime == endTime
                    )
                )
        ) {
            mutable.value = mutable.value.copy(error = "Choose a valid start and end time.")
            return@run
        }
        val conditions = buildList {
            add(JsonObject(mapOf(
                "type" to JsonPrimitive("WEEKDAY"),
                "values" to buildJsonArray {
                    weekdays.sorted().forEach { add(JsonPrimitive(it)) }
                },
            )))
            if (startTime != null && endTime != null) {
                add(JsonObject(mapOf(
                    "type" to JsonPrimitive("TIME_RANGE"),
                    "start" to JsonPrimitive(startTime),
                    "end" to JsonPrimitive(endTime),
                )))
            }
        }
        val root = if (conditions.size == 1) conditions.single() else JsonObject(mapOf(
            "op" to JsonPrimitive("AND"),
            "children" to buildJsonArray { conditions.forEach { add(it) } },
        ))
        val expression = mapOf(
            "schemaVersion" to JsonPrimitive(2),
            "root" to root,
        )
        val requestWithoutOperationId = ParentPickupPreferenceRequest(
            enabled = enabled,
            studentIds = studentIds,
            reason = if (enabled) "Parent updated pickup preference" else "Parent disabled pickup preference",
            expression = expression,
        )
        val request = retryablePreferenceRequest
            ?.takeIf {
                it.enabled == requestWithoutOperationId.enabled
                    && it.studentIds == requestWithoutOperationId.studentIds
                    && it.reason == requestWithoutOperationId.reason
                    && it.expression == requestWithoutOperationId.expression
            }
            ?: requestWithoutOperationId.copy(operationId = newOperationId())
        retryablePreferenceRequest = request
        try {
            api.updatePickupPreferences(request)
        } catch (e: SchoolApiHttpException) {
            val message = e.message.orEmpty()
            val conflictPrefix = "PICKUP_PREFERENCE_RESTRICTION_CONFLICT:"
            val unavailablePrefix = "PICKUP_POLICY_UNAVAILABLE:"
            if (e.statusCode == 409 && message.contains(conflictPrefix)) {
                mutable.value = mutable.value.copy(
                    pickupConflictTitle = "Restricted to leave by School",
                    pickupConflictReason = message.substringAfter(conflictPrefix).trim(),
                )
                return@run
            }
            if (e.statusCode == 409 && message.contains(unavailablePrefix)) {
                mutable.value = mutable.value.copy(
                    pickupConflictTitle = "Pickup preference not changed",
                    pickupConflictReason = message.substringAfter(unavailablePrefix).trim(),
                )
                return@run
            }
            throw e
        }
        retryablePreferenceRequest = null
        mutable.value = mutable.value.copy(pickupPreferences = api.pickupPreferences())
        mutable.value = mutable.value.copy(
            notice = if (enabled) "Pickup preference enabled" else "Pickup preference disabled",
        )
    }

    fun clearNotice() { mutable.value = mutable.value.copy(notice = null, error = null) }
    fun clearPickupConflict() {
        mutable.value = mutable.value.copy(
            pickupConflictReason = null,
            pickupConflictTitle = "Restricted to leave by School",
        )
    }

    private fun newOperationId(): String {
        val value = Random.nextBytes(16).joinToString("") {
            (it.toInt() and 0xff).toString(16).padStart(2, '0')
        }
        return "${value.substring(0, 8)}-${value.substring(8, 12)}-${value.substring(12, 16)}-${value.substring(16, 20)}-${value.substring(20)}"
    }
}
