package com.empuci.schoolmgt.feature.parents.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.feature.parents.data.*
import com.empuci.schoolmgt.feature.parents.domain.ParentRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ParentUiState(
    val branchId: String? = null,
    val canView: Boolean = false,
    val canManage: Boolean = false,
    val canLink: Boolean = false,
    val canUnlink: Boolean = false,
    val parents: List<ParentChoiceDto> = emptyList(),
    val parentsPage: Int = -1,
    val parentsMore: Boolean = false,
    val parentsLoading: Boolean = false,
    val selectedParentId: String? = null,
    val hasChildren: Boolean? = null,
    val children: List<LinkedChildDto> = emptyList(),
    val childrenLoading: Boolean = false,
    val studentChoices: List<ParentStudentChoiceDto> = emptyList(),
    val studentsPage: Int = -1,
    val studentsMore: Boolean = false,
    val studentSearch: String = "",
    val studentsLoading: Boolean = false,
    val myChildren: List<LinkedChildDto> = emptyList(),
    val myChildrenLoading: Boolean = false,
    val myChildrenError: String? = null,
    val busy: Boolean = false,
    val error: String? = null,
    val message: String? = null
)

class ParentViewModel(
    private val repository: ParentRepository,
    private val sessionManager: SessionManager
) : ViewModel() {
    private val _state = MutableStateFlow(ParentUiState())
    val state = _state.asStateFlow()
    private var parentJob: Job? = null
    private var studentsJob: Job? = null
    private var childrenJob: Job? = null
    private var ownJob: Job? = null
    private var mutationJob: Job? = null

    init {
        viewModelScope.launch {
            sessionManager.activeBranchId.collect { branchId ->
                parentJob?.cancel(); studentsJob?.cancel(); childrenJob?.cancel()
                ownJob?.cancel(); mutationJob?.cancel()
                val session = (sessionManager.state.value as? SessionState.SignedIn)?.session
                val perms = session?.let { PermissionEvaluator.visiblePermissionCodes(it, branchId).toSet() }
                    ?: emptySet()
                val canView = "PARENT_VIEW" in perms
                val canManage = canView && "STUDENT_VIEW" in perms && branchId != null
                _state.value = ParentUiState(
                    branchId = branchId,
                    canView = canView,
                    canManage = canManage,
                    canLink = canManage && ("PARENT_CREATE" in perms || "PARENT_UPDATE" in perms),
                    canUnlink = canManage && ("PARENT_DELETE" in perms || "PARENT_UPDATE" in perms)
                )
                if (canView) loadMyChildren()
                if (canManage) loadParents()
            }
        }
    }

    private fun ownScope() = if (_state.value.branchId == null)
        SchoolRequestScope.ORGANIZATION else SchoolRequestScope.ACTIVE_BRANCH

    fun clearFeedback() { _state.value = _state.value.copy(error = null, message = null) }

    fun loadMyChildren() {
        if (!_state.value.canView) return
        ownJob?.cancel()
        val scope = ownScope()
        ownJob = viewModelScope.launch {
            _state.value = _state.value.copy(myChildrenLoading = true, myChildrenError = null)
            try {
                val results = repository.myChildren(scope)
                _state.value = _state.value.copy(myChildren = results, myChildrenLoading = false)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(myChildrenLoading = false,
                    myChildrenError = "Could not load linked children: ${e.message ?: "Request failed"}")
            }
        }
    }

    fun loadParents(more: Boolean = false) {
        if (!_state.value.canManage || _state.value.parentsLoading) return
        parentJob?.cancel()
        val current = _state.value
        val nextPage = if (more) current.parentsPage + 1 else 0
        parentJob = viewModelScope.launch {
            _state.value = _state.value.copy(parentsLoading = true, error = null)
            try {
                val result = repository.parents(nextPage)
                _state.value = _state.value.copy(
                    parents = (if (more) current.parents else emptyList())
                        .plus(result.records).distinctBy { it.id },
                    parentsPage = nextPage,
                    parentsMore = result.hasMore,
                    parentsLoading = false
                )
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(parentsLoading = false,
                    error = "Could not load parent accounts: ${e.message ?: "Request failed"}")
            }
        }
    }

    fun selectParent(id: String?) {
        childrenJob?.cancel()
        studentsJob?.cancel()
        _state.value = _state.value.copy(
            selectedParentId = id, hasChildren = null,
            children = emptyList(), studentChoices = emptyList(), studentsPage = -1,
            studentsMore = false, studentSearch = "", error = null, message = null
        )
        if (id != null) {
            loadChildren()
            viewModelScope.launch {
                try {
                    val result = repository.hasChildren(id)
                    if (_state.value.selectedParentId == id) _state.value = _state.value.copy(hasChildren = result)
                } catch (e: CancellationException) { throw e } catch (_: Exception) { /* optional hint only */ }
            }
        }
    }

    fun loadChildren() {
        val parentId = _state.value.selectedParentId ?: return
        childrenJob?.cancel()
        childrenJob = viewModelScope.launch {
            _state.value = _state.value.copy(childrenLoading = true, error = null)
            try {
                val records = repository.linkedChildren(parentId)
                if (_state.value.selectedParentId == parentId)
                    _state.value = _state.value.copy(children = records, childrenLoading = false)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(childrenLoading = false,
                    error = "Couldn't load parent links: ${e.message ?: "Request failed"}")
            }
        }
    }

    fun searchStudents(query: String, more: Boolean = false) {
        if (!_state.value.canLink) return
        studentsJob?.cancel()
        val current = _state.value
        val page = if (more) current.studentsPage + 1 else 0
        studentsJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                studentSearch = query, studentsLoading = true, error = null,
                studentChoices = if (more) current.studentChoices else emptyList()
            )
            try {
                val result = repository.students(query, page)
                _state.value = _state.value.copy(
                    studentChoices = (if (more) current.studentChoices else emptyList())
                        .plus(result.records).distinctBy { it.id },
                    studentsPage = page, studentsMore = result.hasMore,
                    studentsLoading = false
                )
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(studentsLoading = false,
                    error = "Couldn't search students: ${e.message ?: "Request failed"}")
            }
        }
    }

    fun link(studentId: String, relationship: String, primary: Boolean, onDone: () -> Unit) {
        val snapshot = _state.value
        val parentId = snapshot.selectedParentId ?: return
        if (!snapshot.canLink || snapshot.busy) return
        if (snapshot.children.any { it.studentProfileId == studentId }) {
            _state.value = snapshot.copy(error = "That student is already linked to this parent.")
            return
        }
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, error = null, message = null)
            try {
                repository.link(ParentStudentMapRequest(parentId, studentId, relationship, primary))
                _state.value = _state.value.copy(busy = false, message = "Child linked successfully")
                onDone(); loadChildren()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(busy = false, error = "Link failed: ${e.message ?: "Request failed"}")
            }
        }
    }

    fun unlink(childId: String) {
        val snapshot = _state.value
        val parentId = snapshot.selectedParentId ?: return
        if (!snapshot.canUnlink || snapshot.busy) return
        mutationJob?.cancel()
        mutationJob = viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, error = null, message = null)
            try {
                repository.unlink(parentId, childId)
                _state.value = _state.value.copy(busy = false, message = "Parent-child link removed")
                loadChildren()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(busy = false, error = "Unlink failed: ${e.message ?: "Request failed"}")
            }
        }
    }
}
