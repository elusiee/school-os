package com.empuci.schoolmgt.feature.assessment.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.feature.academics.data.AcademicSessionDto
import com.empuci.schoolmgt.feature.academics.data.TermDto
import com.empuci.schoolmgt.feature.academicsetup.data.SchoolClassDto
import com.empuci.schoolmgt.feature.academicsetup.data.SchoolSubjectDto
import com.empuci.schoolmgt.feature.academicsetup.data.SchoolClassSectionDto
import com.empuci.schoolmgt.feature.students.data.model.StudentDto
import com.empuci.schoolmgt.feature.assessment.data.ExactScore
import com.empuci.schoolmgt.feature.assessment.data.SubjectAssessments
import com.empuci.schoolmgt.feature.assessment.data.SubjectSavedScore
import com.empuci.schoolmgt.feature.assessment.data.SubjectScoreItem
import com.empuci.schoolmgt.feature.assessment.data.StudentSubjectScores
import com.empuci.schoolmgt.feature.assessment.data.AssessmentRule
import com.empuci.schoolmgt.feature.assessment.data.AssessmentSetupRequest
import com.empuci.schoolmgt.feature.assessment.data.ScoreCreateRequest
import com.empuci.schoolmgt.feature.assessment.data.GradingTemplate
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import com.empuci.schoolmgt.feature.assessment.domain.ConfigScope
import com.empuci.schoolmgt.feature.assessment.domain.formatHundredths
import com.empuci.schoolmgt.feature.assessment.domain.AssessmentRepository
import com.empuci.schoolmgt.feature.assessment.domain.EditableAssessment
import com.empuci.schoolmgt.feature.assessment.domain.validateAssessmentItems
import com.empuci.schoolmgt.feature.assessment.domain.parseHundredths
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AssessmentState(
    val config: ConfigWorkspaceState = ConfigWorkspaceState(),
    val branchId: String? = null,
    val canView: Boolean = false,
    val canManage: Boolean = false,
    val permissions: Set<String> = emptySet(),
    val sessions: List<AcademicSessionDto> = emptyList(),
    val terms: List<TermDto> = emptyList(),
    val classes: List<SchoolClassDto> = emptyList(),
    val subjects: List<SchoolSubjectDto> = emptyList(),
    val rules: List<AssessmentRule> = emptyList(),
    val currentSessionId: String? = null,
    val selectedTermId: String? = null,
    val selectedClassId: String? = null,
    val selectedSubjectId: String? = null,
    val page: Int = 0,
    val hasMore: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val success: String? = null,
    val uncertainSave: Boolean = false
)

/** A saved score stays a draft until explicitly submitted. No score POST is auto-retried. */
data class SavedStudentScore(val scoreId: String, val earned: String, val submitted: Boolean)

data class ScoreEntryState(
    val sections: List<SchoolClassSectionDto> = emptyList(),
    val selectedSectionId: String? = null,
    val selectedRuleId: String? = null,
    val students: List<StudentDto> = emptyList(),
    val saved: Map<String, SavedStudentScore> = emptyMap(),
    val loading: Boolean = false,
    val busyStudentId: String? = null,
    val error: String? = null,
    val notice: String? = null,
    val unconfirmedStudentIds: Set<String> = emptySet(),
    val duplicateStudentIds: Set<String> = emptySet(),
    val checkingServerScores: Boolean = false
)

/** Bulk Excel grading is intentionally ONLINE ONLY. No automated replay of an upsert. */
data class BulkGradeState(
    val sections: List<SchoolClassSectionDto> = emptyList(),
    val sectionId: String? = null,
    val ruleId: String? = null,
    val template: GradingTemplate? = null,
    val fileName: String? = null,
    val fileBytes: ByteArray? = null,
    val busy: Boolean = false,
    val error: String? = null,
    val result: String? = null,
    val uncertain: Boolean = false
)

/** The subject grid reads the server before it allows any new write. Edits survive a rejected batch. */
data class SubjectGradeState(
    val sections: List<SchoolClassSectionDto> = emptyList(),
    val sectionId: String? = null,
    val subjectId: String? = null,
    val termId: String? = null,
    val students: List<StudentDto> = emptyList(),
    val eligible: SubjectAssessments? = null,
    val saved: Map<String, SubjectSavedScore> = emptyMap(),
    val edits: Map<String, String> = emptyMap(),
    val loading: Boolean = false,
    val saving: Boolean = false,
    val verified: Boolean = false,
    val uncertain: Boolean = false,
    val error: String? = null,
    val notice: String? = null
)

private fun markKey(studentId: String, assessmentId: String): String = "$studentId|$assessmentId"

class AssessmentViewModel(
    private val repository: AssessmentRepository,
    private val sessionManager: SessionManager
) : ViewModel() {

    private val _subjectExcel = MutableStateFlow(SubjectExcelState())
    val subjectExcelState = _subjectExcel.asStateFlow()
    private var excelJob: Job? = null

    fun subjectExcelError(message: String) {
        _subjectExcel.value = _subjectExcel.value.copy(error = message)
    }
    fun chooseSubjectWorkbook(name: String, bytes: ByteArray) {
        if (_subjectExcel.value.busy) return
        try {
            com.empuci.schoolmgt.feature.assessment.data.validateSubjectWorkbook(name, bytes)
            _subjectExcel.value = _subjectExcel.value.copy(fileName = name, bytes = bytes, error = null, report = null)
        } catch (e: IllegalArgumentException) { subjectExcelError(e.message.orEmpty()) }
    }
    private fun excelSelection(): Triple<String, String, String>? {
        val s = _subjectGrade.value
        if (_subjectExcel.value.busy || s.loading || s.saving) return null
        if ("SCORE_UPLOAD" !in _state.value.permissions) {
            subjectExcelError("You do not have permission to do this."); return null
        }
        if (!s.verified || s.eligible?.termActive != true || s.eligible.assessments.isEmpty()) {
            subjectExcelError("Select an active term with confirmed assessments and reload server scores."); return null
        }
        return Triple(s.sectionId ?: return null, s.subjectId ?: return null, s.termId ?: return null)
    }
    fun downloadSubjectWorkbook() {
        val (section, subject, term) = excelSelection() ?: return
        _subjectExcel.value = _subjectExcel.value.copy(busy = true, error = null)
        excelJob = viewModelScope.launch {
            try {
                val template = repository.subjectTemplate(section, subject, term)
                _subjectExcel.value = _subjectExcel.value.copy(busy = false, template = template)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { _subjectExcel.value = _subjectExcel.value.copy(busy = false, error = e.message ?: "Download failed.") }
        }
    }
    fun uploadSubjectWorkbook() {
        val (section, subject, term) = excelSelection() ?: return
        val current = _subjectExcel.value
        if (current.uncertain) { subjectExcelError("Review server scores before uploading again."); return }
        if (_subjectGrade.value.edits.isNotEmpty()) {
            subjectExcelError("Save your markbook drafts before uploading a spreadsheet."); return
        }
        val bytes = current.bytes ?: return
        val name = current.fileName ?: return
        _subjectExcel.value = current.copy(busy = true, uploading = true, sent = 0, total = null, error = null, report = null)
        excelJob = viewModelScope.launch {
            try {
                val report = repository.uploadSubjectSheet(section, subject, term, name, bytes) { sent, total ->
                    _subjectExcel.value = _subjectExcel.value.copy(sent = sent, total = total)
                }
                _subjectExcel.value = _subjectExcel.value.copy(busy = false, uploading = false,
                    report = report, bytes = null, fileName = null)
                refreshSubjectGrade()
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                val ambiguous = e !is SchoolApiHttpException || e.statusCode >= 500
                _subjectExcel.value = _subjectExcel.value.copy(busy = false, uploading = false,
                    error = e.message ?: "Upload failed.", uncertain = ambiguous)
                if (ambiguous) _subjectGrade.value = _subjectGrade.value.copy(verified = false, uncertain = true)
            }
        }
    }
    fun reviewSubjectWorkbookScores() {
        if (_subjectExcel.value.busy) return
        // Review never retries an upload; compare recovered marks before selecting a file again.
        _subjectExcel.value = _subjectExcel.value.copy(uncertain = false, bytes = null, fileName = null)
        refreshSubjectGrade()
    }

    private val _state = MutableStateFlow(AssessmentState())
    val state = _state.asStateFlow()
    private val _scoreState = MutableStateFlow(ScoreEntryState())
    val scoreState = _scoreState.asStateFlow()
    private val _bulk = MutableStateFlow(BulkGradeState())
    val bulkState = _bulk.asStateFlow()
    private val _subjectGrade = MutableStateFlow(SubjectGradeState())
    val subjectGradeState = _subjectGrade.asStateFlow()
    private var subjectJob: Job? = null
    private var subjectWriteJob: Job? = null
    private var bulkJob: Job? = null
    private var scoreJob: Job? = null
    private var existingScoresJob: Job? = null
    private var loadJob: Job? = null
    private var saveJob: Job? = null
    private var termJob: Job? = null
    private val visibleScope: SchoolRequestScope
        get() = if (_state.value.branchId == null) SchoolRequestScope.ORGANIZATION
                else SchoolRequestScope.ACTIVE_BRANCH

    init {
        viewModelScope.launch {
            sessionManager.activeBranchId.collect { branchId ->
                loadJob?.cancel()
                saveJob?.cancel()
                termJob?.cancel()
                scoreJob?.cancel()
                existingScoresJob?.cancel()
                subjectJob?.cancel()
                subjectWriteJob?.cancel()
                excelJob?.cancel()
                _subjectExcel.value = SubjectExcelState()
                _subjectGrade.value = SubjectGradeState()
                bulkJob?.cancel()
                _bulk.value = BulkGradeState()
                _scoreState.value = ScoreEntryState()
                val session = (sessionManager.state.value as? SessionState.SignedIn)?.session
                val permitted = session?.let {
                    PermissionEvaluator.visiblePermissionCodes(it, branchId).toSet()
                }.orEmpty()
                _state.value = AssessmentState(
                    branchId = branchId,
                    canView = "ASSESSMENT_VIEW" in permitted,
                    canManage = branchId != null && "ASSESSMENT_CONFIG_MANAGE" in permitted,
                    permissions = permitted
                )
                refresh()
            }
        }
    }

    private val subjectGridRequiredPermissions = listOf(
        "SCORE_VIEW", "ACADEMIC_SESSION_VIEW", "TERM_VIEW",
        "CLASS_SECTION_VIEW", "STUDENT_VIEW", "SUBJECT_VIEW"
    )

    /** Show the new workflow to score-capable users even when a supporting read permission is missing. */
    fun canShowSubjectGrid(): Boolean {
        val permissions = _state.value.permissions
        return _state.value.branchId != null && permissions.any {
            it in setOf("SCORE_VIEW", "SCORE_CREATE", "SCORE_UPDATE", "SCORE_UPLOAD", "SCORE_SUBMIT")
        }
    }

    fun missingSubjectGridPermissions(): List<String> =
        subjectGridRequiredPermissions.filterNot { it in _state.value.permissions }

    fun subjectGridAccessMessage(): String {
        if (_state.value.branchId == null) {
            return "No active campus context is available for this account. Reopen the app or ask an administrator to review the branch assignment."
        }
        val missing = missingSubjectGridPermissions()
        return if (missing.isEmpty()) "Subject markbook is ready."
        else "To load the subject markbook, this role also needs: ${missing.joinToString(", ")}."
    }

    fun canOpenSubjectGrid(): Boolean =
        _state.value.branchId != null && missingSubjectGridPermissions().isEmpty()

    private fun localDraftIdentity(): Pair<String, String>? {
        val session = (sessionManager.state.value as? SessionState.SignedIn)?.session ?: return null
        val branch = _state.value.branchId ?: return null
        return "${session.schoolSlug}.${session.user.id}" to branch
    }

    private fun localEdits(sectionId: String?, subjectId: String?, termId: String?): Map<String, String> {
        if (sectionId == null || subjectId == null || termId == null) return emptyMap()
        val identity = localDraftIdentity() ?: return emptyMap()
        return SubjectDraftPersistence.loadEdits(
            identity.first, identity.second, sectionId, subjectId, termId
        )
    }

    private fun persistLocalEdits(snapshot: SubjectGradeState): Boolean {
        val section = snapshot.sectionId ?: return true
        val subject = snapshot.subjectId ?: return true
        val term = snapshot.termId ?: return true
        val identity = localDraftIdentity() ?: return false
        return SubjectDraftPersistence.saveEdits(
            identity.first, identity.second, section, subject, term, snapshot.edits
        )
    }

    private fun rememberSubjectSelection(snapshot: SubjectGradeState): Boolean {
        val identity = localDraftIdentity() ?: return false
        return SubjectDraftPersistence.saveSelection(
            identity.first, identity.second, snapshot.sectionId, snapshot.subjectId, snapshot.termId
        )
    }

    fun openSubjectGrid() {
        if (_subjectExcel.value.busy) return
        _subjectExcel.value = SubjectExcelState()
        if (!canOpenSubjectGrid()) {
            _subjectGrade.value = SubjectGradeState(error = subjectGridAccessMessage())
            return
        }
        subjectJob?.cancel()
        val branch = _state.value.branchId
        val initial = _state.value
        val identity = localDraftIdentity()
        subjectJob = viewModelScope.launch {
            _subjectGrade.value = SubjectGradeState(loading = true,
                termId = initial.terms.firstOrNull { it.status == "ACTIVE" }?.id)
            try {
                val sections = repository.sections().filter { it.id != null && it.isActive != false }
                    .sortedWith(compareBy({ it.className.orEmpty() }, { it.name.orEmpty() }))
                if (_state.value.branchId != branch) return@launch
                val last = identity?.let { SubjectDraftPersistence.loadSelection(it.first, it.second) }
                val sectionId = last?.sectionId?.takeIf { id -> sections.any { it.id == id } }
                val subjectId = last?.subjectId?.takeIf { id -> initial.subjects.any { it.id == id } }
                val termId = last?.termId?.takeIf { id -> initial.terms.any { it.id == id } }
                    ?: initial.terms.firstOrNull { it.status == "ACTIVE" }?.id
                val restoredEdits = localEdits(sectionId, subjectId, termId)
                _subjectGrade.value = SubjectGradeState(
                    sections = sections,
                    sectionId = sectionId,
                    subjectId = subjectId,
                    termId = termId,
                    edits = restoredEdits,
                    loading = sectionId != null
                )
                if (sectionId != null) {
                    val students = repository.students(sectionId)
                    if (_state.value.branchId != branch || _subjectGrade.value.sectionId != sectionId) return@launch
                    _subjectGrade.value = _subjectGrade.value.copy(students = students, loading = false)
                    if (subjectId != null && termId != null) refreshSubjectGrade()
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (_state.value.branchId == branch) _subjectGrade.value = _subjectGrade.value.copy(
                    loading = false, error = e.message ?: "Could not load the campus sections")
            }
        }
    }

    fun chooseSubjectGradeSection(id: String) {
        if (_subjectExcel.value.busy) return
        _subjectExcel.value = SubjectExcelState()
        if (_subjectGrade.value.saving || _subjectGrade.value.sections.none { it.id == id }) return
        subjectJob?.cancel()
        val branch = _state.value.branchId
        val current = _subjectGrade.value
        val restoredEdits = localEdits(id, current.subjectId, current.termId)
        val next = current.copy(sectionId = id, students = emptyList(), eligible = null,
            saved = emptyMap(), edits = restoredEdits, verified = false, uncertain = false,
            error = null, notice = null, loading = true)
        _subjectGrade.value = next
        rememberSubjectSelection(next)
        subjectJob = viewModelScope.launch {
            try {
                val students = repository.students(id)
                if (_state.value.branchId == branch && _subjectGrade.value.sectionId == id) {
                    _subjectGrade.value = _subjectGrade.value.copy(students = students, loading = false)
                    if (_subjectGrade.value.subjectId != null && _subjectGrade.value.termId != null) refreshSubjectGrade()
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (_state.value.branchId == branch && _subjectGrade.value.sectionId == id)
                    _subjectGrade.value = _subjectGrade.value.copy(loading = false,
                        error = e.message ?: "Could not load students")
            }
        }
    }

    fun chooseSubjectGradeSubject(id: String) {
        if (_subjectExcel.value.busy) return
        _subjectExcel.value = SubjectExcelState()
        if (_subjectGrade.value.saving || _state.value.subjects.none { it.id == id }) return
        val current = _subjectGrade.value
        val next = current.copy(subjectId = id, eligible = null, saved = emptyMap(),
            edits = localEdits(current.sectionId, id, current.termId), verified = false,
            uncertain = false, error = null, notice = null)
        _subjectGrade.value = next
        rememberSubjectSelection(next)
        refreshSubjectGrade()
    }

    fun chooseSubjectGradeTerm(id: String) {
        if (_subjectExcel.value.busy) return
        _subjectExcel.value = SubjectExcelState()
        if (_subjectGrade.value.saving || _state.value.terms.none { it.id == id }) return
        val current = _subjectGrade.value
        val next = current.copy(termId = id, eligible = null, saved = emptyMap(),
            edits = localEdits(current.sectionId, current.subjectId, id), verified = false,
            uncertain = false, error = null, notice = null)
        _subjectGrade.value = next
        rememberSubjectSelection(next)
        refreshSubjectGrade()
    }

    /** Corrects one saved score (PUT /grading/scores/override). A reason is mandatory and recorded by the server. */
    fun correctSavedScore(studentId: String, assessmentId: String, newScore: String, reason: String, remark: String?) {
        val current = _subjectGrade.value
        if (current.saving || current.loading) return
        subjectJob?.cancel()
        _subjectGrade.value = current.copy(saving = true, error = null, notice = null)
        subjectJob = viewModelScope.launch {
            try {
                repository.overrideScore(studentId, assessmentId, newScore, reason, remark)
                _subjectGrade.value = _subjectGrade.value.copy(saving = false)
                refreshSubjectGrade()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _subjectGrade.value = _subjectGrade.value.copy(saving = false, error = e.message ?: "Could not correct the score")
            }
        }
    }

    /** Deletes one saved score (DELETE /grading/scores/{id}); the server decides which scores may be removed. */
    fun deleteSavedScore(scoreId: String) {
        val current = _subjectGrade.value
        if (current.saving || current.loading) return
        subjectJob?.cancel()
        _subjectGrade.value = current.copy(saving = true, error = null, notice = null)
        subjectJob = viewModelScope.launch {
            try {
                repository.deleteScore(scoreId)
                _subjectGrade.value = _subjectGrade.value.copy(saving = false)
                refreshSubjectGrade()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                _subjectGrade.value = _subjectGrade.value.copy(saving = false, error = e.message ?: "Could not delete the score")
            }
        }
    }

    /** Read-only verification. Never overwrite a cell the teacher has edited. */
    fun refreshSubjectGrade() {
        if (_subjectExcel.value.busy) return
        val selection = _subjectGrade.value
        val section = selection.sectionId ?: return
        val subject = selection.subjectId ?: return
        val term = selection.termId ?: return
        val branch = _state.value.branchId ?: return
        if (selection.saving) return
        subjectJob?.cancel()
        subjectJob = viewModelScope.launch {
            _subjectGrade.value = _subjectGrade.value.copy(loading = true,
                verified = false, error = null, notice = null)
            try {
                val eligible = repository.subjectAssessments(section, subject, term)
                val records = repository.subjectScores(section, subject, term)
                val stillSelected = _state.value.branchId == branch &&
                    _subjectGrade.value.sectionId == section &&
                    _subjectGrade.value.subjectId == subject && _subjectGrade.value.termId == term
                if (stillSelected) {
                    val roster = _subjectGrade.value.students.mapNotNull { it.id }.toSet()
                    val columns = eligible.assessments.map { it.id }.toSet()
                    val visible = records.filter { it.studentProfileId in roster &&
                        it.assessmentConfigId in columns && it.classSectionId == section }
                    _subjectGrade.value = _subjectGrade.value.copy(
                        eligible = eligible,
                        saved = visible.associateBy { markKey(it.studentProfileId, it.assessmentConfigId) },
                        loading = false, verified = true, uncertain = false,
                        notice = "Server scores checked. Saved drafts are editable until submitted.")
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (_state.value.branchId == branch) {
                    _subjectGrade.value = _subjectGrade.value.copy(loading = false,
                        verified = false, error = e.message ?: "Could not verify saved scores")
                }
            }
        }
    }

    fun changeSubjectMark(studentId: String, assessmentId: String, value: String) {
        if (_subjectExcel.value.busy) return
        val s = _subjectGrade.value
        if (s.saving || !s.verified || s.eligible?.termActive != true ||
            "SCORE_CREATE" !in _state.value.permissions) return
        if (s.students.none { it.id == studentId } ||
            s.eligible.assessments.none { it.id == assessmentId }) return
        val key = markKey(studentId, assessmentId)
        if (s.saved[key]?.submitted == true) return
        // A blank cell means "skip", never "delete". Revert to the server draft if one exists.
        val updatedEdits = if (value.isBlank()) s.edits - key else s.edits + (key to value)
        val updated = s.copy(edits = updatedEdits, error = null, notice = null)
        _subjectGrade.value = updated
        rememberSubjectSelection(updated)
        if (!persistLocalEdits(updated)) {
            _subjectGrade.value = updated.copy(
                notice = "Device autosave failed. Save drafts to the server before leaving this screen."
            )
        }
    }

    private fun validateSubjectRows(studentId: String? = null): List<StudentSubjectScores>? {
        val s = _subjectGrade.value
        val columns = s.eligible?.assessments.orEmpty()
        val students = s.students.mapNotNull { it.id }
            .filter { studentId == null || it == studentId }
        val result = mutableListOf<StudentSubjectScores>()
        for (sid in students) {
            val items = mutableListOf<SubjectScoreItem>()
            for (column in columns) {
                val key = markKey(sid, column.id)
                val input = s.edits[key]?.trim() ?: continue
                if (input.isEmpty()) continue // empty = skip, never clear a saved mark
                if (s.saved[key]?.submitted == true) {
                    _subjectGrade.value = s.copy(error = "Submitted marks cannot be changed.")
                    return null
                }
                val amount = ExactScore.parse(input)
                val maximum = ExactScore.parse(column.maxScore)
                if (amount == null || maximum == null || amount > maximum) {
                    val name = s.students.firstOrNull { it.id == sid }
                    _subjectGrade.value = s.copy(error =
                        "${name?.firstName.orEmpty()} ${name?.lastName.orEmpty()}: " +
                        "${column.name} must be from 0 to ${column.maxScore}.")
                    return null
                }
                items += SubjectScoreItem(column.id, amount)
            }
            if (items.isNotEmpty()) result += StudentSubjectScores(sid, items)
        }
        if (result.isEmpty()) _subjectGrade.value = s.copy(error = "Enter at least one new or changed mark.")
        return result.takeIf { it.isNotEmpty() }
    }

    fun saveSubjectMarks(studentId: String? = null) {
        if (_subjectExcel.value.busy) return
        val selection = _subjectGrade.value
        if (!canOpenSubjectGrid() || "SCORE_CREATE" !in _state.value.permissions ||
            !selection.verified || selection.loading || selection.saving || selection.uncertain ||
            selection.eligible?.termActive != true) return
        val section = selection.sectionId ?: return
        val subject = selection.subjectId ?: return
        val term = selection.termId ?: return
        val rows = validateSubjectRows(studentId) ?: return
        if (rows.size > 300) {
            _subjectGrade.value = _subjectGrade.value.copy(error = "A batch can contain at most 300 students.")
            return
        }
        val branch = _state.value.branchId
        val sentKeys = rows.flatMap { row -> row.scores.map { markKey(row.studentProfileId, it.assessmentConfigId) } }.toSet()
        subjectWriteJob?.cancel()
        subjectWriteJob = viewModelScope.launch {
            _subjectGrade.value = _subjectGrade.value.copy(saving = true, error = null, notice = null)
            try {
                val receipts = if (studentId != null) repository.saveStudentSubject(
                    section, subject, term, rows.first().studentProfileId, rows.first().scores)
                else repository.saveClassSubject(section, subject, term, rows)
                if (_state.value.branchId != branch || _subjectGrade.value.sectionId != section ||
                    _subjectGrade.value.subjectId != subject || _subjectGrade.value.termId != term) return@launch
                val receivedKeys = receipts.map { markKey(it.studentProfileId, it.assessmentConfigId) }.toSet()
                if (!receivedKeys.containsAll(sentKeys)) {
                    _subjectGrade.value = _subjectGrade.value.copy(uncertain = true,
                        error = "The server response was incomplete. Review server scores before sending anything else.")
                } else {
                    val updated = _subjectGrade.value.copy(
                        saved = _subjectGrade.value.saved + receipts.associateBy {
                            markKey(it.studentProfileId, it.assessmentConfigId) },
                        edits = _subjectGrade.value.edits.filterKeys { it !in sentKeys },
                        notice = "${receivedKeys.size} mark(s) saved as drafts. Submit all when the register is ready.")
                    _subjectGrade.value = updated
                    if (!persistLocalEdits(updated)) {
                        _subjectGrade.value = updated.copy(
                            notice = "Marks were saved on the server, but the local draft cache could not be updated."
                        )
                    }
                }
            } catch (e: CancellationException) { throw e } catch (e: SchoolApiHttpException) {
                if (_state.value.branchId == branch) {
                    _subjectGrade.value = _subjectGrade.value.copy(
                        uncertain = false, error = e.message ?: "Score entry rejected. Nothing was saved.")
                }
            } catch (e: Exception) {
                if (_state.value.branchId == branch) {
                    _subjectGrade.value = _subjectGrade.value.copy(uncertain = true,
                        error = "Save result is unknown: ${e.message ?: "Network error"}. " +
                            "Review server scores before retrying; entered marks are kept.")
                }
            } finally {
                if (_state.value.branchId == branch) _subjectGrade.value = _subjectGrade.value.copy(saving = false)
            }
        }
    }

    fun submitSubjectCell(studentId: String, assessmentId: String) {
        if (_subjectExcel.value.busy) return
        val s = _subjectGrade.value
        val key = markKey(studentId, assessmentId)
        val saved = s.saved[key] ?: return
        if (!canSubmitScore() || saved.submitted || s.saving || s.loading || s.uncertain ||
            !s.verified || s.eligible?.termActive != true || key in s.edits) return
        val branch = _state.value.branchId
        val section = s.sectionId
        subjectWriteJob?.cancel()
        subjectWriteJob = viewModelScope.launch {
            _subjectGrade.value = _subjectGrade.value.copy(saving = true, error = null)
            try {
                val receipt = repository.submitScore(saved.id)
                if (_state.value.branchId == branch && _subjectGrade.value.sectionId == section) {
                    _subjectGrade.value = _subjectGrade.value.copy(
                        saved = _subjectGrade.value.saved +
                            (key to saved.copy(submitted = receipt.submitted)),
                        notice = if (receipt.submitted) "Score submitted." else "Submission was not confirmed. Review server scores.",
                        uncertain = !receipt.submitted)
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (_state.value.branchId == branch) _subjectGrade.value = _subjectGrade.value.copy(
                    uncertain = true, error = "Submission not confirmed: ${e.message ?: "Request failed"}. Review server scores.")
            } finally {
                if (_state.value.branchId == branch) _subjectGrade.value = _subjectGrade.value.copy(saving = false)
            }
        }
    }

    /** Explicitly discard only local edits that now conflict with immutable submitted scores. */
    fun discardLocalConflicts() {
        val current = _subjectGrade.value
        val conflicts = current.edits.keys.filter { current.saved[it]?.submitted == true }.toSet()
        if (conflicts.isEmpty()) return
        val updated = current.copy(
            edits = current.edits.filterKeys { it !in conflicts },
            notice = "Removed ${conflicts.size} local edit(s) that conflicted with submitted server marks."
        )
        _subjectGrade.value = updated
        if (!persistLocalEdits(updated)) {
            _subjectGrade.value = updated.copy(notice = "Local conflicts were cleared in memory, but device storage could not be updated.")
        }
    }

    /**
     * Submits every saved draft in the selected subject register sequentially.
     * The backend currently exposes a per-score submit endpoint, so we stop at the first
     * unconfirmed result and require a server refresh before another attempt.
     */
    fun submitAllSubjectMarks() {
        if (_subjectExcel.value.busy) return
        val snapshot = _subjectGrade.value
        if (!canSubmitScore() || !snapshot.verified || snapshot.loading || snapshot.saving ||
            snapshot.uncertain || snapshot.eligible?.termActive != true) return
        if (snapshot.edits.values.any { it.isNotBlank() }) {
            _subjectGrade.value = snapshot.copy(error = "Save your local edits as drafts before submitting the register.")
            return
        }
        val pending = snapshot.saved.entries.filter { !it.value.submitted }
        if (pending.isEmpty()) {
            _subjectGrade.value = snapshot.copy(notice = "There are no saved draft marks to submit.")
            return
        }
        val branch = _state.value.branchId
        val section = snapshot.sectionId
        val subject = snapshot.subjectId
        val term = snapshot.termId
        subjectWriteJob?.cancel()
        subjectWriteJob = viewModelScope.launch {
            _subjectGrade.value = _subjectGrade.value.copy(
                saving = true, error = null, notice = "Submitting 0 of ${pending.size} saved marks..."
            )
            var completed = 0
            try {
                for ((key, saved) in pending) {
                    val receipt = repository.submitScore(saved.id)
                    val current = _subjectGrade.value
                    if (_state.value.branchId != branch || current.sectionId != section ||
                        current.subjectId != subject || current.termId != term) return@launch
                    if (receipt.id != saved.id || !receipt.submitted) {
                        _subjectGrade.value = current.copy(
                            uncertain = true,
                            error = "The server did not confirm the next submission. $completed mark(s) were confirmed. Refresh server scores before retrying."
                        )
                        return@launch
                    }
                    completed++
                    _subjectGrade.value = current.copy(
                        saved = current.saved + (key to saved.copy(submitted = true)),
                        notice = "Submitting $completed of ${pending.size} saved marks..."
                    )
                }
                _subjectGrade.value = _subjectGrade.value.copy(
                    uncertain = false,
                    notice = "$completed mark(s) submitted successfully. Submitted marks are now read-only."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_state.value.branchId == branch) {
                    _subjectGrade.value = _subjectGrade.value.copy(
                        uncertain = true,
                        error = "Submission stopped after $completed of ${pending.size} confirmed mark(s). The next result is unknown. Refresh server scores before retrying."
                    )
                }
            } finally {
                if (_state.value.branchId == branch && _subjectGrade.value.sectionId == section &&
                    _subjectGrade.value.subjectId == subject && _subjectGrade.value.termId == term) {
                    _subjectGrade.value = _subjectGrade.value.copy(saving = false)
                }
            }
        }
    }

    fun setAssessmentLocked(rule: AssessmentRule, lock: Boolean) {
        val permission = if (lock) "ASSESSMENT_CONFIG_LOCK" else "ASSESSMENT_CONFIG_UNLOCK"
        if (permission !in _state.value.permissions || _state.value.busy || rule.subjectId == null || rule.locked == lock) return
        val branch = _state.value.branchId
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, error = null, success = null)
            try {
                repository.changeAssessmentConfirmation(rule.id, lock)
                if (_state.value.branchId == branch) {
                    _state.value = _state.value.copy(success = if (lock) "Assessment locked." else "Assessment unlocked.")
                    refresh()
                    refreshSubjectGrade()
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (_state.value.branchId == branch) _state.value = _state.value.copy(error = e.message ?: "Action failed")
            } finally {
                if (_state.value.branchId == branch) _state.value = _state.value.copy(busy = false)
            }
        }
    }

    fun hasBulkScoreAccess(): Boolean {
        val branchId = _state.value.branchId ?: return false
        val session = (sessionManager.state.value as? SessionState.SignedIn)?.session ?: return false
        val codes = PermissionEvaluator.visiblePermissionCodes(session, branchId)
        return "SCORE_UPLOAD" in codes && "ASSESSMENT_VIEW" in codes && "CLASS_SECTION_VIEW" in codes
    }

    fun openBulkScores() {
        if (!hasBulkScoreAccess()) return
        val branch = _state.value.branchId
        bulkJob?.cancel()
        bulkJob = viewModelScope.launch {
            _bulk.value = BulkGradeState(busy = true)
            try {
                val sections = repository.sections().filter { it.id != null && it.isActive != false }
                    .sortedWith(compareBy({ it.className.orEmpty() }, { it.name.orEmpty() }))
                if (_state.value.branchId == branch) _bulk.value = BulkGradeState(sections = sections)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (_state.value.branchId == branch) _bulk.value = BulkGradeState(error =
                    e.message ?: "Could not load class sections")
            }
        }
    }

    fun chooseBulkSection(id: String) {
        if (_bulk.value.busy || _bulk.value.sections.none { it.id == id }) return
        _bulk.value = _bulk.value.copy(sectionId = id, ruleId = null, template = null,
            fileName = null, fileBytes = null, result = null, error = null, uncertain = false)
    }
    fun chooseBulkRule(id: String) {
        if (_bulk.value.busy || _state.value.rules.none { it.id == id }) return
        _bulk.value = _bulk.value.copy(ruleId = id, template = null,
            fileName = null, fileBytes = null, result = null, error = null, uncertain = false)
    }
    fun onBulkFilePicked(name: String, bytes: ByteArray) {
        if (_bulk.value.busy) return
        val safe = name.substringAfterLast('/').substringAfterLast('\\')
        if (!safe.matches(Regex("[A-Za-z0-9_. -]{1,100}")) ||
            !(safe.endsWith(".xlsx", true) || safe.endsWith(".xls", true)) ||
            bytes.isEmpty() || bytes.size > 8 * 1024 * 1024) {
            _bulk.value = _bulk.value.copy(error = "Select a .xlsx or .xls template under 8 MB.")
            return
        }
        _bulk.value = _bulk.value.copy(fileName = safe, fileBytes = bytes,
            error = null, result = null, uncertain = false)
    }
    fun onBulkFileError(message: String) {
        _bulk.value = _bulk.value.copy(error = message)
    }
    fun clearBulkMessage() { _bulk.value = _bulk.value.copy(error = null, result = null) }

    fun downloadBulkTemplate() {
        val selection = _bulk.value
        val branch = _state.value.branchId
        val section = selection.sectionId ?: return
        val rule = selection.ruleId ?: return
        if (!hasBulkScoreAccess() || selection.busy) return
        bulkJob?.cancel()
        bulkJob = viewModelScope.launch {
            _bulk.value = _bulk.value.copy(busy = true, error = null, template = null)
            try {
                val file = repository.bulkScoreTemplate(section, rule)
                if (_state.value.branchId == branch && _bulk.value.sectionId == section &&
                    _bulk.value.ruleId == rule) {
                    _bulk.value = _bulk.value.copy(template = file, result = "Template ready to save.")
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (_state.value.branchId == branch) _bulk.value = _bulk.value.copy(
                    error = e.message ?: "Could not download template")
            } finally {
                if (_state.value.branchId == branch) _bulk.value = _bulk.value.copy(busy = false)
            }
        }
    }

    /** Deliberately no retry: the backend UPSERT can commit before a timeout. */
    fun uploadBulkSheet() {
        val selected = _bulk.value
        val branch = _state.value.branchId
        val section = selected.sectionId ?: return
        val rule = selected.ruleId ?: return
        val name = selected.fileName ?: return
        val bytes = selected.fileBytes ?: return
        if (!hasBulkScoreAccess() || selected.busy || selected.uncertain) return
        bulkJob?.cancel()
        bulkJob = viewModelScope.launch {
            _bulk.value = _bulk.value.copy(busy = true, error = null, result = null)
            try {
                val summary = repository.uploadScoreSheet(section, rule, name, bytes)
                if (_state.value.branchId == branch && _bulk.value.sectionId == section &&
                    _bulk.value.ruleId == rule) {
                    _bulk.value = _bulk.value.copy(fileName = null, fileBytes = null,
                        template = null, result = summary, uncertain = false)
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (_state.value.branchId == branch) _bulk.value = _bulk.value.copy(
                    uncertain = true, error = "Upload was NOT confirmed: ${e.message ?: "request failed"}. " +
                        "The server may have saved some scores. Review the markbook before uploading again.")
            } finally {
                if (_state.value.branchId == branch) _bulk.value = _bulk.value.copy(busy = false)
            }
        }
    }

    /** Loads only current-campus section choices. No scores are submitted by opening this page. */
    fun openScoreEntry() {
        val origin = _state.value
        if (origin.branchId == null || !hasScoreAccess()) return
        scoreJob?.cancel()
        existingScoresJob?.cancel()
        scoreJob = viewModelScope.launch {
            _scoreState.value = ScoreEntryState(loading = true)
            try {
                val sections = repository.sections().filter { it.id != null && it.isActive != false }
                    .sortedWith(compareBy({ it.className.orEmpty() }, { it.name.orEmpty() }))
                if (_state.value.branchId != origin.branchId) return@launch
                _scoreState.value = ScoreEntryState(sections = sections)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (_state.value.branchId == origin.branchId)
                    _scoreState.value = _scoreState.value.copy(loading = false,
                        error = e.message ?: "Cannot load campus sections")
            }
        }
    }

    /** Score entry requires viewing configurations, the roster, and class sections. */
    fun hasScoreAccess(): Boolean {
        val branchId = _state.value.branchId ?: return false
        val user = (sessionManager.state.value as? SessionState.SignedIn)?.session ?: return false
        val codes = PermissionEvaluator.visiblePermissionCodes(user, branchId).toSet()
        return "SCORE_CREATE" in codes && "ASSESSMENT_VIEW" in codes &&
            "STUDENT_VIEW" in codes && "CLASS_SECTION_VIEW" in codes
    }

    fun canSubmitScore(): Boolean {
        val branchId = _state.value.branchId ?: return false
        val user = (sessionManager.state.value as? SessionState.SignedIn)?.session ?: return false
        return "SCORE_SUBMIT" in PermissionEvaluator.visiblePermissionCodes(user, branchId)
    }

    fun chooseScoreSection(id: String) {
        val origin = _state.value
        if (!hasScoreAccess() || _scoreState.value.sections.none { it.id == id }) return
        scoreJob?.cancel()
        existingScoresJob?.cancel()
        _scoreState.value = _scoreState.value.copy(selectedSectionId = id, selectedRuleId = null,
            students = emptyList(), saved = emptyMap(), unconfirmedStudentIds = emptySet(),
            duplicateStudentIds = emptySet(), checkingServerScores = false,
            error = null, notice = null, loading = true)
        scoreJob = viewModelScope.launch {
            try {
                val roster = repository.students(id)
                if (_state.value.branchId != origin.branchId || _scoreState.value.selectedSectionId != id) return@launch
                _scoreState.value = _scoreState.value.copy(students = roster, loading = false)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (_state.value.branchId == origin.branchId && _scoreState.value.selectedSectionId == id)
                    _scoreState.value = _scoreState.value.copy(loading = false,
                        error = e.message ?: "Unable to load student roster")
            }
        }
    }

    fun chooseScoreRule(id: String) {
        if (_scoreState.value.busyStudentId != null) return
        if (_state.value.rules.none { it.id == id }) return
        val sectionId = _scoreState.value.selectedSectionId ?: return
        _scoreState.value = _scoreState.value.copy(selectedRuleId = id, saved = emptyMap(),
            unconfirmedStudentIds = emptySet(), duplicateStudentIds = emptySet(),
            checkingServerScores = true, error = null, notice = null)
        loadExistingScores(sectionId, id)
    }

    /** Re-check the server after a duplicate or an ambiguous save; this never creates or submits a score. */
    fun reviewExistingScores() {
        val selection = _scoreState.value
        val sectionId = selection.selectedSectionId ?: return
        val ruleId = selection.selectedRuleId ?: return
        if (selection.busyStudentId != null) return
        loadExistingScores(sectionId, ruleId)
    }

    private fun loadExistingScores(sectionId: String, ruleId: String) {
        val branch = _state.value.branchId ?: return
        existingScoresJob?.cancel()
        _scoreState.value = _scoreState.value.copy(
            checkingServerScores = true, error = null, notice = null,
            unconfirmedStudentIds = _scoreState.value.duplicateStudentIds
        )
        existingScoresJob = viewModelScope.launch {
            try {
                val records = repository.existingScores(sectionId, ruleId)
                if (_state.value.branchId != branch || _scoreState.value.selectedSectionId != sectionId ||
                    _scoreState.value.selectedRuleId != ruleId) return@launch

                val rosterIds = _scoreState.value.students.mapNotNull { it.id }.toSet()
                val saved = records.mapNotNull { record ->
                    val studentId = record.studentProfileId ?: return@mapNotNull null
                    if (studentId !in rosterIds) return@mapNotNull null
                    val earned = record.scoreEarned?.toString().orEmpty()
                    studentId to SavedStudentScore(record.id, earned, record.submitted)
                }.toMap()
                val unresolvedDuplicates = _scoreState.value.duplicateStudentIds - saved.keys
                val notice = when {
                    saved.isNotEmpty() -> "Loaded ${saved.size} existing server score(s). Review each mark; submit drafts when ready."
                    else -> "Server checked. No saved scores were found for this assessment."
                }
                val error = if (unresolvedDuplicates.isNotEmpty())
                    "The server confirms a score already exists for ${unresolvedDuplicates.size} student(s), but it was not returned for this register. Do not enter those marks again. Check the class section and assessment assignment, then inspect the existing record."
                else null
                _scoreState.value = _scoreState.value.copy(
                    saved = saved,
                    duplicateStudentIds = unresolvedDuplicates,
                    unconfirmedStudentIds = unresolvedDuplicates,
                    checkingServerScores = false,
                    error = error,
                    notice = if (error == null) notice else null
                )
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (_state.value.branchId == branch && _scoreState.value.selectedSectionId == sectionId &&
                    _scoreState.value.selectedRuleId == ruleId) {
                    val allStudentIds = _scoreState.value.students.mapNotNull { it.id }.toSet()
                    _scoreState.value = _scoreState.value.copy(
                        checkingServerScores = false,
                        unconfirmedStudentIds = allStudentIds + _scoreState.value.duplicateStudentIds,
                        error = "Could not verify saved scores on the server (${e.message ?: "request failed"}). Do not re-enter marks until the server check succeeds. Tap Review server scores to try again.",
                        notice = null
                    )
                }
            }
        }
    }

    fun dismissScoreMessage() {
        _scoreState.value = _scoreState.value.copy(error = null, notice = null)
    }

    fun createStudentScore(studentId: String, value: String) {
        val origin = _state.value
        val selection = _scoreState.value
        if (!hasScoreAccess() || selection.busyStudentId != null || selection.checkingServerScores) return
        val section = selection.sections.firstOrNull { it.id == selection.selectedSectionId } ?: return
        val rule = origin.rules.firstOrNull { it.id == selection.selectedRuleId } ?: return
        if (!rule.locked || (rule.classId != null && rule.classId != section.classId) ||
            origin.terms.none { it.id == rule.termId && it.status == "ACTIVE" }) {
            _scoreState.value = selection.copy(error = "Only active-term rules matching the selected class can receive scores.")
            return
        }
        if (selection.students.none { it.id == studentId } || selection.saved.containsKey(studentId) ||
            studentId in selection.unconfirmedStudentIds) return
        val parsed = ExactScore.parse(value)
        val maximum = ExactScore.parse(rule.maxScore)
        if (parsed == null || maximum == null || parsed > maximum) {
            _scoreState.value = selection.copy(error = "Enter a number from 0 to ${rule.maxScore} for ${rule.name}.")
            return
        }
        val branch = origin.branchId ?: return
        val sectionId = section.id ?: return
        _scoreState.value = selection.copy(busyStudentId = studentId, error = null, notice = null)
        viewModelScope.launch {
            try {
                val receipt = repository.createScore(
                    ScoreCreateRequest(studentId, rule.id, sectionId, parsed.jsonNumber())
                )
                if (_state.value.branchId != branch || _scoreState.value.selectedRuleId != rule.id ||
                    _scoreState.value.selectedSectionId != sectionId) return@launch
                _scoreState.value = _scoreState.value.copy(
                    saved = _scoreState.value.saved + (studentId to SavedStudentScore(
                        receipt.id, value.trim(), receipt.submitted)),
                    notice = "Score saved as a draft. Submit explicitly when ready."
                )
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (_state.value.branchId == branch && _scoreState.value.selectedRuleId == rule.id) {
                    val isDuplicate = e is SchoolApiHttpException && e.statusCode == 409
                    if (isDuplicate) {
                        _scoreState.value = _scoreState.value.copy(
                            duplicateStudentIds = _scoreState.value.duplicateStudentIds + studentId,
                            unconfirmedStudentIds = _scoreState.value.unconfirmedStudentIds + studentId,
                            error = "A score already exists on the server. Checking the saved record now; do not enter a duplicate."
                        )
                        loadExistingScores(sectionId, rule.id)
                    } else {
                        _scoreState.value = _scoreState.value.copy(
                            unconfirmedStudentIds = _scoreState.value.unconfirmedStudentIds + studentId,
                            error = "Save was not confirmed (${e.message ?: "server error"}). Check the server before retrying this student."
                        )
                    }
                }
            } finally {
                if (_state.value.branchId == branch)
                    _scoreState.value = _scoreState.value.copy(busyStudentId = null)
            }
        }
    }

    fun submitStudentScore(studentId: String) {
        if (!canSubmitScore() || _scoreState.value.busyStudentId != null) return
        val saved = _scoreState.value.saved[studentId]?.takeUnless { it.submitted } ?: return
        val branch = _state.value.branchId ?: return
        val sectionId = _scoreState.value.selectedSectionId
        val ruleId = _scoreState.value.selectedRuleId
        _scoreState.value = _scoreState.value.copy(busyStudentId = studentId, error = null, notice = null)
        viewModelScope.launch {
            try {
                val receipt = repository.submitScore(saved.scoreId)
                if (_state.value.branchId != branch || _scoreState.value.selectedSectionId != sectionId ||
                    _scoreState.value.selectedRuleId != ruleId) return@launch
                if (receipt.id != saved.scoreId || !receipt.submitted) {
                    _scoreState.value = _scoreState.value.copy(error = "Server did not confirm submission. Review the score before retrying.")
                } else {
                    _scoreState.value = _scoreState.value.copy(
                        saved = _scoreState.value.saved + (studentId to saved.copy(submitted = true)),
                        notice = "Score submitted successfully."
                    )
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (_state.value.branchId == branch) _scoreState.value = _scoreState.value.copy(
                    error = "Submission unconfirmed: ${e.message ?: "request failed"}. Ask an administrator to check before retrying."
                )
            } finally {
                if (_state.value.branchId == branch)
                    _scoreState.value = _scoreState.value.copy(busyStudentId = null)
            }
        }
    }

    fun dismissFeedback() { _state.value = _state.value.copy(error = null, success = null, uncertainSave = false) }

    fun refresh() {
        loadJob?.cancel()
        val origin = _state.value
        loadJob = viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null, config = _state.value.config.copy(configsComplete = false))
            try {
                if (!origin.canView && !origin.canManage && !canShowSubjectGrid()) return@launch
                val scope = if (origin.branchId == null) SchoolRequestScope.ORGANIZATION else SchoolRequestScope.ACTIVE_BRANCH
                // Selection lists are resolved through existing, permission-protected school APIs.
                // A role may view grading rules without being authorized to view every
                // supporting academic catalog. A missing secondary permission must not
                // hide the rule table behind a blanket 403.
                val signedIn = (sessionManager.state.value as? SessionState.SignedIn)?.session
                val permissions = signedIn?.let {
                    PermissionEvaluator.visiblePermissionCodes(it, origin.branchId).toSet()
                }.orEmpty()
                val problems = mutableListOf<String>()
                suspend fun <T> safeList(label: String, fetch: suspend () -> List<T>): List<T> =
                    try { fetch() }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) {
                        problems += "$label: ${e.message ?: "Could not load"}"
                        emptyList()
                    }

                val sessions = if ("ACADEMIC_SESSION_VIEW" in permissions)
                    safeList("Academic sessions") { repository.sessions(scope) } else emptyList()
                val current = sessions.firstOrNull { it.isCurrent == true && it.isArchived != true }
                val classes = if ("CLASS_VIEW" in permissions)
                    safeList("Classes") { repository.classes(scope) } else emptyList()
                val subjects = if ("SUBJECT_VIEW" in permissions)
                    safeList("Subjects") { repository.subjects(scope) } else emptyList()
                val page = if (origin.canView) try {
                    val all = mutableListOf<AssessmentRule>()
                    var number = 0
                    do {
                        val next = repository.rules(scope, number++)
                        val newItems = next.rules.filter { rule -> all.none { it.id == rule.id } }
                        check(!next.hasMore || newItems.isNotEmpty()) { "Configuration pagination did not advance. Reload the lists." }
                        all += newItems
                    } while (next.hasMore)
                    com.empuci.schoolmgt.feature.assessment.data.AssessmentPage(all, false)
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    problems += "Grading rules: ${e.message ?: "Could not load"}"
                    null
                } else null

                // Score entry is governed by the term's ACTIVE status, not by whether an
                // academic session happens to be flagged current. Discover session IDs from
                // the existing config response, then load the term status from the term API.
                val termSessionIds = linkedSetOf<String>()
                current?.id?.let(termSessionIds::add)
                page?.rules?.mapNotNull { it.academicSessionId }?.forEach(termSessionIds::add)
                if (termSessionIds.isEmpty()) {
                    sessions.filter { it.isArchived != true }.mapNotNull { it.id }.forEach(termSessionIds::add)
                }
                val termSessionNames = mutableMapOf<String, String>()
                val terms = if ("TERM_VIEW" in permissions) {
                    val loadedTerms = mutableListOf<TermDto>()
                    for (sessionId in termSessionIds) {
                        val sessionTerms = safeList("Terms") { repository.terms(sessionId, scope) }
                        val sessionName = sessions.firstOrNull { it.id == sessionId }?.name ?: sessionId
                        sessionTerms.mapNotNull { it.id }.forEach { termSessionNames[it] = sessionName }
                        loadedTerms += sessionTerms
                    }
                    loadedTerms.distinctBy { it.id }
                } else emptyList()
                if (origin.canManage) {
                    val required = setOf("ACADEMIC_SESSION_VIEW", "TERM_VIEW", "CLASS_VIEW")
                    val missing = required - permissions
                    if (missing.isNotEmpty()) problems +=
                        "Assessment setup needs permission(s): ${missing.sorted().joinToString(", ")}"
                }
                if (_state.value.branchId != origin.branchId) return@launch
                _state.value = _state.value.copy(
                    config = _state.value.config.let { cfg -> cfg.copy(
                        configsComplete = page != null,
                        termSessionNames = termSessionNames,
                        selectedSubjectIds = if (!cfg.selectionInitialized)
                            subjects.filter { it.isActive != false }.mapNotNull { it.id }.toSet()
                        else cfg.selectedSubjectIds.intersect(subjects.filter { it.isActive != false }.mapNotNull { it.id }.toSet()),
                        selectionInitialized = "SUBJECT_VIEW" in permissions
                    ) },
                    sessions = sessions,
                    currentSessionId = current?.id,
                    classes = classes.sortedWith(compareBy({ it.sequence ?: Int.MAX_VALUE }, { it.name.orEmpty() })),
                    subjects = subjects.sortedBy { it.name.orEmpty() },
                    terms = terms.sortedWith(compareBy({ it.sequence ?: Int.MAX_VALUE }, { it.name.orEmpty() })),
                    selectedTermId = _state.value.selectedTermId?.takeIf { id -> terms.any { it.id == id } }
                        ?: terms.firstOrNull { it.status == "ACTIVE" }?.id,
                    selectedClassId = _state.value.selectedClassId?.takeIf { id -> classes.any { it.id == id } },
                    selectedSubjectId = _state.value.selectedSubjectId?.takeIf { id -> subjects.any { it.id == id } },
                    rules = page?.rules.orEmpty(),
                    page = 0, hasMore = page?.hasMore ?: false,
                    error = problems.takeIf { it.isNotEmpty() }?.joinToString("\n")
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_state.value.branchId == origin.branchId) {
                    _state.value = _state.value.copy(error = e.message ?: "Unable to load assessment setup")
                }
            } finally {
                if (_state.value.branchId == origin.branchId) _state.value = _state.value.copy(loading = false)
            }
        }
    }

    fun loadMore() {
        val origin = _state.value
        if (!origin.canView || !origin.hasMore || origin.loadingMore || origin.loading) return
        viewModelScope.launch {
            _state.value = _state.value.copy(loadingMore = true)
            try {
                val scope = if (origin.branchId == null) SchoolRequestScope.ORGANIZATION else SchoolRequestScope.ACTIVE_BRANCH
                val next = repository.rules(scope, origin.page + 1)
                if (_state.value.branchId != origin.branchId) return@launch
                _state.value = _state.value.copy(
                    rules = (_state.value.rules + next.rules).distinctBy { it.id },
                    page = origin.page + 1,
                    hasMore = next.hasMore
                )
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (_state.value.branchId == origin.branchId) _state.value = _state.value.copy(error = e.message ?: "Could not load more")
            } finally {
                if (_state.value.branchId == origin.branchId) _state.value = _state.value.copy(loadingMore = false)
            }
        }
    }

    fun selectTerm(id: String) {
        if (_state.value.terms.none { it.id == id }) return
        _state.value = _state.value.copy(selectedTermId = id, error = null,
            config = _state.value.config.copy(editorOpen = false, scope = ConfigScope.Subject(""), lockScope = ConfigScope.Subject("")))
    }
    fun selectClass(id: String) {
        if (_state.value.classes.none { it.id == id }) return
        _state.value = _state.value.copy(selectedClassId = id, error = null,
            config = _state.value.config.copy(editorOpen = false, scope = ConfigScope.Subject(""), lockScope = ConfigScope.Subject("")))
    }
    fun selectSubject(id: String?) {
        if (id != null && _state.value.subjects.none { it.id == id }) return
        _state.value = _state.value.copy(selectedSubjectId = id, error = null)
    }

    fun configTerms(): List<Pair<String, String>> {
        val s = _state.value
        return s.terms.mapNotNull { term -> term.id?.let { id ->
            id to listOfNotNull(s.config.termSessionNames[id], term.name).joinToString(" · ")
        } }
    }

    fun configSubjects(): List<Pair<String, String>> {
        val s = _state.value
        val catalog = s.subjects.mapNotNull { sub -> sub.id?.let { it to (sub.name ?: it) } }
        val known = s.rules.filter { it.subjectId != null }.map {
            it.subjectId!! to (it.subjectName ?: it.subjectId!!)
        }
        return (catalog + known).distinctBy { it.first }.sortedBy { it.second }
    }

    fun configGroups(): List<ConfigSubjectGroup> {
        val s = _state.value
        if (s.selectedClassId == null || s.selectedTermId == null) return emptyList()
        val scoped = s.rules.filter { it.termId == s.selectedTermId && it.classId == s.selectedClassId }
        val subjects = configSubjects().toMap()
        val ids = (s.subjects.filter { it.isActive != false }.mapNotNull { it.id } +
            scoped.mapNotNull { it.subjectId }).distinct()
        val label = s.classes.firstOrNull { it.id == s.selectedClassId }?.name.orEmpty()
        val groups = ids.map { id -> ConfigSubjectGroup(id, id, subjects[id] ?: id, label,
            scoped.filter { it.subjectId == id }.sortedBy { it.sequence }) }.sortedBy { it.name }
        val oldClass = s.rules.filter { it.termId == s.selectedTermId && it.classId == null && it.subjectId != null }
            .groupBy { it.subjectId }.map { (id, rules) ->
                ConfigSubjectGroup("all-classes-$id", id, subjects[id] ?: id.orEmpty(), "All classes", rules.sortedBy { it.sequence }, true)
            }
        val cleanup = s.rules.filter { it.subjectId == null }
        return groups + oldClass + if (cleanup.isEmpty()) emptyList() else listOf(
            ConfigSubjectGroup("cleanup", null, "Needs cleanup", "Legacy records · all contexts", cleanup, true))
    }

    fun openConfigEditor(subjectId: String? = null) {
        val s = _state.value
        if (!s.canManage || s.busy || s.loading || !s.config.configsComplete) return
        val scope = if (subjectId != null) ConfigScope.Subject(subjectId)
            else if ("SUBJECT_VIEW" in s.permissions) ConfigScope.WholeClass else ConfigScope.Subject("")
        _state.value = s.copy(config = s.config.copy(editorOpen = true, scope = scope, items = defaultConfigItems()), error = null)
        if (subjectId != null) chooseConfigSubject(subjectId, false)
    }

    fun closeConfigEditor() {
        if (!_state.value.busy) _state.value = _state.value.copy(config = _state.value.config.copy(editorOpen = false))
    }

    fun chooseConfigScope(wholeClass: Boolean, locking: Boolean) {
        val s = _state.value
        if (s.busy || wholeClass && "SUBJECT_VIEW" !in s.permissions) return
        if (locking && "ASSESSMENT_CONFIG_LOCK" !in s.permissions || !locking && !s.canManage) return
        val scope = if (wholeClass) ConfigScope.WholeClass else ConfigScope.Subject("")
        _state.value = s.copy(config = if (locking) s.config.copy(lockScope = scope)
            else s.config.copy(scope = scope, items = defaultConfigItems()))
    }

    fun chooseConfigSubject(id: String, locking: Boolean) {
        val s = _state.value
        if (s.busy || configSubjects().none { it.first == id }) return
        if (locking && "ASSESSMENT_CONFIG_LOCK" !in s.permissions || !locking && !s.canManage) return
        val rules = s.rules.filter { it.subjectId == id && it.classId == s.selectedClassId && it.termId == s.selectedTermId }
            .sortedBy { it.sequence }
        val items = if (rules.isEmpty()) defaultConfigItems() else rules.map {
            EditableAssessment(it.name, it.weight, it.maxScore, it.sequence.toString())
        }
        _state.value = s.copy(config = if (locking) s.config.copy(lockScope = ConfigScope.Subject(id))
            else s.config.copy(scope = ConfigScope.Subject(id), items = items))
    }

    fun selectConfigSubject(id: String, selected: Boolean) {
        val s = _state.value
        if (!s.canManage || s.busy || "SUBJECT_VIEW" !in s.permissions ||
            s.subjects.none { it.id == id && it.isActive != false }) return
        _state.value = s.copy(config = s.config.copy(selectedSubjectIds = if (selected)
            s.config.selectedSubjectIds + id else s.config.selectedSubjectIds - id))
    }

    fun configItemLocked(index: Int): Boolean {
        val s = _state.value
        val id = (s.config.scope as? ConfigScope.Subject)?.subjectId ?: return false
        val sequence = s.config.items.getOrNull(index)?.sequence?.toIntOrNull() ?: return false
        return s.rules.any { it.subjectId == id && it.classId == s.selectedClassId &&
            it.termId == s.selectedTermId && it.sequence == sequence && it.locked }
    }

    fun editConfigItem(index: Int, item: EditableAssessment) {
        val s = _state.value
        if (!s.canManage || s.busy || index !in s.config.items.indices || configItemLocked(index)) return
        _state.value = s.copy(config = s.config.copy(items = s.config.items.mapIndexed { i, old -> if (i == index) item else old }))
    }
    fun addConfigItem() {
        val s = _state.value
        if (!s.canManage || s.busy) return
        val next = (s.config.items.mapNotNull { it.sequence.toIntOrNull() }.maxOrNull() ?: s.config.items.size) + 1
        _state.value = s.copy(config = s.config.copy(items = s.config.items + EditableAssessment("", "", "", next.toString())))
    }
    fun removeConfigItem(index: Int) {
        val s = _state.value
        if (!s.canManage || s.busy || s.config.items.size <= 1 || configItemLocked(index)) return
        _state.value = s.copy(config = s.config.copy(items = s.config.items.filterIndexed { i, _ -> i != index }))
    }
    fun dismissConfigConflict() {
        _state.value = _state.value.copy(config = _state.value.config.copy(conflict = null))
    }

    fun saveConfigSetup() {
        val s = _state.value
        if (!s.canManage || s.busy || s.loading || !s.config.configsComplete || s.branchId == null) return
        val term = s.selectedTermId
        val cls = s.selectedClassId
        if (term == null || cls == null) { _state.value = s.copy(error = "Choose a term and class."); return }
        val v = s.config.validation
        if (v.error != null) { _state.value = s.copy(error = v.error); return }
        val scope = s.config.scope
        val single = (scope as? ConfigScope.Subject)?.subjectId
        val ids = s.config.selectedSubjectIds.toList().sorted()
        if (scope is ConfigScope.WholeClass && ("SUBJECT_VIEW" !in s.permissions || ids.isEmpty()) ||
            scope is ConfigScope.Subject && (single.isNullOrBlank() || configSubjects().none { it.first == single })) {
            _state.value = s.copy(error = "Choose at least one subject."); return
        }
        val request = AssessmentSetupRequest(term, cls, single, v.items,
            subjectIds = if (scope is ConfigScope.WholeClass) ids else null)
        _state.value = s.copy(busy = true, error = null, success = null, uncertainSave = false)
        saveJob = viewModelScope.launch {
            try {
                val result = repository.create(request)
                if (_state.value.branchId != s.branchId) return@launch
                _state.value = _state.value.copy(success = result.message,
                    config = _state.value.config.copy(editorOpen = false))
                refresh()
                refreshSubjectGrade()
            } catch (e: CancellationException) { throw e } catch (e: SchoolApiHttpException) {
                if (_state.value.branchId == s.branchId) {
                    if (e.statusCode == 409) _state.value = _state.value.copy(config = _state.value.config.copy(
                        conflict = e.message, conflictWholeClass = scope is ConfigScope.WholeClass))
                    else _state.value = _state.value.copy(error = e.message)
                }
            } catch (e: Exception) {
                if (_state.value.branchId == s.branchId) _state.value = _state.value.copy(
                    error = e.message ?: "Save could not be confirmed. Reload before retrying.", uncertainSave = true)
            } finally {
                if (_state.value.branchId == s.branchId) _state.value = _state.value.copy(busy = false)
            }
        }
    }

    fun configLockSummary(): String? {
        val s = _state.value
        if (s.loading || !s.config.configsComplete) return null
        val term = s.terms.firstOrNull { it.id == s.selectedTermId } ?: return null
        val cls = s.classes.firstOrNull { it.id == s.selectedClassId } ?: return null
        val subject = (s.config.lockScope as? ConfigScope.Subject)?.subjectId
        if (subject != null && subject.isBlank()) return null
        val rules = s.rules.filter { it.classId == cls.id && it.termId == term.id && it.subjectId != null &&
            (subject == null || it.subjectId == subject) }
        if (rules.isEmpty()) return null
        if (subject == null) return "Lock ${cls.name}, ${term.name}: ${rules.mapNotNull { it.subjectId }.distinct().size} subjects, ${rules.size} assessments. Legacy records without a subject are skipped."
        val total = rules.mapNotNull { parseHundredths(it.weight) }.sum()
        return "Lock ${configSubjects().firstOrNull { it.first == subject }?.second ?: subject}, ${cls.name}, ${term.name}: " +
            rules.sortedBy { it.sequence }.joinToString(", ") { "${it.name} (${it.weight})" } + " = ${formatHundredths(total)}%"
    }

    fun lockConfigSetup() {
        val s = _state.value
        if ("ASSESSMENT_CONFIG_LOCK" !in s.permissions || s.busy || s.branchId == null || configLockSummary() == null) return
        if (s.config.lockScope is ConfigScope.WholeClass && "SUBJECT_VIEW" !in s.permissions) return
        val term = s.selectedTermId ?: return
        val cls = s.selectedClassId ?: return
        _state.value = s.copy(busy = true, error = null, success = null)
        saveJob = viewModelScope.launch {
            try {
                // One atomic request. Never loop over the per-assessment lock endpoint.
                val result = repository.lockConfigs(s.config.lockScope, term, cls)
                if (_state.value.branchId != s.branchId) return@launch
                _state.value = _state.value.copy(success = "Locked ${result.locked}, already locked ${result.alreadyLocked}")
                refresh()
                refreshSubjectGrade()
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                if (_state.value.branchId == s.branchId) _state.value = _state.value.copy(error = e.message ?: "Lock failed.")
            } finally {
                if (_state.value.branchId == s.branchId) _state.value = _state.value.copy(busy = false)
            }
        }
    }

}
