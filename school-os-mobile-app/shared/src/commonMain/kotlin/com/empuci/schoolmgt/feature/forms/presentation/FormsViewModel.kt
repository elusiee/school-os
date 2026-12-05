package com.empuci.schoolmgt.feature.forms.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.feature.forms.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

data class FormsState(
    val branchId: String? = null,
    val permissions: Set<String> = emptySet(),
    val forms: List<FormSummaryDto> = emptyList(),
    val available: List<FormSummaryDto> = emptyList(),
    val selected: FormDetailDto? = null,
    val answers: Map<String, String> = emptyMap(),
    val submissions: List<SubmissionDto> = emptyList(),
    val selectedSubmission: SubmissionDto? = null,
    val customUser: List<CustomFieldDto> = emptyList(),
    val customStudent: List<CustomFieldDto> = emptyList(),
    val exportCsv: String? = null,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
) { fun can(code:String)=code in permissions }

class FormsViewModel(private val api: FormApi, private val sessionManager: SessionManager): ViewModel() {
    private val mutable = MutableStateFlow(FormsState())
    val state = mutable.asStateFlow()
    private var job: Job? = null
    private var generation = 0
    init { viewModelScope.launch {
        combine(sessionManager.state, sessionManager.activeBranchId){ st, branch ->
            val session = (st as? SessionState.SignedIn)?.session
            branch to session?.let { PermissionEvaluator.visiblePermissionCodes(it, branch).toSet() }.orEmpty()
        }.distinctUntilChanged().collect { (branch, perms) ->
            job?.cancel(); generation++; mutable.value = FormsState(branchId = branch, permissions = perms)
            if (perms.any { it.startsWith("FORM_") || it.contains("USER_") || it.contains("STUDENT_") }) refresh()
        }
    } }

    private fun run(busy:Boolean=false, task:suspend ()->Unit){ if(mutable.value.loading||mutable.value.busy) return; val token=generation; mutable.value=mutable.value.copy(loading=!busy,busy=busy,error=null); job=viewModelScope.launch {
        try{ task() } catch(e:CancellationException){ throw e } catch(e:Exception){ if(token==generation) mutable.value=mutable.value.copy(error=e.message ?: "Request failed") } finally { if(token==generation) mutable.value=mutable.value.copy(loading=false,busy=false) }
    } }

    fun refresh() = run {
        val s = mutable.value
        if (s.can("FORM_VIEW")) mutable.value = mutable.value.copy(forms = api.list())
        if (s.can("FORM_SUBMIT")) mutable.value = mutable.value.copy(available = api.available())
        if (s.can("FORM_VIEW") || s.can("USER_CREATE") || s.can("STUDENT_CREATE")) {
            runCatching { api.userRegistrationFields() }.onSuccess { mutable.value = mutable.value.copy(customUser = it) }
            runCatching { api.studentOnboardingFields() }.onSuccess { mutable.value = mutable.value.copy(customStudent = it) }
        }
    }

    fun openForm(id:String) = run { mutable.value = mutable.value.copy(selected = api.get(id), submissions = if (mutable.value.can("FORM_SUBMISSION_VIEW")) runCatching { api.submissions(id) }.getOrDefault(emptyList()) else emptyList(), answers = emptyMap(), selectedSubmission = null, exportCsv = null) }
    fun openForFill(id:String) = run { mutable.value = mutable.value.copy(selected = api.fill(id), answers = emptyMap(), submissions = emptyList(), selectedSubmission = null, exportCsv = null) }
    fun close() { mutable.value = mutable.value.copy(selected = null, answers = emptyMap(), submissions = emptyList(), selectedSubmission = null, exportCsv = null) }
    fun setAnswer(key:String, value:String){ mutable.value = mutable.value.copy(answers = mutable.value.answers + (key to value)) }
    fun submit() = run(busy=true) {
        val form = mutable.value.selected ?: return@run
        val id = form.id ?: return@run
        val answers = buildJsonObject { mutable.value.answers.forEach { (k,v) -> if(v.isNotBlank()) put(k, JsonPrimitive(v)) } }
        api.submit(id, SubmissionRequest(answers))
        mutable.value = mutable.value.copy(notice = "Form submitted", selected = null, answers = emptyMap())
        refresh()
    }
    fun createForm(title:String, description:String) = run(busy=true) {
        val created = api.create(CreateFormRequest(title.trim(), description.trim().ifBlank { null }))
        mutable.value = mutable.value.copy(notice = "Form created", selected = created)
        refresh()
    }
    fun updateForm(title:String, description:String) = run(busy=true) {
        val id = mutable.value.selected?.id ?: return@run
        mutable.value = mutable.value.copy(selected = api.update(id, UpdateFormRequest(title.trim().ifBlank { null }, description.trim().ifBlank { null })), notice = "Form updated")
        refresh()
    }
    fun deleteForm() = run(busy=true) {
        val id = mutable.value.selected?.id ?: return@run
        api.delete(id)
        mutable.value = mutable.value.copy(selected = null, notice = "Form deleted")
        refresh()
    }
    fun addField(key:String, label:String, type:String, required:Boolean, helpText:String) = run(busy=true) {
        val id = mutable.value.selected?.id ?: return@run
        val fieldKey = key.trim().lowercase().replace(Regex("[^a-z0-9_]+"), "_").trim('_')
        api.addField(id, CreateFieldRequest(fieldKey = fieldKey, label = label.trim(), type = type.trim().ifBlank { "TEXT" }, required = required, helpText = helpText.trim().ifBlank { null }))
        mutable.value = mutable.value.copy(selected = api.get(id), notice = "Field added")
    }
    fun toggleField(fieldId:String, active:Boolean) = run(busy=true) {
        val formId = mutable.value.selected?.id ?: return@run
        if (active) api.activateField(formId, fieldId) else api.deactivateField(formId, fieldId)
        mutable.value = mutable.value.copy(selected = api.get(formId), notice = if (active) "Field activated" else "Field deactivated")
    }
    fun publish() = run(busy=true){ val id=mutable.value.selected?.id ?: return@run; mutable.value=mutable.value.copy(selected=api.publish(id), notice="Form published"); refresh() }
    fun closeForm() = run(busy=true){ val id=mutable.value.selected?.id ?: return@run; mutable.value=mutable.value.copy(selected=api.close(id), notice="Form closed"); refresh() }
    fun openSubmission(submissionId:String) = run {
        val formId = mutable.value.selected?.id ?: return@run
        mutable.value = mutable.value.copy(selectedSubmission = api.submission(formId, submissionId))
    }
    fun exportSubmissions() = run(busy=true) {
        val formId = mutable.value.selected?.id ?: return@run
        mutable.value = mutable.value.copy(exportCsv = api.exportSubmissions(formId), notice = "Submissions export ready")
    }
    fun clearExport(){ mutable.value = mutable.value.copy(exportCsv = null) }
    fun clearNotice(){ mutable.value = mutable.value.copy(notice=null) }
}
