package com.empuci.schoolmgt.feature.forms.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.feature.forms.data.*
import com.empuci.schoolmgt.feature.reports.ReportFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

data class FormsState(
    val branchId: String? = null,
    val schoolSlug: String? = null,
    val permissions: Set<String> = emptySet(),
    val forms: List<FormSummaryDto> = emptyList(),
    val available: List<FormSummaryDto> = emptyList(),
    val audienceRoles: List<FormRoleSummaryDto> = emptyList(),
    val selected: FormDetailDto? = null,
    val filling: Boolean = false,
    val answers: Map<String, JsonElement> = emptyMap(),
    val fieldErrors: Map<String, String> = emptyMap(),
    val customUserForm: FormDetailDto? = null,
    val customStudentForm: FormDetailDto? = null,
    val submissionFormId: String? = null,
    val submissions: List<SubmissionDto> = emptyList(),
    val submissionPage: Int = 0,
    val submissionPages: Int = 0,
    val selectedSubmission: SubmissionDto? = null,
    val exportFile: ReportFile? = null,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
) {
    fun can(code: String) = code in permissions
    val canEditSelectedFields get() = can("FORM_UPDATE") && selected?.isArchived == false
    val canEditSelectedDetails get() = can("FORM_UPDATE") && selected?.isBuiltIn == false && selected?.isArchived == false
    val activeFieldCount get() = activeFields(selected?.fields.orEmpty()).size
}

class FormsViewModel(private val api: FormApi, private val sessionManager: SessionManager) : ViewModel() {
    private val mutable = MutableStateFlow(FormsState())
    val state: StateFlow<FormsState> = mutable.asStateFlow()
    private var job: Job? = null
    private var generation = 0

    init {
        viewModelScope.launch {
            combine(sessionManager.state, sessionManager.activeBranchId) { st, branch ->
                val session = (st as? SessionState.SignedIn)?.session
                Triple(branch, session?.let { PermissionEvaluator.visiblePermissionCodes(it, branch).toSet() }.orEmpty(), session?.schoolSlug)
            }.distinctUntilChanged().collect { (branch, perms, slug) ->
                job?.cancel()
                generation++
                mutable.value = FormsState(branchId = branch, permissions = perms, schoolSlug = slug)
                if (perms.any { it.startsWith("FORM_") || it.contains("USER_") || it.contains("STUDENT_") || it.contains("STAFF_") }) refresh()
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

    private suspend fun loadCustomForms() {
        val s = mutable.value
        if (s.can("FORM_VIEW") || s.can("USER_CREATE") || s.can("USER_UPDATE") || s.can("STAFF_CREATE") || s.can("STAFF_UPDATE")) {
            runCatching { api.userRegistrationForm() }
                .onSuccess { mutable.value = mutable.value.copy(customUserForm = it) }
                .onFailure { mutable.value = mutable.value.copy(error = it.message ?: "Could not load user registration fields") }
        }
        if (s.can("FORM_VIEW") || s.can("STUDENT_CREATE") || s.can("STUDENT_UPDATE")) {
            runCatching { api.studentOnboardingForm() }
                .onSuccess { mutable.value = mutable.value.copy(customStudentForm = it) }
                .onFailure { mutable.value = mutable.value.copy(error = it.message ?: "Could not load student onboarding fields") }
        }
    }

    fun refresh() = run {
        val s = mutable.value
        if (s.can("FORM_VIEW")) mutable.value = mutable.value.copy(forms = api.list())
        if (s.can("FORM_VIEW") || s.can("FORM_CREATE") || s.can("FORM_UPDATE")) {
            mutable.value = mutable.value.copy(audienceRoles = api.audienceRoleSummaries())
        }
        if (s.can("FORM_SUBMIT")) mutable.value = mutable.value.copy(available = api.available())
        loadCustomForms()
    }

    fun clearNotice() { mutable.value = mutable.value.copy(notice = null) }
    fun clearError() { mutable.value = mutable.value.copy(error = null) }
    fun clearFieldErrors() { mutable.value = mutable.value.copy(fieldErrors = emptyMap()) }
    fun clearExport() { mutable.value = mutable.value.copy(exportFile = null) }

    // ------------------------------------------------------------------ open / fill

    fun openForm(id: String) = run {
        mutable.value = mutable.value.copy(
            selected = api.get(id), filling = false, answers = emptyMap(), fieldErrors = emptyMap(),
            submissionFormId = null, submissions = emptyList(), selectedSubmission = null, exportFile = null
        )
    }

    fun openForFill(id: String) = run {
        mutable.value = mutable.value.copy(
            selected = api.fill(id), filling = true, answers = emptyMap(), fieldErrors = emptyMap(),
            submissionFormId = null, submissions = emptyList(), selectedSubmission = null, exportFile = null
        )
    }

    fun close() {
        mutable.value = mutable.value.copy(
            selected = null, filling = false, answers = emptyMap(), fieldErrors = emptyMap(),
            submissionFormId = null, submissions = emptyList(), selectedSubmission = null, exportFile = null
        )
    }

    fun setAnswer(key: String, value: String) { mutable.value = mutable.value.copy(answers = mutable.value.answers + (key to JsonPrimitive(value))) }
    fun setBooleanAnswer(key: String, value: Boolean) { mutable.value = mutable.value.copy(answers = mutable.value.answers + (key to JsonPrimitive(value))) }
    fun clearAnswer(key: String) { mutable.value = mutable.value.copy(answers = mutable.value.answers - key) }

    fun toggleMultiAnswer(key: String, option: String) {
        val current = (mutable.value.answers[key] as? JsonArray)?.map { (it as? JsonPrimitive)?.content.orEmpty() }.orEmpty()
        val next = if (option in current) current - option else current + option
        val value = if (next.isEmpty()) null else JsonArray(next.map { JsonPrimitive(it) })
        val answers = mutable.value.answers.toMutableMap()
        if (value == null) answers.remove(key) else answers[key] = value
        mutable.value = mutable.value.copy(answers = answers)
    }

    fun submit() = run(busy = true) {
        val form = mutable.value.selected ?: return@run
        val id = form.id ?: return@run
        val fields = activeFields(form.fields)
        val errors = mutableMapOf<String, String>()
        for (field in fields) {
            val raw = mutable.value.answers[field.key]
            val empty = raw == null || (raw is JsonPrimitive && raw.content.isBlank()) || (raw is JsonArray && raw.isEmpty())
            if (field.type == "NUMBER" && !empty && (raw as? JsonPrimitive)?.content?.toDoubleOrNull() == null) {
                errors[field.key] = "Enter a number."
            } else if (field.required && empty) {
                errors[field.key] = "This field is required."
            }
        }
        if (errors.isNotEmpty()) {
            mutable.value = mutable.value.copy(fieldErrors = errors, notice = "Some answers need your attention.")
            return@run
        }
        val payload = buildJsonObject { fields.forEach { field -> mutable.value.answers[field.key]?.let { put(field.key, it) } } }
        api.submit(id, SubmissionRequest(payload))
        mutable.value = mutable.value.copy(notice = "Form submitted", filling = false, selected = null, answers = emptyMap(), fieldErrors = emptyMap())
        refreshListsQuietly()
    }

    // ------------------------------------------------------------------ form details

    fun createForm(
        title: String, description: String, opensAt: String, closesAt: String, allowMultiple: Boolean,
        accessMode: String = "PRIVATE", audienceMode: String = "ALL", targetRoleIds: List<String> = emptyList()
    ) = run(busy = true) {
        val created = api.create(CreateFormRequest(
            title.trim(), description.trim().ifBlank { null }, opensAt.trim().ifBlank { null }, closesAt.trim().ifBlank { null },
            allowMultiple, accessMode, if (accessMode == "PRIVATE") audienceMode else null,
            if (accessMode == "PRIVATE" && audienceMode == "SELECTED") targetRoleIds else emptyList()
        ))
        mutable.value = mutable.value.copy(selected = created, notice = "Form created")
        refreshListsQuietly()
    }

    fun updateFormDetails(
        title: String, description: String, opensAt: String, closesAt: String, allowMultiple: Boolean,
        accessMode: String = "PRIVATE", audienceMode: String = "ALL", targetRoleIds: List<String> = emptyList()
    ) = run(busy = true) {
        val id = mutable.value.selected?.id ?: return@run
        val updated = api.update(id, UpdateFormRequest(
            title.trim(), description.trim().ifBlank { null }, opensAt.trim().ifBlank { null }, closesAt.trim().ifBlank { null },
            allowMultiple, accessMode, if (accessMode == "PRIVATE") audienceMode else null,
            if (accessMode == "PRIVATE" && audienceMode == "SELECTED") targetRoleIds else emptyList()
        ))
        mutable.value = mutable.value.copy(selected = updated, notice = "Form details saved")
        refreshListsQuietly()
    }

    fun publish() = run(busy = true) {
        val id = mutable.value.selected?.id ?: return@run
        mutable.value = mutable.value.copy(selected = api.publish(id), notice = "Form published")
        refreshListsQuietly()
    }

    fun closeForm() = run(busy = true) {
        val id = mutable.value.selected?.id ?: return@run
        mutable.value = mutable.value.copy(selected = api.close(id), notice = "Form closed")
        refreshListsQuietly()
    }

    fun archive() = run(busy = true) {
        val id = mutable.value.selected?.id ?: return@run
        api.delete(id)
        mutable.value = mutable.value.copy(selected = null, notice = "Form archived")
        refreshListsQuietly()
    }

    // ------------------------------------------------------------------ fields (forms + built-in custom fields)

    private suspend fun reloadForm(formId: String) {
        when (formId) {
            mutable.value.customUserForm?.id -> mutable.value = mutable.value.copy(customUserForm = api.userRegistrationForm())
            mutable.value.customStudentForm?.id -> mutable.value = mutable.value.copy(customStudentForm = api.studentOnboardingForm())
            else -> mutable.value = mutable.value.copy(selected = api.get(formId))
        }
        refreshListsQuietly()
    }

    private suspend fun refreshListsQuietly() {
        if (mutable.value.can("FORM_VIEW")) runCatching { api.list() }.onSuccess { mutable.value = mutable.value.copy(forms = it) }
        if (mutable.value.can("FORM_SUBMIT")) runCatching { api.available() }.onSuccess { mutable.value = mutable.value.copy(available = it) }
    }

    fun addField(formId: String, draft: FieldDraft) = run(busy = true) {
        val current = fieldsOf(formId)
        api.addField(formId, CreateFieldRequest(
            fieldKey = draft.key.trim().lowercase(),
            label = draft.label.trim(),
            type = draft.type,
            required = draft.required,
            sensitive = draft.sensitive,
            helpText = draft.helpText.trim().ifBlank { null },
            sortOrder = (current.maxOfOrNull { it.sortOrder } ?: -1) + 1,
            minLength = draftInt(draft.minLength),
            maxLength = draftInt(draft.maxLength),
            minValue = draftDouble(draft.minValue),
            maxValue = draftDouble(draft.maxValue),
            pattern = draft.pattern.trim().ifBlank { null },
            options = if (needsOptions(draft.type)) draftOptions(draft) else null,
        ))
        reloadForm(formId)
        mutable.value = mutable.value.copy(notice = "Field added")
    }

    fun updateField(formId: String, fieldId: String, draft: FieldDraft) = run(busy = true) {
        api.updateField(formId, fieldId, UpdateFieldRequest(
            label = draft.label.trim(),
            helpText = draft.helpText.trim().ifBlank { null },
            required = draft.required,
            sensitive = draft.sensitive,
            minLength = draftInt(draft.minLength),
            maxLength = draftInt(draft.maxLength),
            minValue = draftDouble(draft.minValue),
            maxValue = draftDouble(draft.maxValue),
            pattern = draft.pattern.trim().ifBlank { null },
            options = if (needsOptions(draft.type)) draftOptions(draft) else null,
        ))
        reloadForm(formId)
        mutable.value = mutable.value.copy(notice = "Field saved")
    }

    fun toggleField(formId: String, fieldId: String, active: Boolean) = run(busy = true) {
        if (active) api.activateField(formId, fieldId) else api.deactivateField(formId, fieldId)
        reloadForm(formId)
        mutable.value = mutable.value.copy(notice = if (active) "Field activated" else "Field deactivated")
    }

    fun moveField(formId: String, fieldId: String, delta: Int) = run(busy = true) {
        val list = sortedFields(fieldsOf(formId)).toMutableList()
        val index = list.indexOfFirst { it.id == fieldId }
        val target = index + delta
        if (index < 0 || target < 0 || target >= list.size) return@run
        val moved = list.removeAt(index)
        list.add(target, moved)
        api.reorderFields(formId, FieldOrderRequest(list.mapNotNull { it.id }))
        reloadForm(formId)
        mutable.value = mutable.value.copy(notice = "Field order saved")
    }

    private fun fieldsOf(formId: String): List<FieldDto> = when (formId) {
        mutable.value.customUserForm?.id -> mutable.value.customUserForm?.fields.orEmpty()
        mutable.value.customStudentForm?.id -> mutable.value.customStudentForm?.fields.orEmpty()
        else -> mutable.value.selected?.fields.orEmpty()
    }

    // ------------------------------------------------------------------ submissions

    fun openSubmissions(formId: String, page: Int = 0) = run {
        val result = api.submissions(formId, page, 20)
        mutable.value = mutable.value.copy(
            submissionFormId = formId, submissions = result.content, submissionPage = result.number,
            submissionPages = result.totalPages, selectedSubmission = null, exportFile = null
        )
    }

    fun closeSubmissions() {
        mutable.value = mutable.value.copy(submissionFormId = null, submissions = emptyList(), selectedSubmission = null)
    }

    fun openSubmission(submissionId: String) = run {
        val formId = mutable.value.submissionFormId ?: return@run
        mutable.value = mutable.value.copy(selectedSubmission = api.submission(formId, submissionId))
    }

    fun closeSubmission() { mutable.value = mutable.value.copy(selectedSubmission = null) }

    fun exportSubmissions(formId: String) = run(busy = true) {
        val bytes = api.exportSubmissions(formId)
        mutable.value = mutable.value.copy(
            exportFile = ReportFile("form-responses.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes),
            notice = "Responses export ready"
        )
    }
}
