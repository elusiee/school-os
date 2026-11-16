package com.empuci.schoolmgt.feature.gradescales

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.security.SessionManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class GradeScaleState(val rows: List<GradeScale> = emptyList(), val draft: GradeScaleDraft? = null, val original: GradeScaleDraft? = null, val busy: Boolean = false, val error: String? = null, val notice: String? = null)
class GradeScaleViewModel(private val repository: GradeScaleRepository, sessions: SessionManager): ViewModel() {
 private val mutable = MutableStateFlow(GradeScaleState())
 val state: StateFlow<GradeScaleState> = mutable
 private var job: Job? = null
 private var generation = 0
 init { viewModelScope.launch { combine(sessions.state, sessions.activeBranchId) { session, branch -> session to branch }.collect { generation++; job?.cancel(); mutable.value = GradeScaleState(); load() } } }
 private fun run(action: suspend () -> Unit) {
  if(mutable.value.busy) return
  val current = generation
  mutable.value = mutable.value.copy(busy = true, error = null, notice = null)
  job = viewModelScope.launch { try { action() } catch(e: CancellationException) { throw e } catch(e: Exception) { if(current == generation) mutable.value = mutable.value.copy(error = e.message ?: "Unable to complete the request.") } finally { if(current == generation) mutable.value = mutable.value.copy(busy = false) } }
 }
 fun load() = run { mutable.value = mutable.value.copy(rows = repository.list()) }
 fun create() { if(!mutable.value.busy) mutable.value = mutable.value.copy(draft = GradeScaleDraft(), original = GradeScaleDraft(), error = null) }
 fun open(id: String) = run { val draft = repository.detail(id).draft(); mutable.value = mutable.value.copy(draft = draft, original = draft) }
 fun edit(value: GradeScaleDraft) { if(!mutable.value.busy) mutable.value = mutable.value.copy(draft = value, error = null) }
 fun close() { if(!mutable.value.busy) mutable.value = mutable.value.copy(draft = null, original = null) }
 fun save() {
  val draft = mutable.value.draft ?: return
  if(draft.error() != null) return
  run {
   val saved = repository.save(draft)
   mutable.value = mutable.value.copy(rows = mutable.value.rows.filterNot { it.id == saved.id } + saved, draft = null, original = null, notice = "Grade scale saved.")
  }
 }
 fun delete(id: String) = run {
  repository.delete(id)
  mutable.value = mutable.value.copy(rows = mutable.value.rows.filterNot { it.id == id }, notice = "Grade scale deleted.")
 }
}
