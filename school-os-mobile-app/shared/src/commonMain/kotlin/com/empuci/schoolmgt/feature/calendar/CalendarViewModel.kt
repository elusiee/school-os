package com.empuci.schoolmgt.feature.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.security.*
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class CalendarState(val branch: String? = null, val events: List<SchoolEvent> = emptyList(),
    val loading: Boolean = false, val busy: Boolean = false, val error: String? = null,
    val notice: String? = null, val completed: Int = 0, val denied: Boolean = false,
    val uncertain: Boolean = false)
class CalendarViewModel(private val repository: CalendarRepository, private val session: SessionManager): ViewModel() {
    private val mutable=MutableStateFlow(CalendarState())
    val state=mutable.asStateFlow()
    private var work: Job?=null
    private var generation=0
    init { viewModelScope.launch {
        combine(session.state,session.activeBranchId) { s,b ->
            ((s as? SessionState.SignedIn)?.session) to b
        }.distinctUntilChanged().collect { (user,branch) ->
            work?.cancel();generation++
            mutable.value=CalendarState(branch=if(user!=null)branch else null)
            if(user!=null && branch!=null) refresh()
        }
    } }
    private fun run(write: Boolean=false, block: suspend ()->Unit) {
        val s=mutable.value
        if(s.loading||s.busy)return
        if(session.state.value !is SessionState.SignedIn || s.branch==null || s.branch!=session.activeBranchId.value) {
            mutable.value=s.copy(error="Sign in and select a campus");return
        }
        if(write && (s.denied||s.uncertain))return
        val token=generation
        mutable.value=s.copy(loading=!write,busy=write,error=null)
        work=viewModelScope.launch {
            try { block() }
            catch(e: CancellationException){throw e}
            catch(e: Exception){if(token==generation)mutable.value=mutable.value.copy(error=e.message ?: "Calendar request failed",
                denied=write && e is SchoolApiHttpException && e.statusCode==403,
                uncertain=write && e !is IllegalArgumentException && (e !is SchoolApiHttpException || e.statusCode>=500))}
            finally {if(token==generation)mutable.value=mutable.value.copy(loading=false,busy=false)}
        }
    }
    fun refresh()=run {
        val rows=repository.events(mutable.value.branch!!)
        currentCoroutineContext().ensureActive()
        mutable.value=mutable.value.copy(events=rows.sortedWith(compareBy({it.start},{it.name})),uncertain=false)
    }
    fun save(draft: EventDraft)=run(true) {
        require(draft.valid){"Check the event name and date range"}
        val branch=mutable.value.branch!!
        if(draft.id!=null) require(mutable.value.events.any{it.id==draft.id}){"Event changed; reload the calendar"}
        val result=repository.save(draft,branch)
        currentCoroutineContext().ensureActive()
        val rows=(mutable.value.events.filterNot{it.id==result.id}+result).filter{it.branchId==null||it.branchId==branch}
        mutable.value=mutable.value.copy(events=rows.sortedBy{it.start},completed=mutable.value.completed+1,notice="Event saved")
    }
    fun delete(event: SchoolEvent)=run(true) {
        require(mutable.value.events.any{it.id==event.id}){"Event changed; reload the calendar"}
        repository.delete(event)
        currentCoroutineContext().ensureActive()
        mutable.value=mutable.value.copy(events=mutable.value.events.filterNot{it.id==event.id},
            completed=mutable.value.completed+1,notice="Event deleted")
    }
    fun clearNotice(){mutable.value=mutable.value.copy(notice=null)}
}
