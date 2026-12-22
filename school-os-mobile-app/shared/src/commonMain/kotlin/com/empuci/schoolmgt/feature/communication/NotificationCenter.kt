package com.empuci.schoolmgt.feature.communication

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.security.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class NotificationCount(val count:Int=0,val known:Boolean=false,val partial:Boolean=false,val loading:Boolean=false)
/** Shared by the bell and notification module. No background push, no role impersonation. */
class NotificationCenter(private val repository:CommunicationRepository,private val session:SessionManager):ViewModel(){
    private val mutable=MutableStateFlow(NotificationCount());val state=mutable.asStateFlow()
    private val acknowledged=mutableSetOf<String>()
    private val unreadIds=mutableSetOf<String>()
    private var job:Job?=null;private var roles=listOf<String>();private var branch:String?=null
    init{viewModelScope.launch{combine(session.state,session.activeBranchId){s,b->(s as? SessionState.SignedIn)?.session to b}.distinctUntilChanged().collect{(user,b)->
        job?.cancel();acknowledged.clear();unreadIds.clear();branch=if(user==null)null else b
        roles=user?.let{PermissionEvaluator.applicableAssignments(it,b).map{a->a.role.name}.distinct()}.orEmpty()
        mutable.value=NotificationCount();if(branch!=null&&roles.isNotEmpty())refresh()
    }}}
    fun confirmedRead(id:String){
        if(acknowledged.add(id)&&unreadIds.remove(id)&&mutable.value.known)mutable.value=mutable.value.copy(count=unreadIds.size)
        refresh()
    }
    fun refresh(){
        if(branch==null||roles.isEmpty())return
        job?.cancel();mutable.value=mutable.value.copy(loading=true)
        val requestBranch=branch
        job=viewModelScope.launch{
            try{
                val fastCount = repository.unreadCount()
                currentCoroutineContext().ensureActive()
                if (fastCount != null && requestBranch == branch) {
                    mutable.value = NotificationCount(fastCount.coerceAtLeast(0), true, false, false)
                    return@launch
                }
                val ids=mutableSetOf<String>();var partial=false;var fetched=0;var succeeded=0
                for(role in roles){
                    if(fetched>=20){partial=true;break}
                    var page=0
                    try { while(true){
                        val result=repository.list(CommTab.INBOX,page,role,false);fetched++;currentCoroutineContext().ensureActive()
                        require(result.page==page){"Unread page mismatch"}
                        succeeded++
                        if(!result.coverageKnown)partial=true
                        ids.addAll(result.rows.filter{!it.read&&(it.branch==null||it.branch==requestBranch)}.map{it.id})
                        if(!result.more)break
                        if(fetched>=20){partial=true;break};page++
                    }}catch(e:CancellationException){throw e}catch(e:Exception){partial=true}
                }
                require(succeeded>0){"Unread notifications unavailable"}
                ids.removeAll(acknowledged)
                if(requestBranch==branch){unreadIds.clear();unreadIds.addAll(ids);mutable.value=NotificationCount(ids.size,true,partial,false)}
            }catch(e:CancellationException){throw e}catch(e:Exception){if(requestBranch==branch)mutable.value=NotificationCount(known=false)}
        }
    }
}
