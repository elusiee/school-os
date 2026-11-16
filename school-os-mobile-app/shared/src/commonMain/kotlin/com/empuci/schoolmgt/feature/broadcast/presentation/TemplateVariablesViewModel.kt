package com.empuci.schoolmgt.feature.broadcast.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.feature.broadcast.data.BroadcastHistoryRepository
import com.empuci.schoolmgt.feature.broadcast.data.BroadcastVariableCatalog
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class TemplateVariablesState(val catalog: BroadcastVariableCatalog? = null, val loading: Boolean = false, val error: String? = null,val allowed:Boolean=false)
class TemplateVariablesViewModel(private val repository: BroadcastHistoryRepository, private val session: SessionManager): ViewModel() {
 private val mutable = MutableStateFlow(TemplateVariablesState())
 val state = mutable.asStateFlow()
 private var job: Job? = null
 private var generation = 0
 init { viewModelScope.launch { combine(session.state, session.activeBranchId) { user, branch -> user to branch }.collect {
  generation++; job?.cancel(); mutable.value = TemplateVariablesState(allowed=(session.state.value as? SessionState.SignedIn)?.session?.let{PermissionEvaluator.hasPermissionForMenu(it,session.activeBranchId.value,"ANNOUNCEMENT_PUBLISH")}==true)
 } } }
 fun load() {
  if(mutable.value.loading || session.state.value !is SessionState.SignedIn || session.activeBranchId.value == null) return
  val user=(session.state.value as? SessionState.SignedIn)?.session?:return
  if(!PermissionEvaluator.hasPermissionForMenu(user,session.activeBranchId.value,"ANNOUNCEMENT_PUBLISH"))return
  val token = generation
  mutable.value = TemplateVariablesState(loading = true,allowed=true)
  job = viewModelScope.launch {
   try { val catalog = repository.catalog(); ensureActive(); if(token == generation) mutable.value = TemplateVariablesState(catalog = catalog,allowed=true) }
   catch(e: CancellationException) { throw e }
   catch(e: Exception) { if(token == generation) mutable.value = TemplateVariablesState(error = e.message ?: "Unable to load template variables",allowed=e !is com.empuci.schoolmgt.core.network.SchoolApiHttpException||e.statusCode!=403) }
  }
 }
}
