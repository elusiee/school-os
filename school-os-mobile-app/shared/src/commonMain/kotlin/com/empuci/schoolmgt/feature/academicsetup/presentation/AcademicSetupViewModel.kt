package com.empuci.schoolmgt.feature.academicsetup.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.feature.academicsetup.data.*
import com.empuci.schoolmgt.feature.academicsetup.domain.AcademicSetupRepository
import com.empuci.schoolmgt.feature.academics.data.AcademicSessionDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AcademicSetupState(
    val branchId: String? = null,
    val canViewClasses: Boolean = false,
    val canCreateClass: Boolean = false,
    val canUpdateClass: Boolean = false,
    val canDeleteClass: Boolean = false,
    val canViewSections: Boolean = false,
    val canCreateSection: Boolean = false,
    val canUpdateSection: Boolean = false,
    val canDeleteSection: Boolean = false,
    val canViewSubjects: Boolean = false,
    val canCreateSubject: Boolean = false,
    val canUpdateSubject: Boolean = false,
    val canDeleteSubject: Boolean = false,
    val canViewSessions: Boolean = false,
    val canViewStaff: Boolean = false,
    val canManageTeaching: Boolean = false,
    val teachingSectionId: String? = null,
    val sectionAssignments: List<SectionSubjectMappingDto> = emptyList(),
    val staff: List<SchoolStaffDto> = emptyList(),
    val loadingTeaching: Boolean = false,
    val teachingError: String? = null,
    val staffError: String? = null,
    val classes: List<SchoolClassDto> = emptyList(),
    val sections: List<SchoolClassSectionDto> = emptyList(),
    val subjects: List<SchoolSubjectDto> = emptyList(),
    val sessions: List<AcademicSessionDto> = emptyList(),
    val loading: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val message: String? = null
)

class AcademicSetupViewModel(
    private val repository: AcademicSetupRepository,
    private val sessionManager: SessionManager
) : ViewModel() {
    private val _state = MutableStateFlow(AcademicSetupState())
    val state = _state.asStateFlow()
    private var loadJob: Job? = null
    private var changeJob: Job? = null
    private var teachingJob: Job? = null

    init {
        viewModelScope.launch {
            sessionManager.activeBranchId.collect { branchId ->
                loadJob?.cancel()
                changeJob?.cancel()
                teachingJob?.cancel()
                val session = (sessionManager.state.value as? SessionState.SignedIn)?.session
                val visible = session?.let {
                    PermissionEvaluator.visiblePermissionCodes(it, branchId).toSet()
                } ?: emptySet()
                // Classes and subjects are organization catalogs in the supplied DB schema.
                // Do not display mutation controls for branch-only grants on them.
                val organizationPermissions = session?.let {
                    it.user.assignments.filter { assignment ->
                        assignment.scope.type == "ORGANIZATION" &&
                            assignment.scope.organization?.id == it.user.organizationId
                    }.flatMap { assignment -> assignment.permissions }.toSet()
                } ?: emptySet()
                _state.value = AcademicSetupState(
                    branchId = branchId,
                    canViewClasses = "CLASS_VIEW" in visible,
                    canCreateClass = "CLASS_CREATE" in organizationPermissions,
                    canUpdateClass = "CLASS_UPDATE" in organizationPermissions,
                    canDeleteClass = "CLASS_DELETE" in organizationPermissions,
                    canViewSections = "CLASS_SECTION_VIEW" in visible,
                    canCreateSection = branchId != null && "CLASS_SECTION_CREATE" in visible,
                    canUpdateSection = branchId != null && "CLASS_SECTION_UPDATE" in visible,
                    canDeleteSection = branchId != null && "CLASS_SECTION_DELETE" in visible,
                    canViewSubjects = "SUBJECT_VIEW" in visible,
                    canCreateSubject = "SUBJECT_CREATE" in organizationPermissions,
                    canUpdateSubject = "SUBJECT_UPDATE" in organizationPermissions,
                    canDeleteSubject = "SUBJECT_DELETE" in organizationPermissions,
                    canViewSessions = "ACADEMIC_SESSION_VIEW" in visible,
                    canViewStaff = branchId != null && "STAFF_VIEW" in visible,
                    canManageTeaching = branchId != null && (
                        "CURRICULUM_MANAGE" in visible || "CLASS_SECTION_UPDATE" in visible
                    )
                )
                refresh()
            }
        }
    }

    private fun readScope(): SchoolRequestScope =
        if (_state.value.branchId == null) SchoolRequestScope.ORGANIZATION
        else SchoolRequestScope.ACTIVE_BRANCH

    fun clearFeedback() {
        _state.value = _state.value.copy(error = null, message = null)
    }

    fun refresh() {
        loadJob?.cancel()
        val snapshot = _state.value
        val scope = readScope()
        loadJob = viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null)
            val errors = mutableListOf<String>()
            var classes = emptyList<SchoolClassDto>()
            var subjects = emptyList<SchoolSubjectDto>()
            var sections = emptyList<SchoolClassSectionDto>()
            var sessions = emptyList<AcademicSessionDto>()
            suspend fun attempt(label: String, action: suspend () -> Unit) {
                try {
                    action()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    errors += "$label: ${e.message ?: "Request failed"}"
                }
            }
            try {
                if (snapshot.canViewClasses) attempt("Classes") { classes = repository.classes(scope) }
                if (snapshot.canViewSubjects) attempt("Subjects") { subjects = repository.subjects(scope) }
                if (snapshot.canViewSections && snapshot.branchId != null) attempt("Class sections") {
                    sections = repository.classSections()
                }
                if (snapshot.canViewSessions && snapshot.branchId != null) attempt("Academic sessions") {
                    sessions = repository.sessions(scope)
                }
                _state.value = _state.value.copy(
                    classes = classes.sortedWith(compareBy({ it.sequence ?: Int.MAX_VALUE }, { it.name ?: "" })),
                    subjects = subjects.sortedBy { it.name ?: "" },
                    sections = sections.sortedWith(compareBy({ it.className ?: "" }, { it.name ?: "" })),
                    sessions = sessions.sortedByDescending { it.startDate ?: "" },
                    loading = false,
                    error = errors.takeIf { it.isNotEmpty() }?.joinToString("\n")
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                _state.value = _state.value.copy(loading = false)
            }
        }
    }

    private fun mutate(success: String, action: suspend () -> Unit) {
        if (_state.value.busy) return
        changeJob = viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, error = null, message = null)
            try {
                action()
                _state.value = _state.value.copy(message = success)
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = e.message ?: "Unable to save changes")
            } finally {
                _state.value = _state.value.copy(busy = false)
            }
        }
    }

    fun saveClass(id: String?, name: String, category: String, sequence: Int, active: Boolean) {
        val edit = id != null
        if (!(if (edit) _state.value.canUpdateClass else _state.value.canCreateClass)) return
        if (name.isBlank() || category !in setOf("CRECHE", "NURSERY", "PRIMARY", "JUNIOR_SECONDARY", "SENIOR_SECONDARY") || sequence < 1) {
            _state.value = _state.value.copy(error = "Provide a class name, category and positive sequence number.")
            return
        }
        mutate(if (edit) "Class updated" else "Class created") {
            if (id != null) repository.updateClass(id, UpdateClassRequest(name.trim(), sequence, category, active))
            else repository.createClass(CreateClassRequest(name.trim(), sequence, category))
        }
    }

    fun reactivateClass(id: String) {
        if (!_state.value.canUpdateClass) return
        mutate("Class reactivated") { repository.reactivateClass(id) }
    }

    fun reactivateSubject(id: String) {
        if (!_state.value.canUpdateSubject) return
        mutate("Subject reactivated") { repository.reactivateSubject(id) }
    }

    fun reactivateSection(id: String) {
        if (!_state.value.canUpdateSection) return
        mutate("Class section reactivated") { repository.reactivateClassSection(id) }
    }

    fun deleteClass(id: String) {
        if (!_state.value.canDeleteClass) return
        mutate("Class deleted") { repository.deleteClass(id) }
    }

    fun saveSubject(id: String?, name: String, code: String, active: Boolean) {
        val edit = id != null
        if (!(if (edit) _state.value.canUpdateSubject else _state.value.canCreateSubject)) return
        if (name.isBlank() || code.isBlank()) {
            _state.value = _state.value.copy(error = "Subject name and code are required.")
            return
        }
        mutate(if (edit) "Subject updated" else "Subject created") {
            if (id != null) repository.updateSubject(id, UpdateSubjectRequest(name.trim(), code.trim(), active))
            else repository.createSubject(CreateSubjectRequest(name.trim(), code.trim()))
        }
    }

    fun deleteSubject(id: String) {
        if (!_state.value.canDeleteSubject) return
        mutate("Subject deleted") { repository.deleteSubject(id) }
    }

    fun saveSection(
        id: String?, name: String, classId: String, sessionId: String,
        capacity: Int, active: Boolean
    ) {
        val edit = id != null
        if (!(if (edit) _state.value.canUpdateSection else _state.value.canCreateSection)) return
        if (_state.value.branchId == null) {
            _state.value = _state.value.copy(error = "Choose a campus first.")
            return
        }
        if (name.isBlank() || capacity < 1 || (!edit && (classId.isBlank() || sessionId.isBlank()))) {
            _state.value = _state.value.copy(error = "Choose a class and academic session, enter a section name and capacity.")
            return
        }
        mutate(if (edit) "Class section updated" else "Class section created") {
            if (id != null) repository.updateClassSection(id, UpdateClassSectionRequest(name.trim(), capacity, active))
            else repository.createClassSection(CreateClassSectionRequest(classId, sessionId, name.trim(), capacity))
        }
    }

    fun deleteSection(id: String) {
        if (!_state.value.canDeleteSection) return
        mutate("Class section deleted") { repository.deleteClassSection(id) }
    }


/** Display assignments for a single section, and staff names when authorized. */
fun openTeaching(sectionId: String) {
    if (_state.value.branchId == null || !_state.value.canViewSections) return
    teachingJob?.cancel()
    val canReadStaff = _state.value.canViewStaff
    _state.value = _state.value.copy(
        teachingSectionId = sectionId, sectionAssignments = emptyList(), staff = emptyList(),
        loadingTeaching = true, teachingError = null, staffError = null, error = null, message = null
    )
    teachingJob = viewModelScope.launch {
        var assignments = emptyList<SectionSubjectMappingDto>()
        var staff = emptyList<SchoolStaffDto>()
        var mapError: String? = null
        var staffError: String? = null
        try {
            assignments = repository.sectionSubjectAssignments(sectionId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            mapError = e.message ?: "Unable to load section subjects"
        }
        if (canReadStaff) {
            try {
                staff = repository.staffInCampus()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                staffError = e.message ?: "Unable to load campus staff"
            }
        }
        if (_state.value.teachingSectionId == sectionId) {
            _state.value = _state.value.copy(
                sectionAssignments = assignments,
                staff = staff,
                loadingTeaching = false,
                teachingError = mapError,
                staffError = staffError
            )
        }
    }
}

fun closeTeaching() {
    teachingJob?.cancel()
    _state.value = _state.value.copy(
        teachingSectionId = null, sectionAssignments = emptyList(), staff = emptyList(),
        loadingTeaching = false, teachingError = null, staffError = null, error = null, message = null
    )
}

fun assignSectionSubject(sectionId: String, subjectId: String, teacherId: String?) {
    val current = _state.value
    if (!current.canManageTeaching || current.teachingSectionId != sectionId || current.loadingTeaching) return
    if (!current.canViewSubjects || current.subjects.none { it.id == subjectId && it.isActive != false }) {
        _state.value = current.copy(error = "Select an available subject first.")
        return
    }
    if (current.sectionAssignments.any { it.resolvedSubjectId == subjectId }) {
        _state.value = current.copy(error = "That subject is already assigned to this section.")
        return
    }
    if (teacherId != null && current.staff.none { it.id == teacherId }) {
        _state.value = current.copy(error = "Select an available staff member.")
        return
    }
    mutate("Subject added to class section") {
        repository.addSectionSubject(sectionId, subjectId, teacherId)
        openTeaching(sectionId)
    }
}

fun removeSectionSubject(sectionId: String, subjectId: String) {
    val current = _state.value
    if (!current.canManageTeaching || current.teachingSectionId != sectionId || current.loadingTeaching) return
    mutate("Subject removed from class section") {
        repository.removeSectionSubject(sectionId, subjectId)
        openTeaching(sectionId)
    }
}

fun assignClassTeacher(section: SchoolClassSectionDto, teacherId: String) {
    val current = _state.value
    val sectionId = section.id ?: return
    if (!current.canUpdateSection || current.teachingSectionId != sectionId || current.loadingTeaching) return
    if (current.staff.none { it.id == teacherId }) {
        _state.value = current.copy(error = "Select an available staff member.")
        return
    }
    val name = section.name?.takeIf { it.isNotBlank() } ?: run {
        _state.value = current.copy(error = "Section name is unavailable. Refresh first.")
        return
    }
    mutate("Class teacher assigned") {
        repository.assignClassTeacher(
            sectionId,
            AssignClassTeacherRequest(
                name = name,
                capacity = section.capacity ?: 40,
                isActive = section.isActive ?: true,
                classTeacherId = teacherId
            )
        )
        // Keep teaching screen open; update the section listing in the background.
    }
}

}
