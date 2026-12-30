package com.empuci.schoolmgt.feature.childsafety.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.feature.childsafety.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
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
    val childPhotoBytes: ByteArray? = null,
    val issued: PickupAuthorizationDto? = null,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val notice: String? = null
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

    fun updatePickupPreference(enabled: Boolean, allChildren: Boolean) = run(busy = true) {
        val studentIds = if (allChildren) {
            mutable.value.children.mapNotNull { it.studentProfileId }
        } else {
            listOfNotNull(mutable.value.selectedStudentId.takeIf { it.isNotBlank() })
        }
        if (studentIds.isEmpty()) {
            mutable.value = mutable.value.copy(error = "Select at least one linked child.")
            return@run
        }
        val expression = mapOf(
            "schemaVersion" to JsonPrimitive(2),
            "root" to JsonObject(mapOf(
                "type" to JsonPrimitive("WEEKDAY"),
                "values" to buildJsonArray {
                    (1..7).forEach { add(JsonPrimitive(it)) }
                },
            )),
        )
        api.updatePickupPreferences(ParentPickupPreferenceRequest(
            enabled = enabled,
            studentIds = studentIds,
            reason = if (enabled) "Parent enabled pickup preference" else "Parent disabled pickup preference",
            expression = expression,
        ))
        mutable.value = mutable.value.copy(
            notice = if (enabled) "Pickup preference enabled" else "Pickup preference disabled",
        )
    }

    fun clearNotice() { mutable.value = mutable.value.copy(notice = null, error = null) }
}
