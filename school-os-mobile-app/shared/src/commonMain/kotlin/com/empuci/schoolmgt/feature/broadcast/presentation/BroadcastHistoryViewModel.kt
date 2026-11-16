package com.empuci.schoolmgt.feature.broadcast.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.security.*
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import com.empuci.schoolmgt.feature.broadcast.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class BroadcastHistoryState(val page:BroadcastHistoryPage?=null,val detail:BroadcastHistoryItem?=null,val variables:List<BroadcastVariable>?=null,
 val deliveries:List<BroadcastDelivery>?=null,val filter:BroadcastFilter=BroadcastFilter.ALL,val allowed:Boolean=false,val canPublish:Boolean=false,
 val busy:Boolean=false,val error:String?=null,val notice:String?=null,val uncertain:Boolean=false)
class BroadcastHistoryViewModel(private val repository:BroadcastHistoryRepository,private val sessions:SessionManager):ViewModel(){
 private val mutable=MutableStateFlow(BroadcastHistoryState());val state=mutable.asStateFlow()
 private var job:Job?=null;private var identity:String?=null;private var generation=0;private var detailRevision=0
 private fun permission(code:String):Boolean {
  val user=(sessions.state.value as? SessionState.SignedIn)?.session?:return false
  return sessions.activeBranchId.value!=null&&PermissionEvaluator.hasPermissionForMenu(user,sessions.activeBranchId.value,code)
 }
 init{viewModelScope.launch{combine(sessions.state,sessions.activeBranchId){s,b->s to b}.collect{
  val user=(sessions.state.value as? SessionState.SignedIn)?.session
  val next=user?.let{"${it.schoolSlug}:${it.user.id}:${sessions.activeBranchId.value}"}
  if(next==identity&&next!=null){mutable.value=mutable.value.copy(allowed=permission("ANNOUNCEMENT_VIEW"),canPublish=permission("ANNOUNCEMENT_PUBLISH"),detail=if(permission("ANNOUNCEMENT_VIEW"))mutable.value.detail else null);return@collect}
  identity=next;generation++;job?.cancel();mutable.value=BroadcastHistoryState(allowed=permission("ANNOUNCEMENT_VIEW"),canPublish=permission("ANNOUNCEMENT_PUBLISH"));if(mutable.value.allowed)load(0)
 }}}
 private suspend fun failure(e:Exception,write:Boolean,id:String?){
  val code=(e as? SchoolApiHttpException)?.statusCode
  if(code==409&&id!=null){
   val fresh=try{repository.detail(id)}catch(cancel:CancellationException){throw cancel}catch(_:Exception){null}
   currentCoroutineContext().ensureActive()
   mutable.value=mutable.value.copy(detail=fresh?:mutable.value.detail,error="${e.message.orEmpty()} Current status: ${fresh?.status?.label?:"unavailable; refresh details"}.",uncertain=false)
  }else mutable.value=mutable.value.copy(error=e.message?:"Unable to complete request",detail=if(code==404)null else mutable.value.detail,
   allowed=if(code==403&&!write)false else mutable.value.allowed,canPublish=if(code==403&&write)false else mutable.value.canPublish,
   uncertain=write&&e !is IllegalArgumentException&&(e !is SchoolApiHttpException||e.statusCode>=500))
 }
 private fun run(publish:Boolean=false,mutation:Boolean=false,block:suspend ()->Unit){
  val s=mutable.value
  if(s.busy||!(if(publish)s.canPublish&&permission("ANNOUNCEMENT_PUBLISH")else s.allowed&&permission("ANNOUNCEMENT_VIEW"))||(mutation&&s.uncertain))return
  detailRevision++;val token=generation;val id=s.detail?.id;mutable.value=s.copy(busy=true,error=null,notice=null)
  job=viewModelScope.launch{try{block()}catch(e:CancellationException){throw e}catch(e:Exception){if(token==generation)failure(e,publish,id)}finally{if(token==generation)mutable.value=mutable.value.copy(busy=false)}}
 }
 fun load(page:Int)=run{val result=repository.filteredPage(page,mutable.value.filter);currentCoroutineContext().ensureActive();mutable.value=mutable.value.copy(page=result)}
 fun filter(filter:BroadcastFilter){if(mutable.value.busy)return;mutable.value=mutable.value.copy(filter=filter,page=null);load(0)}
 fun open(id:String)=run{val result=repository.detail(id);currentCoroutineContext().ensureActive();mutable.value=mutable.value.copy(detail=result,deliveries=null,uncertain=false);loadReport(result)}
 private suspend fun loadReport(row:BroadcastHistoryItem){
  if(!row.status.hasReport||!mutable.value.canPublish)return
  try{val result=repository.deliveries(row.id);currentCoroutineContext().ensureActive();if(mutable.value.detail?.id==row.id)mutable.value=mutable.value.copy(deliveries=result)}
  catch(e:CancellationException){throw e}catch(e:Exception){mutable.value=mutable.value.copy(error=e.message,canPublish=if(e is SchoolApiHttpException&&e.statusCode==403)false else mutable.value.canPublish)}
 }
 /** Invoked by a lifecycle-bound effect, never a background ViewModel polling job. */
 suspend fun pollDetail(id:String){
  while(currentCoroutineContext().isActive&&mutable.value.detail?.id==id&&mutable.value.detail?.status?.active==true&&mutable.value.allowed){
   delay(5_000)
   if(mutable.value.busy||!permission("ANNOUNCEMENT_VIEW"))continue
   val revision=detailRevision
   try{val row=repository.detail(id);currentCoroutineContext().ensureActive();if(mutable.value.detail?.id!=id)return;if(detailRevision!=revision)continue
    mutable.value=mutable.value.copy(detail=row);if(!row.status.active){loadReport(row);return}
   }catch(e:CancellationException){throw e}catch(e:Exception){if(mutable.value.detail?.id!=id||detailRevision!=revision)continue;failure(e,false,id);if(e is SchoolApiHttpException&&e.statusCode in listOf(403,404))return;delay(10_000)}
  }
 }
 fun catalog()=run(publish=true){val result=repository.variables();currentCoroutineContext().ensureActive();mutable.value=mutable.value.copy(variables=result)}
 fun deliveries(){val row=mutable.value.detail?:return;if(row.status.hasReport)run(publish=true){loadReport(row)}}
 fun action(action:String){
  val row=mutable.value.detail?:return
  if(action=="retry"&&!row.canRetry)return
  if(action in listOf("send","delete")&&!row.canEdit)return
  require(action in listOf("send","retry","delete"))
  run(publish=true,mutation=true){
   if(action=="delete"){repository.delete(row.id);currentCoroutineContext().ensureActive();mutable.value=mutable.value.copy(detail=null,deliveries=null,notice="Draft deleted")}
   else{val result=repository.action(row.id,action);currentCoroutineContext().ensureActive();mutable.value=mutable.value.copy(detail=result,deliveries=null,notice="Queued for sending")}
  }
 }
 fun close(){if(!mutable.value.busy){detailRevision++;mutable.value=mutable.value.copy(detail=null,variables=null,deliveries=null);load(0)}}
}
