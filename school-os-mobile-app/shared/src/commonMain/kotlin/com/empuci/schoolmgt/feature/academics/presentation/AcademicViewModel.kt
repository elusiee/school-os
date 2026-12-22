package com.empuci.schoolmgt.feature.academics.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.feature.academics.data.*
import com.empuci.schoolmgt.feature.academics.domain.AcademicRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Calendar is shared across an organization. Only organization-level grants may mutate it. */
data class AcademicUiState(
    val activeBranchId: String? = null,
    val canViewSessions: Boolean = false,
    val canViewTerms: Boolean = false,
    val canCreateSession: Boolean = false,
    val canActivateSession: Boolean = false,
    val canDeleteSession: Boolean = false,
    val canCreateTerm: Boolean = false,
    val canUpdateTerm: Boolean = false,
    val canDeleteTerm: Boolean = false,
    val sessions: List<AcademicSessionDto> = emptyList(),
    val selectedSessionId: String? = null,
    val terms: List<TermDto> = emptyList(),
    val loadingSessions: Boolean = false,
    val loadingTerms: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val message: String? = null
) {
    val selectedSession: AcademicSessionDto?
        get() = sessions.firstOrNull { it.id == selectedSessionId }
}

class AcademicViewModel(
    private val repository: AcademicRepository,
    private val sessionManager: SessionManager
) : ViewModel() {
    private val _state = MutableStateFlow(AcademicUiState())
    val state = _state.asStateFlow()
    private var sessionsJob: Job? = null
    private var termsJob: Job? = null
    private var mutateJob: Job? = null

    init {
        viewModelScope.launch {
            sessionManager.activeBranchId.collect { branchId ->
                sessionsJob?.cancel()
                termsJob?.cancel()
                mutateJob?.cancel()
                val session = (sessionManager.state.value as? SessionState.SignedIn)?.session
                val visible = if (session != null) {
                    PermissionEvaluator.visiblePermissionCodes(session, branchId).toSet()
                } else emptySet()
                val orgOnly = if (session != null) {
                    session.user.assignments
                        .filter { it.scope.type == "ORGANIZATION" && it.scope.organization?.id == session.user.organizationId }
                        .flatMap { it.permissions }.toSet()
                } else emptySet()
                _state.value = AcademicUiState(
                    activeBranchId = branchId,
                    canViewSessions = "ACADEMIC_SESSION_VIEW" in visible,
                    canViewTerms = "TERM_VIEW" in visible,
                    canCreateSession = "ACADEMIC_SESSION_CREATE" in orgOnly,
                    canActivateSession = "ACADEMIC_SESSION_UPDATE" in orgOnly,
                    canDeleteSession = "ACADEMIC_SESSION_DELETE" in orgOnly,
                    canCreateTerm = "TERM_CREATE" in orgOnly,
                    canUpdateTerm = "TERM_UPDATE" in orgOnly,
                    canDeleteTerm = "TERM_DELETE" in orgOnly
                )
                if (_state.value.canViewSessions) refresh() else {
                    _state.value = _state.value.copy(
                        error = "Academic sessions are not available in this working context."
                    )
                }
            }
        }
    }

    private fun readScope(): SchoolRequestScope = if (_state.value.activeBranchId == null) {
        SchoolRequestScope.ORGANIZATION
    } else SchoolRequestScope.ACTIVE_BRANCH

    fun clearFeedback() {
        _state.value = _state.value.copy(message = null, error = null)
    }

    fun refresh() {
        if (!_state.value.canViewSessions) return
        sessionsJob?.cancel()
        val scope = readScope()
        sessionsJob = viewModelScope.launch {
            _state.value = _state.value.copy(loadingSessions = true, error = null)
            try {
                val data = repository.sessions(scope)
                val old = _state.value.selectedSessionId
                val selected = if (old != null && data.any { it.id == old }) old else null
                _state.value = _state.value.copy(sessions = data, selectedSessionId = selected, loadingSessions = false)
                if (selected != null && _state.value.canViewTerms) loadTerms(selected)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(loadingSessions = false, error = e.message ?: "Unable to load academic sessions")
            }
        }
    }

    fun selectSession(id: String?) {
        termsJob?.cancel()
        _state.value = _state.value.copy(selectedSessionId = id, terms = emptyList(), loadingTerms = false, error = null, message = null)
        if (id != null && _state.value.canViewTerms) loadTerms(id)
    }

    fun loadTerms(id: String) {
        if (!_state.value.canViewTerms || _state.value.selectedSessionId != id) return
        termsJob?.cancel()
        val scope = readScope()
        termsJob = viewModelScope.launch {
            _state.value = _state.value.copy(loadingTerms = true, error = null)
            try {
                val session = repository.session(id, scope)
                val results = repository.terms(id, scope)
                if (_state.value.selectedSessionId == id) {
                    _state.value = _state.value.copy(sessions = _state.value.sessions.map { if (it.id == id) session else it }, terms = results.sortedBy { it.sequence ?: Int.MAX_VALUE }, loadingTerms = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_state.value.selectedSessionId == id) {
                    _state.value = _state.value.copy(loadingTerms = false, error = e.message ?: "Unable to load terms")
                }
            }
        }
    }

    private fun mutate(message: String, block: suspend () -> Unit) {
        if (_state.value.busy) return
        mutateJob = viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, error = null, message = null)
            try {
                block()
                _state.value = _state.value.copy(message = message)
                refresh()
                _state.value.selectedSessionId?.let { if (_state.value.canViewTerms) loadTerms(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = e.message ?: "Could not save changes")
            } finally {
                _state.value = _state.value.copy(busy = false)
            }
        }
    }

    fun createSession(name: String, start: String, end: String) {
        if (!_state.value.canCreateSession) return
        mutate("Academic session created") {
            repository.createSession(CreateAcademicSessionRequest(name.trim(), start.trim(), end.trim()))
        }
    }

    fun activateSession(id: String) {
        if (!_state.value.canActivateSession) return
        mutate("Academic session activated") { repository.activateSession(id) }
    }

    fun updateSession(id: String, name: String, start: String, end: String) {
        if (!_state.value.canActivateSession) return
        val body = kotlinx.serialization.json.buildJsonObject {
            put("name", kotlinx.serialization.json.JsonPrimitive(name.trim()))
            put("startDate", kotlinx.serialization.json.JsonPrimitive(start.trim()))
            put("endDate", kotlinx.serialization.json.JsonPrimitive(end.trim()))
        }
        mutate("Academic session updated") { repository.updateSession(id, body) }
    }

    fun reactivateSession(id: String) {
        if (!_state.value.canActivateSession) return
        mutate("Academic session reactivated") { repository.reactivateSession(id) }
    }

    fun deleteSession(id: String) {
        if (!_state.value.canDeleteSession) return
        mutate("Academic session deleted") {
            repository.deleteSession(id)
            if (_state.value.selectedSessionId == id) {
                _state.value = _state.value.copy(selectedSessionId = null, terms = emptyList())
            }
        }
    }

    fun activateTerm(termId: String) {
        if (!_state.value.canUpdateTerm) return
        mutate("Term activated") { repository.activateTerm(termId) }
    }

    fun restoreTerm(termId: String) {
        if (!_state.value.canUpdateTerm) return
        mutate("Term restored") { repository.restoreTerm(termId) }
    }

    fun createTerm(sessionId: String, name: String, start: String, end: String, sequence: Int) {
        if (!_state.value.canCreateTerm) return
        mutate("Term added") {
            repository.createTerm(sessionId, CreateTermRequest(name.trim(), start.trim(), end.trim(), sequence))
        }
    }

    fun updateTerm(termId: String, name: String, start: String, end: String, sequence: Int) {
        if (!_state.value.canUpdateTerm) return
        val body = kotlinx.serialization.json.buildJsonObject {
            put("name", kotlinx.serialization.json.JsonPrimitive(name.trim()))
            put("startDate", kotlinx.serialization.json.JsonPrimitive(start.trim()))
            put("endDate", kotlinx.serialization.json.JsonPrimitive(end.trim()))
            put("sequence", kotlinx.serialization.json.JsonPrimitive(sequence))
        }
        mutate("Term updated") { repository.updateTerm(termId, body) }
    }

    fun updateTermStatus(termId: String, status: String) {
        if (!_state.value.canUpdateTerm || status !in setOf("ACTIVE", "SOFT_LOCKED", "ARCHIVED")) return
        mutate("Term status updated") { repository.updateTermStatus(termId, status) }
    }

    fun deleteTerm(termId: String) {
        if (!_state.value.canDeleteTerm) return
        mutate("Term deleted") { repository.deleteTerm(termId) }
    }
}
