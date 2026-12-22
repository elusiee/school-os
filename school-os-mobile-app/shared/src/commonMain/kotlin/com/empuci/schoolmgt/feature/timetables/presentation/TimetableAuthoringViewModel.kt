package com.empuci.schoolmgt.feature.timetables.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.feature.academicsetup.domain.AcademicSetupRepository
import com.empuci.schoolmgt.feature.academicsetup.data.SchoolClassSectionDto
import com.empuci.schoolmgt.feature.academicsetup.data.SchoolSubjectDto
import com.empuci.schoolmgt.feature.academicsetup.data.SchoolStaffDto
import com.empuci.schoolmgt.feature.academics.domain.AcademicRepository
import com.empuci.schoolmgt.feature.academics.data.AcademicSessionDto
import com.empuci.schoolmgt.feature.academics.data.TermDto
import com.empuci.schoolmgt.feature.timetables.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class TimetableAuthoringState(
    val branchId: String? = null,
    val permissions: Set<String> = emptySet(),
    val venues: List<VenueDto> = emptyList(),
    val periods: List<PeriodDto> = emptyList(),
    val timetables: List<TimetableSummaryDto> = emptyList(),
    val sessions: List<AcademicSessionDto> = emptyList(),
    val terms: List<TermDto> = emptyList(),
    val sections: List<SchoolClassSectionDto> = emptyList(),
    val subjects: List<SchoolSubjectDto> = emptyList(),
    val staff: List<SchoolStaffDto> = emptyList(),

    val selected: TimetableDetailDto? = null,
    val versions: List<TimetableVersionDto> = emptyList(),
    val selectedVersionId: String? = null,
    val entries: List<TimetableEntryDto> = emptyList(),
    val loading: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
) { fun can(code: String) = code in permissions }

class TimetableAuthoringViewModel(
    private val api: TimetableApi,
    private val academics: AcademicRepository,
    private val setup: AcademicSetupRepository,
    private val sessionManager: SessionManager,
) : ViewModel() {
    private val mutable = MutableStateFlow(TimetableAuthoringState())
    val state = mutable.asStateFlow()
    private var job: Job? = null
    private var generation = 0

    init { viewModelScope.launch {
        combine(sessionManager.state, sessionManager.activeBranchId) { st, branch ->
            val session = (st as? SessionState.SignedIn)?.session
            branch to session?.let { PermissionEvaluator.visiblePermissionCodes(it, branch).toSet() }.orEmpty()
        }.distinctUntilChanged().collect { (branch, perms) ->
            job?.cancel(); generation++
            mutable.value = TimetableAuthoringState(branchId = branch, permissions = perms)
            if (perms.any { it.startsWith("TIMETABLE_") || it == "ASSESSMENT_SCHEDULE_VIEW" }) refresh()
        }
    } }

    private fun run(busy: Boolean = false, task: suspend () -> Unit) {
        if (mutable.value.loading || mutable.value.busy) return
        val token = generation
        mutable.value = mutable.value.copy(loading = !busy, busy = busy, error = null)
        job = viewModelScope.launch {
            try { task() } catch (e: CancellationException) { throw e }
            catch (e: Exception) { if (token == generation) mutable.value = mutable.value.copy(error = e.message ?: "Request failed") }
            finally { if (token == generation) mutable.value = mutable.value.copy(loading = false, busy = false) }
        }
    }

    private fun scope() = if (mutable.value.branchId == null) SchoolRequestScope.ORGANIZATION else SchoolRequestScope.ACTIVE_BRANCH

    fun refresh() = run {
        val s = mutable.value
        if (s.can("TIMETABLE_VIEW")) { mutable.value = mutable.value.copy(venues = api.venues(), periods = api.periods(), timetables = api.timetables()) }
        if (mutable.value.sessions.isEmpty()) mutable.value = mutable.value.copy(sessions = academics.sessions(scope()))
    }

    fun loadTerms(sessionId: String) = run { mutable.value = mutable.value.copy(terms = academics.terms(sessionId, scope())) }
    private suspend fun ensureRefsNow() {
        val sc = scope()
        if (mutable.value.sections.isEmpty()) mutable.value = mutable.value.copy(sections = setup.classSections())
        if (mutable.value.subjects.isEmpty()) mutable.value = mutable.value.copy(subjects = setup.subjects(sc))
        if (mutable.value.staff.isEmpty()) {
            mutable.value = mutable.value.copy(staff = runCatching { setup.staffInCampus() }.getOrDefault(emptyList()))
        }
    }
    fun ensureRefs() = run { ensureRefsNow() }

    fun createVenue(name: String, type: String, capacity: String) = run(busy = true) {
        api.createVenue(VenueRequest(name.trim(), type, capacity.toIntOrNull(), false, true)); mutable.value = mutable.value.copy(notice = "Venue created"); refresh()
    }
    fun toggleVenue(v: VenueDto) = run(busy = true) {
        val id = v.id ?: return@run
        if (v.isActive == true) api.deactivateVenue(id) else api.reactivateVenue(id); refresh()
    }
    fun createPeriod(name: String, seq: String, start: String, end: String, isBreak: Boolean) = run(busy = true) {
        api.createPeriod(PeriodRequest(name.trim(), seq.toIntOrNull() ?: 1, start.trim(), end.trim(), isBreak, true)); mutable.value = mutable.value.copy(notice = "Period created"); refresh()
    }
    fun togglePeriod(p: PeriodDto) = run(busy = true) {
        val id = p.id ?: return@run
        if (p.isActive == true) api.deactivatePeriod(id) else api.reactivatePeriod(id); refresh()
    }

    fun createTimetable(name: String, sessionId: String, termId: String) = run(busy = true) {
        api.createTimetable(CreateTimetableRequest(name.trim(), sessionId, termId)); mutable.value = mutable.value.copy(notice = "Timetable created"); refresh()
    }
    fun openTimetable(id: String) = run {
        ensureRefsNow()
        val detail = api.timetableDetail(id)
        val versions = api.versions(id)
        val selectedVersion = versions.lastOrNull()?.id
        val entries = if (selectedVersion != null) api.entries(id, selectedVersion) else emptyList()
        mutable.value = mutable.value.copy(selected = detail, versions = versions, selectedVersionId = selectedVersion, entries = entries)
    }
    fun selectVersion(versionId: String) = run {
        val t = mutable.value.selected?.id ?: return@run
        mutable.value = mutable.value.copy(selectedVersionId = versionId, entries = api.entries(t, versionId))
    }
    fun createVersion() = run(busy = true) {
        val t = mutable.value.selected?.id ?: return@run
        val v = api.createVersion(t)
        val versions = api.versions(t)
        mutable.value = mutable.value.copy(versions = versions, selectedVersionId = v.id, entries = emptyList(), notice = "Version created")
    }
    fun validateVersion() = run(busy = true) {
        val t = mutable.value.selected?.id ?: return@run
        val v = mutable.value.selectedVersionId ?: return@run
        api.validateVersion(t, v)
        mutable.value = mutable.value.copy(versions = api.versions(t), notice = "Version validated")
    }
    fun publishVersion() = run(busy = true) {
        val t = mutable.value.selected?.id ?: return@run
        val v = mutable.value.selectedVersionId ?: return@run
        api.publishVersion(t, v); mutable.value = mutable.value.copy(notice = "Version published")
        val detail = api.timetableDetail(t)
        val versions = api.versions(t)
        val selectedVersion = versions.lastOrNull { it.status == "PUBLISHED" }?.id ?: v
        val entries = api.entries(t, selectedVersion)
        mutable.value = mutable.value.copy(selected = detail, versions = versions, selectedVersionId = selectedVersion, entries = entries)
        refresh()
    }
    fun addEntry(sectionId: String, subjectId: String, teacherId: String, venueId: String, day: String, startPeriodId: String, endPeriodId: String) = run(busy = true) {
        val t = mutable.value.selected?.id ?: return@run
        val v = mutable.value.selectedVersionId ?: return@run
        api.createEntry(t, v, TimetableEntryRequest(sectionId, subjectId, teacherId, venueId.ifBlank { null }, day, startPeriodId, endPeriodId, null))
        mutable.value = mutable.value.copy(entries = api.entries(t, v), notice = "Entry added")
    }
    fun updateTimetable(name: String) = run(busy = true) {
        val t = mutable.value.selected?.id ?: return@run
        api.updateTimetable(t, UpdateTimetableRequest(name.trim()))
        mutable.value = mutable.value.copy(selected = api.timetableDetail(t), notice = "Timetable renamed")
        refresh()
    }
    fun updateEntry(entryId: String, sectionId: String, subjectId: String, teacherId: String, venueId: String, day: String, startPeriodId: String, endPeriodId: String) = run(busy = true) {
        val t = mutable.value.selected?.id ?: return@run
        val v = mutable.value.selectedVersionId ?: return@run
        api.updateEntry(t, v, entryId, TimetableEntryRequest(sectionId, subjectId, teacherId, venueId.ifBlank { null }, day, startPeriodId, endPeriodId, null))
        mutable.value = mutable.value.copy(entries = api.entries(t, v), notice = "Entry updated")
    }
    fun deleteEntry(entryId: String) = run(busy = true) {
        val t = mutable.value.selected?.id ?: return@run
        val v = mutable.value.selectedVersionId ?: return@run
        api.deleteEntry(t, v, entryId); mutable.value = mutable.value.copy(entries = api.entries(t, v), notice = "Entry removed")
    }
    fun deleteTimetable() = run(busy = true) {
        val t = mutable.value.selected?.id ?: return@run
        api.deleteTimetable(t); mutable.value = mutable.value.copy(selected = null, versions = emptyList(), entries = emptyList(), selectedVersionId = null, notice = "Timetable deleted"); refresh()
    }
    fun closeDetail() { mutable.value = mutable.value.copy(selected = null, versions = emptyList(), entries = emptyList(), selectedVersionId = null) }
    fun clearNotice() { mutable.value = mutable.value.copy(notice = null) }
}
