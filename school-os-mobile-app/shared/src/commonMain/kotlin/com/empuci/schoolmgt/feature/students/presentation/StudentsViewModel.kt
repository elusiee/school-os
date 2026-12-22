package com.empuci.schoolmgt.feature.students.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.network.BranchContextChangedException
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.feature.students.data.model.StudentDto
import com.empuci.schoolmgt.feature.students.data.model.StudentCreateRequest
import com.empuci.schoolmgt.feature.students.data.model.StudentUpdateRequest
import com.empuci.schoolmgt.feature.students.data.model.StudentSectionChoice
import com.empuci.schoolmgt.feature.students.data.model.StudentSessionChoice
import com.empuci.schoolmgt.feature.students.data.model.StudentTermChoice
import com.empuci.schoolmgt.feature.students.data.model.StudentTransferRequest
import com.empuci.schoolmgt.feature.students.data.model.StudentEnrollmentRecord
import com.empuci.schoolmgt.feature.students.domain.StudentRepository
import com.empuci.schoolmgt.feature.students.domain.StudentSearchCriteria
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive

data class StudentsUiState(
    val searchText: String = "",
    val enrollmentStatus: String? = null,
    val activeBranchId: String? = null,
    val canLoadDirectory: Boolean = false,
    val organizationWide: Boolean = false,
    val canEnroll: Boolean = false,
    val canEditStudent: Boolean = false,
    val canTransfer: Boolean = false,
    val bulkBusy: Boolean = false,
    val bulkTemplateLoading: Boolean = false,
    val bulkTemplate: com.empuci.schoolmgt.feature.students.data.model.StudentBulkTemplate? = null,
    val bulkSelectedFileName: String? = null,
    val bulkSelectedFileSize: Int = 0,
    val bulkError: String? = null,
    val bulkSuccess: String? = null,
    val history: List<StudentEnrollmentRecord> = emptyList(),
    val historyLoading: Boolean = false,
    val historyError: String? = null,
    val transferSections: List<StudentSectionChoice> = emptyList(),
    val transferChoicesLoading: Boolean = false,
    val transferChoicesError: String? = null,
    val writeBusy: Boolean = false,
    val writeError: String? = null,
    val writeMessage: String? = null,
    val detailLoading: Boolean = false,
    val detailError: String? = null,
    val detailPhotoBytes: ByteArray? = null,
    val detailPhotoStudentId: String? = null,
    val photoBusy: Boolean = false,
    val photoNotice: String? = null,
    val cardStatus: com.empuci.schoolmgt.feature.gate.data.StudentIdCardStatusDto? = null,
    val issuedCard: com.empuci.schoolmgt.feature.gate.data.StudentIdCardIssueDto? = null,
    val cardPhotoBytes: ByteArray? = null,
    val cardAssetBytes: Map<String, ByteArray> = emptyMap(),
    val cardBusy: Boolean = false,
    val cardNotice: String? = null,
    val cardError: String? = null,
    val createdStudent: StudentDto? = null,
    val choicesLoading: Boolean = false,
    val choicesError: String? = null,
    val sections: List<StudentSectionChoice> = emptyList(),
    val sessions: List<StudentSessionChoice> = emptyList(),
    val terms: List<StudentTermChoice> = emptyList(),
    val selectedSessionId: String? = null,
    val students: List<StudentDto> = emptyList(),
    val page: Int = 0,
    val totalElements: Long = 0,
    val totalPages: Int = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val forbidden: Boolean = false
) {
    val hasMore: Boolean get() = page + 1 < totalPages
}

class StudentsViewModel(
    private val repository: StudentRepository,
    private val settingsStore: com.empuci.schoolmgt.feature.settings.SchoolSettingsStore,
    private val sessionManager: SessionManager,
    private val gateApi: com.empuci.schoolmgt.feature.gate.data.GateApi
) : ViewModel() {
    private val _state = MutableStateFlow(StudentsUiState())
    val state = _state.asStateFlow()
    private var detailJob: Job? = null
    private var requestJob: Job? = null
    private var writeJob: Job? = null
    private var choicesJob: Job? = null
    private var movementJob: Job? = null
    private var bulkJob: Job? = null
    private var bulkFileBytes: ByteArray? = null

    init {
        viewModelScope.launch {
            sessionManager.activeBranchId.collect { branchId ->
                detailJob?.cancel()
                requestJob?.cancel()
                writeJob?.cancel()
                choicesJob?.cancel()
                movementJob?.cancel()
                bulkJob?.cancel()
                bulkFileBytes = null
                val session = (sessionManager.state.value as? SessionState.SignedIn)?.session
                val permitted = session != null && PermissionEvaluator.hasPermissionForMenu(
                    session = session,
                    activeBranchId = branchId,
                    permissionCode = "STUDENT_VIEW"
                )
                val visible = session?.let { PermissionEvaluator.visiblePermissionCodes(it, branchId).toSet() }
                    ?: emptySet()
                val orgWide = branchId == null && permitted
                _state.value = _state.value.copy(
                    activeBranchId = branchId,
                    canLoadDirectory = permitted,
                    organizationWide = orgWide,
                    canEnroll = branchId != null && "STUDENT_CREATE" in visible,
                    canEditStudent = branchId != null && "STUDENT_UPDATE" in visible,
                    canTransfer = branchId != null && "STUDENT_UPDATE" in visible,
                    bulkBusy = false,
                    bulkTemplateLoading = false,
                    bulkTemplate = null,
                    bulkSelectedFileName = null,
                    bulkSelectedFileSize = 0,
                    bulkError = null,
                    bulkSuccess = null,
                    history = emptyList(),
                    historyLoading = false,
                    historyError = null,
                    transferSections = emptyList(),
                    transferChoicesLoading = false,
                    transferChoicesError = null,
                    writeBusy = false,
                    writeError = null,
                    writeMessage = null,
                    createdStudent = null,
                    choicesLoading = false,
                    choicesError = null,
                    sections = emptyList(),
                    sessions = emptyList(),
                    terms = emptyList(),
                    selectedSessionId = null,
                    students = emptyList(),
                    totalElements = 0,
                    totalPages = 0,
                    page = 0,
                    isLoading = false,
                    isLoadingMore = false,
                    forbidden = false,
                    error = when {
                        session == null -> "Please sign in again."
                        permitted -> null
                        branchId == null -> "Select an authorized branch on Home to view students."
                        else -> "You don't have STUDENT_VIEW permission in this branch."
                    }
                )
                if (permitted) load(page = 0)
            }
        }
    }

    fun clearWriteFeedback() {
        _state.value = _state.value.copy(writeError = null, writeMessage = null)
    }

    fun archiveStudent(studentId: String) {
        val snapshot = _state.value
        if (snapshot.activeBranchId == null || snapshot.writeBusy) return
        writeJob?.cancel()
        writeJob = viewModelScope.launch {
            _state.value = _state.value.copy(writeBusy = true, writeError = null, writeMessage = null)
            try {
                repository.archive(studentId)
                _state.value = _state.value.copy(writeBusy = false, writeMessage = "Student archived.")
                refreshStudent(studentId)
                load(page = _state.value.page)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(writeBusy = false, writeError = e.message ?: "Archive failed.")
            }
        }
    }

    fun restoreStudent(studentId: String) {
        val snapshot = _state.value
        if (snapshot.activeBranchId == null || snapshot.writeBusy) return
        writeJob?.cancel()
        writeJob = viewModelScope.launch {
            _state.value = _state.value.copy(writeBusy = true, writeError = null, writeMessage = null)
            try {
                repository.restore(studentId)
                _state.value = _state.value.copy(writeBusy = false, writeMessage = "Student restored.")
                refreshStudent(studentId)
                load(page = _state.value.page)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(writeBusy = false, writeError = e.message ?: "Restore failed.")
            }
        }
    }

    fun loadEnrollmentChoices() {
        val snapshot = _state.value
        if (snapshot.activeBranchId == null || !snapshot.canEnroll) return
        choicesJob?.cancel()
        choicesJob = viewModelScope.launch {
            _state.value = _state.value.copy(choicesLoading = true, choicesError = null, terms = emptyList())
            try {
                val sections = repository.sections().filter { it.id != null && it.isActive != false }
                val sessions = repository.sessions().filter { it.id != null && it.isArchived != true }
                val defaultId = sessions.firstOrNull { it.isCurrent == true }?.id ?: sessions.firstOrNull()?.id
                val terms = if (defaultId != null) repository.terms(defaultId) else emptyList()
                _state.value = _state.value.copy(
                    sections = sections.sortedBy { it.title },
                    sessions = sessions.sortedByDescending { it.name ?: "" },
                    selectedSessionId = defaultId,
                    terms = terms.filter { it.id != null },
                    choicesLoading = false
                )
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(
                    choicesLoading = false,
                    choicesError = "Couldn't load sections or terms: ${e.message ?: "Request failed"}"
                )
            }
        }
    }

    fun chooseSession(id: String) {
        if (_state.value.activeBranchId == null) return
        choicesJob?.cancel()
        choicesJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                selectedSessionId = id, terms = emptyList(), choicesLoading = true, choicesError = null
            )
            try {
                val terms = repository.terms(id)
                _state.value = _state.value.copy(terms = terms.filter { it.id != null }, choicesLoading = false)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(
                    choicesLoading = false, choicesError = "Couldn't load terms: ${e.message ?: "Request failed"}"
                )
            }
        }
    }

    fun enrollStudent(request: StudentCreateRequest) {
        if (!_state.value.canEnroll || _state.value.activeBranchId == null || _state.value.writeBusy) return
        writeJob?.cancel()
        writeJob = viewModelScope.launch {
            _state.value = _state.value.copy(writeBusy = true, writeError = null, writeMessage = null, createdStudent = null)
            try {
                val latestSettings=settingsStore.refresh()
                val number=com.empuci.schoolmgt.feature.settings.admissionForEnrollment(latestSettings.branding,request.admissionNumber.orEmpty())
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val currentSession=(sessionManager.state.value as? SessionState.SignedIn)?.session
                require(currentSession!=null&&currentSession.user.organizationId==latestSettings.id&&PermissionEvaluator.hasPermissionForMenu(currentSession,sessionManager.activeBranchId.value,"STUDENT_CREATE")){"Enrollment permission or school context changed"}
                val newStudent = repository.enroll(request.copy(admissionNumber=number))
                _state.value = _state.value.copy(
                    writeBusy = false, createdStudent = newStudent,
                    writeMessage = "Student enrolled successfully"
                )
                load(page = 0)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(
                    writeBusy = false, writeError = "Enrollment failed: ${e.message ?: "Request failed"}"
                )
            }
        }
    }

    fun updateStudent(id: String, request: StudentUpdateRequest) {
        if (!_state.value.canEditStudent || _state.value.activeBranchId == null || _state.value.writeBusy) return
        writeJob?.cancel()
        writeJob = viewModelScope.launch {
            _state.value = _state.value.copy(writeBusy = true, writeError = null, writeMessage = null)
            try {
                val updated = repository.update(id, request)
                _state.value = _state.value.copy(
                    students = _state.value.students.map { if (it.id == id) updated else it },
                    createdStudent = if (_state.value.createdStudent?.id == id) updated else _state.value.createdStudent,
                    writeBusy = false, writeMessage = "Student profile updated"
                )
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(
                    writeBusy = false, writeError = "Update failed: ${e.message ?: "Request failed"}"
                )
            }
        }
    }

    fun refreshStudent(studentId: String) {
        if (!_state.value.canLoadDirectory) return
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            val keepPhoto = if (_state.value.detailPhotoStudentId == studentId) _state.value.detailPhotoBytes else null
            _state.value = _state.value.copy(detailLoading = true, detailError = null, photoNotice = null, detailPhotoBytes = keepPhoto, detailPhotoStudentId = studentId)
            try {
                val student = repository.getStudent(studentId)
                var photoError: String? = null
                val photo = runCatching { repository.getPhoto(studentId) }
                    .onFailure { if (it is CancellationException) throw it; photoError = it.message }
                    .getOrNull()
                _state.value = _state.value.copy(detailLoading = false,
                    detailPhotoStudentId = studentId,
                    detailPhotoBytes = photo ?: if (_state.value.detailPhotoStudentId == studentId) _state.value.detailPhotoBytes else null,
                    detailError = photoError,
                    students = _state.value.students.map { if (it.id == studentId) student else it },
                    createdStudent = if (_state.value.createdStudent?.id == studentId) student else _state.value.createdStudent)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { _state.value = _state.value.copy(detailLoading = false, detailError = e.message ?: "Could not refresh the student profile.") }
        }
    }

    fun uploadStudentPhoto(studentId: String, fileName: String, bytes: ByteArray) {
        viewModelScope.launch {
            _state.value = _state.value.copy(photoBusy = true, detailError = null, photoNotice = null)
            try {
                repository.uploadPhoto(studentId, fileName, bytes)
                val photo = runCatching { repository.getPhoto(studentId) }.getOrNull() ?: bytes
                _state.value = _state.value.copy(photoBusy = false, detailPhotoStudentId = studentId, detailPhotoBytes = photo, photoNotice = "Profile photo updated.")
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { _state.value = _state.value.copy(photoBusy = false, detailError = e.message ?: "Could not upload photo.") }
        }
    }

    fun removeStudentPhoto(studentId: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(photoBusy = true, detailError = null, photoNotice = null)
            try {
                repository.removePhoto(studentId)
                _state.value = _state.value.copy(photoBusy = false, detailPhotoBytes = null, photoNotice = "Profile photo removed.")
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { _state.value = _state.value.copy(photoBusy = false, detailError = e.message ?: "Could not remove photo.") }
        }
    }

    fun clearMovementData() {
        movementJob?.cancel()
        _state.value = _state.value.copy(
            history = emptyList(), historyLoading = false, historyError = null,
            transferSections = emptyList(), transferChoicesLoading = false,
            transferChoicesError = null, writeError = null, writeMessage = null
        )
    }

    fun openStudentMovement(studentId: String) {
        if (_state.value.activeBranchId == null || !_state.value.canLoadDirectory) return
        clearMovementData()
        movementJob = viewModelScope.launch {
            _state.value = _state.value.copy(historyLoading = true)
            try {
                val history = repository.enrollmentHistory(studentId)
                _state.value = _state.value.copy(historyLoading = false, history = history)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(historyLoading = false,
                    historyError = "Could not load enrollment history: ${e.message ?: "Request failed"}")
            }
        }
        if (_state.value.canTransfer) loadTransferSections()
    }

    fun loadTransferSections() {
        if (!_state.value.canTransfer || _state.value.activeBranchId == null) return
        choicesJob?.cancel()
        choicesJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                transferChoicesLoading = true, transferChoicesError = null
            )
            try {
                val sections = repository.sections()
                    .filter { it.id != null && it.isActive != false }
                    .sortedBy { it.title }
                _state.value = _state.value.copy(
                    transferChoicesLoading = false, transferSections = sections
                )
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(transferChoicesLoading = false,
                    transferChoicesError = "Could not load class sections: ${e.message ?: "Request failed"}")
            }
        }
    }

    fun transferStudent(studentId: String, sectionId: String) {
        val snapshot = _state.value
        if (!snapshot.canTransfer || snapshot.activeBranchId == null || snapshot.writeBusy) return
        if (snapshot.transferSections.none { it.id == sectionId }) {
            _state.value = snapshot.copy(writeError = "Choose an available section from this campus.")
            return
        }
        writeJob?.cancel()
        writeJob = viewModelScope.launch {
            _state.value = _state.value.copy(writeBusy = true, writeError = null, writeMessage = null)
            try {
                val updated = repository.transfer(studentId, StudentTransferRequest(sectionId))
                _state.value = _state.value.copy(
                    writeBusy = false,
                    writeMessage = "Student transferred successfully",
                    students = _state.value.students.map { if (it.id == studentId) updated else it },
                    createdStudent = if (_state.value.createdStudent?.id == studentId) updated else _state.value.createdStudent
                )
                // Fetch the latest enrollment history only after a successful transfer.
                openStudentMovement(studentId)
                _state.value = _state.value.copy(writeMessage = "Student transferred successfully")
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(writeBusy = false,
                    writeError = "Transfer failed: ${e.message ?: "Request failed"}")
            }
        }
    }

    fun clearBulkData() {
        bulkJob?.cancel()
        bulkFileBytes = null
        _state.value = _state.value.copy(
            bulkBusy = false, bulkTemplateLoading = false, bulkTemplate = null,
            bulkSelectedFileName = null, bulkSelectedFileSize = 0,
            bulkError = null, bulkSuccess = null
        )
    }

    fun bulkFileError(message: String) {
        bulkFileBytes = null
        _state.value = _state.value.copy(
            bulkError = message, bulkSelectedFileName = null, bulkSelectedFileSize = 0
        )
    }

    fun setBulkFile(fileName: String, bytes: ByteArray) {
        val safeName = fileName.substringAfterLast('/').substringAfterLast('\\')
        if (bytes.isEmpty() || bytes.size > 8 * 1024 * 1024 ||
            listOf(".xlsx", ".xls", ".csv").none { safeName.lowercase().endsWith(it) }) {
            bulkFileError("Select an Excel/CSV file smaller than 8 MB.")
            return
        }
        bulkFileBytes = bytes
        _state.value = _state.value.copy(
            bulkSelectedFileName = safeName, bulkSelectedFileSize = bytes.size,
            bulkError = null, bulkSuccess = null
        )
    }

    fun downloadBulkTemplate() {
        if (!_state.value.canEnroll || _state.value.activeBranchId == null ||
            _state.value.bulkTemplateLoading) return
        bulkJob?.cancel()
        bulkJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                bulkTemplateLoading = true, bulkTemplate = null, bulkError = null
            )
            try {
                val template = repository.bulkTemplate()
                _state.value = _state.value.copy(
                    bulkTemplateLoading = false, bulkTemplate = template
                )
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(
                    bulkTemplateLoading = false,
                    bulkError = "Could not download template: ${e.message ?: "Request failed"}"
                )
            }
        }
    }

    fun bulkTemplateSaved() {
        _state.value = _state.value.copy(
            bulkTemplate = null, bulkSuccess = "Template saved to your device."
        )
    }

    fun submitBulkEnrollment(sectionId: String, termId: String) {
        val snapshot = _state.value
        val bytes = bulkFileBytes ?: run {
            bulkFileError("Choose a completed template first.")
            return
        }
        if (!snapshot.canEnroll || snapshot.activeBranchId == null || snapshot.bulkBusy) return
        if (snapshot.sections.none { it.id == sectionId } || snapshot.terms.none { it.id == termId }) {
            _state.value = snapshot.copy(bulkError = "Select a class section and term in the selected campus.")
            return
        }
        val name = snapshot.bulkSelectedFileName ?: return
        bulkJob?.cancel()
        bulkJob = viewModelScope.launch {
            _state.value = _state.value.copy(bulkBusy = true, bulkError = null, bulkSuccess = null)
            try {
                val serverMessage = repository.bulkUpload(sectionId, termId, name, bytes)
                bulkFileBytes = null
                _state.value = _state.value.copy(
                    bulkBusy = false, bulkSelectedFileName = null, bulkSelectedFileSize = 0,
                    bulkSuccess = serverMessage.take(600)
                )
                load(page = 0)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _state.value = _state.value.copy(
                    bulkBusy = false, bulkError = "Bulk enrollment failed: ${e.message ?: "Request failed"}"
                )
            }
        }
    }

    fun changeSearch(text: String) {
        _state.value = _state.value.copy(searchText = text)
    }

    fun applySearch() = load(page = 0)

    fun changeEnrollmentStatus(status: String?) {
        _state.value = _state.value.copy(enrollmentStatus = status)
        load(page = 0)
    }

    fun retry() = load(page = 0)

    fun loadNext() {
        val current = _state.value
        if (!current.isLoading && !current.isLoadingMore && current.hasMore && !current.forbidden) {
            load(page = current.page + 1)
        }
    }

    private fun load(page: Int) {
        val snapshot = _state.value
        if (!snapshot.canLoadDirectory) return
        // No branch => ORGANIZATION request; selected branch => ACTIVE_BRANCH request.
        val scope = if (snapshot.activeBranchId == null) {
            SchoolRequestScope.ORGANIZATION
        } else {
            SchoolRequestScope.ACTIVE_BRANCH
        }
        val append = page > 0
        requestJob?.cancel()
        requestJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                isLoading = !append,
                isLoadingMore = append,
                error = null,
                forbidden = false,
                students = if (append) _state.value.students else emptyList()
            )
            try {
                val result = repository.getDirectory(
                    criteria = StudentSearchCriteria(
                        nameOrId = snapshot.searchText.trim().ifBlank { null },
                        enrollmentStatus = snapshot.enrollmentStatus
                    ),
                    page = page,
                    size = 20,
                    scope = scope
                )
                _state.value = _state.value.copy(
                    students = if (append) _state.value.students + result.content else result.content,
                    page = result.number,
                    totalElements = result.totalElements,
                    totalPages = result.totalPages,
                    isLoading = false,
                    isLoadingMore = false,
                    error = null
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: BranchContextChangedException) {
                // Active branch observer will start the correct request.
                _state.value = _state.value.copy(isLoading = false, isLoadingMore = false)
            } catch (e: SchoolApiHttpException) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    isLoadingMore = false,
                    forbidden = e.statusCode == 403,
                    error = if (e.statusCode == 403) "You don't have permission to view these students in this context." else e.message
                )
            } catch (_: Exception) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    isLoadingMore = false,
                    error = "Couldn't load students. Check the connection or API route and retry."
                )
            }
        }
    }

    // Student ID card (same workflow as the Gate module, available from the profile) ----
    fun loadCard(studentId: String) {
        if (!_state.value.canEditStudent) return
        viewModelScope.launch {
            _state.value = _state.value.copy(cardBusy = true, cardError = null, cardNotice = null, issuedCard = null, cardStatus = null, cardAssetBytes = emptyMap())
            try {
                val status = gateApi.cardStatus(studentId)
                val photo = runCatching { repository.getPhoto(studentId) }.getOrNull()
                _state.value = _state.value.copy(cardBusy = false, cardStatus = status, cardPhotoBytes = photo, issuedCard = null)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { _state.value = _state.value.copy(cardBusy = false, cardError = e.message ?: "Could not load the ID card.") }
        }
    }

    fun issueCard(studentId: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(cardBusy = true, cardError = null, cardNotice = null, issuedCard = null)
            try {
                gateApi.issueCard(studentId)
                _state.value = _state.value.copy(cardBusy = false, issuedCard = null,
                    cardStatus = gateApi.cardStatus(studentId), cardNotice = "Student ID card issued. Click View to see it.")
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { _state.value = _state.value.copy(cardBusy = false, cardError = e.message ?: "Could not issue the ID card.") }
        }
    }

    fun viewCard(studentId: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(cardBusy = true, cardError = null)
            try {
                val card = gateApi.viewCard(studentId)
                _state.value = _state.value.copy(cardBusy = false, issuedCard = card, cardNotice = "Card loaded - ready to download or print.")
                loadCardAssets(studentId, card)
                loadCardPhoto(studentId)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { _state.value = _state.value.copy(cardBusy = false, cardError = e.message ?: "Could not load the ID card.") }
        }
    }

    fun revokeCard(studentId: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(cardBusy = true, cardError = null)
            try {
                gateApi.revokeCard(studentId)
                _state.value = _state.value.copy(cardBusy = false, issuedCard = null, cardStatus = gateApi.cardStatus(studentId), cardNotice = "Student ID card revoked.")
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { _state.value = _state.value.copy(cardBusy = false, cardError = e.message ?: "Could not revoke the ID card.") }
        }
    }

    private fun loadCardAssets(studentId: String, card: com.empuci.schoolmgt.feature.gate.data.StudentIdCardIssueDto) {
        viewModelScope.launch {
            val ids = listOfNotNull(card.schoolLogoAssetId, card.teacherSignatureAssetId, card.headTeacherSignatureAssetId, card.schoolStampAssetId).distinct()
            val map = mutableMapOf<String, ByteArray>()
            ids.forEach { id -> gateApi.getCardAsset(studentId, id)?.let { map[id] = it } }
            _state.value = _state.value.copy(cardAssetBytes = map)
        }
    }

    private fun loadCardPhoto(studentId: String) {
        viewModelScope.launch {
            val photo = runCatching { repository.getPhoto(studentId) }.getOrNull()
            _state.value = _state.value.copy(cardPhotoBytes = photo)
        }
    }

    fun clearCardFeedback() { _state.value = _state.value.copy(cardNotice = null, cardError = null) }

}
