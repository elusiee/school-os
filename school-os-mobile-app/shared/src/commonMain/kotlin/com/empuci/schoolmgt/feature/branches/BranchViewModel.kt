package com.empuci.schoolmgt.feature.branches

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.security.SessionManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class BranchState(val rows: List<Campus> = emptyList(), val draft: CampusDraft? = null, val original: CampusDraft? = null, val busy: Boolean = false, val error: String? = null, val notice: String? = null)
class BranchViewModel(private val repository: BranchRepository, private val sessions: SessionManager): ViewModel() {
 private val mutable = MutableStateFlow(BranchState()); val state: StateFlow<BranchState> = mutable
 private var job: Job? = null; private var generation = 0
 init { viewModelScope.launch { combine(sessions.state, sessions.activeBranchId) { session, branch -> session to branch }.collect { generation++; job?.cancel(); mutable.value = BranchState(); load() } } }
 private fun run(block: suspend () -> Unit) {
  if(mutable.value.busy) return
  val current = generation
  mutable.value = mutable.value.copy(busy = true, error = null, notice = null)
  job = viewModelScope.launch { try { block() } catch(e: CancellationException) { throw e } catch(e: Exception) { if(current == generation) mutable.value = mutable.value.copy(error = e.message) } finally { if(current == generation) mutable.value = mutable.value.copy(busy = false) } }
 }
 fun load() = run { mutable.value = mutable.value.copy(rows = repository.list()) }
 fun create() { if(!mutable.value.busy) mutable.value = mutable.value.copy(draft = CampusDraft(), original = CampusDraft(), error = null) }
 fun open(id: String) = run { val row = repository.detail(id); val draft = CampusDraft(row.id, row.name, row.address, row.timezone); mutable.value = mutable.value.copy(draft = draft, original = draft) }
 fun edit(draft: CampusDraft) { if(!mutable.value.busy) mutable.value = mutable.value.copy(draft = draft) }
 fun close() { if(!mutable.value.busy) mutable.value = mutable.value.copy(draft = null, original = null) }
 fun save() { val draft = mutable.value.draft ?: return; run {
  val saved = repository.save(draft)
  // Make the new campus the working context so branch-scoped screens open immediately.
  sessions.registerCreatedCampus(saved.id)
  mutable.value = mutable.value.copy(rows = mutable.value.rows.filterNot { it.id == saved.id } + saved,
   draft = null, original = null,
   notice = "Campus saved and selected. Branch screens such as Finance are now available.")
 } }
 fun setDefault(id: String) = run {
  repository.setDefault(id)
  mutable.value = mutable.value.copy(notice = "Main campus updated.")
  load()
 }
 fun archive(id: String) = run {
  repository.delete(id)
  mutable.value = mutable.value.copy(notice = "Campus archived.")
  load()
 }
 fun restore(id: String) = run {
  repository.restore(id)
  mutable.value = mutable.value.copy(notice = "Campus restored.")
  load()
 }
}
