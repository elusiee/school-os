package com.empuci.schoolmgt.feature.broadcast.presentation
import androidx.lifecycle.*
import com.empuci.schoolmgt.core.security.*
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import com.empuci.schoolmgt.feature.broadcast.domain.*
import com.empuci.schoolmgt.feature.broadcast.data.*
import com.empuci.schoolmgt.feature.communication.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.time.Clock

data class AnnouncementBroadcastState(val branch:String?=null,val allowed:Boolean=false,val userView:Boolean=false,val draft:ComposeBroadcastDraft=ComposeBroadcastDraft(),val step:Int=0,val busy:Boolean=false,val loadingUsers:Boolean=false,val users:List<CommChoice> = emptyList(),val userPage:Int=0,val userMore:Boolean=false,val peopleLoaded:Boolean=false,val peopleError:String?=null,val error:String?=null,val notice:String?=null,val uncertain:Boolean=false,val editingId:String?=null,val replacement:Boolean=false,val openHistoryId:String?=null,val attachmentBusy:Boolean=false,
 val savedAttachments:List<BroadcastSavedAttachment> = emptyList(),val downloadedAttachment:BroadcastAttachmentDownload?=null,val restoreFailed:Boolean=false)
@OptIn(kotlin.time.ExperimentalTime::class)
class AnnouncementBroadcastViewModel(private val repository:AnnouncementBroadcastRepository,private val session:SessionManager,private val history:BroadcastHistoryRepository):ViewModel(){
 private var activeIdentity:String?=null
 private val mutable=MutableStateFlow(AnnouncementBroadcastState());val state=mutable.asStateFlow();private var sendJob:Job?=null;private var peopleJob:Job?=null;private var generation=0
 init{viewModelScope.launch{combine(session.state,session.activeBranchId){s,b->(s as? SessionState.SignedIn)?.session to b}.distinctUntilChanged().collect{(u,b)->
  val identity=u?.let{"${it.schoolSlug}:${it.user.id}:$b"}
  if(identity==activeIdentity&&identity!=null){
   mutable.value=mutable.value.copy(allowed=PermissionEvaluator.hasPermissionForMenu(u!!,b,"ANNOUNCEMENT_PUBLISH"),userView=PermissionEvaluator.hasPermissionForMenu(u,b,"USER_VIEW"));return@collect
  }
  activeIdentity=identity;generation++;sendJob?.cancel();peopleJob?.cancel();val allowed=u!=null&&b!=null&&PermissionEvaluator.hasPermissionForMenu(u,b,"ANNOUNCEMENT_PUBLISH")
  val branchName=u?.user?.assignments?.mapNotNull{it.scope.branch}?.firstOrNull{it.id==b}?.name.orEmpty()
  mutable.value=AnnouncementBroadcastState(branch=b,allowed=allowed,userView=allowed&&PermissionEvaluator.hasPermissionForMenu(u!!,b,"USER_VIEW"),draft=ComposeBroadcastDraft(values=mapOf("branchName" to branchName,"broadcastTime" to Clock.System.now().toString().let{readableBroadcastDate(it.take(10))+" at "+readableBroadcastTime(it.substring(11,16))+" UTC"})))
 }}}
 fun attachmentBusy(value:Boolean){mutable.value=mutable.value.copy(attachmentBusy=value)}
 fun newDraft(){if(!mutable.value.busy)mutable.value=mutable.value.copy(draft=ComposeBroadcastDraft(),editingId=null,replacement=false,error=null,uncertain=false,step=0,savedAttachments=emptyList(),downloadedAttachment=null,restoreFailed=false)}
 fun historyOpened(){mutable.value=mutable.value.copy(openHistoryId=null)}
 fun deleteDraft(){
  val s=mutable.value;val id=s.editingId?:return;if(!s.allowed||s.busy||s.attachmentBusy||s.uncertain)return
  val token=generation;mutable.value=s.copy(busy=true,error=null)
  sendJob=viewModelScope.launch{
   try{history.delete(id);ensureActive();if(token==generation){mutable.value=mutable.value.copy(draft=ComposeBroadcastDraft(),editingId=null,replacement=false,savedAttachments=emptyList(),downloadedAttachment=null,notice="Draft deleted")}}
   catch(e:CancellationException){throw e}catch(e:Exception){
    val fresh=if(e is SchoolApiHttpException&&e.statusCode==409)try{history.detail(id)}catch(cancel:CancellationException){throw cancel}catch(_:Exception){null}else null
    ensureActive();if(token==generation)mutable.value=mutable.value.copy(error=e.message+if(fresh!=null)" Current status: ${fresh.status.label}."else "",allowed=if(e is SchoolApiHttpException&&e.statusCode==403)false else mutable.value.allowed,uncertain=e !is SchoolApiHttpException||e.statusCode==409||e.statusCode>=500)
   }finally{if(token==generation)mutable.value=mutable.value.copy(busy=false)}
  }
 }
 fun edit(draft:ComposeBroadcastDraft){val s=mutable.value;if(s.allowed&&!s.busy&&!s.uncertain&&!s.restoreFailed)mutable.value=s.copy(draft=draft,error=null,notice=null)}
 fun step(value:Int){val s=mutable.value;if(s.busy||s.attachmentBusy||s.restoreFailed||!s.allowed)return;if(value>s.step&&!(if(s.step==0)s.draft.audienceValid else s.draft.messageValid))return;mutable.value=s.copy(step=value.coerceIn(0,2))}
 fun loadUsers(more:Boolean=false){val s=mutable.value;if(!s.allowed||!s.userView||s.draft.channel==BroadcastChannel.IN_APP||s.busy||s.loadingUsers||(more&&!s.userMore))return
  peopleJob?.cancel();val token=generation;val page=if(more)s.userPage+1 else 0;mutable.value=s.copy(loadingUsers=true,peopleError=null)
  peopleJob=viewModelScope.launch{try{val r=repository.users("",page);ensureActive();require(r.page==page){"The server repeated a users page"};if(token==generation)mutable.value=mutable.value.copy(users=if(more)(s.users+r.rows).distinctBy{it.id}else r.rows.distinctBy{it.id},userPage=page,userMore=r.more,peopleLoaded=true,draft=mutable.value.draft.let{d->d.copy(audience=d.audience.copy(users=d.audience.users.mapValues{(id,label)->r.rows.firstOrNull{it.id==id}?.label?:label}))})}catch(e:CancellationException){throw e}catch(e:Exception){if(token==generation)mutable.value=mutable.value.copy(peopleError=e.message?:"Unable to load users",users=if(e is SchoolApiHttpException&&e.statusCode==403)emptyList()else mutable.value.users,userMore=if(e is SchoolApiHttpException&&e.statusCode==403)false else mutable.value.userMore,userView=if(e is SchoolApiHttpException&&e.statusCode==403)false else mutable.value.userView)}finally{if(token==generation)mutable.value=mutable.value.copy(loadingUsers=false)}}
 }
 fun toggleUser(id:String){val s=mutable.value;if(!s.allowed||!s.userView||s.busy||s.uncertain||s.draft.channel==BroadcastChannel.IN_APP)return
  val row=s.users.firstOrNull{it.id==id};val users=s.draft.audience.users
  if(id !in users&&row==null)return
  edit(s.draft.copy(audience=s.draft.audience.copy(users=if(id in users)users-id else users+(id to row!!.label))))
 }
 fun beginEdit(row:BroadcastHistoryItem) { restoreDraft(row.id) }
 fun reloadDraft(){mutable.value.editingId?.let{restoreDraft(it)}}
 private fun restoreDraft(id:String){
  val s=mutable.value;if(!s.allowed||s.busy||s.attachmentBusy)return
  val token=generation;peopleJob?.cancel()
  mutable.value=s.copy(editingId=id,draft=ComposeBroadcastDraft(),savedAttachments=emptyList(),downloadedAttachment=null,step=0,busy=true,replacement=false,restoreFailed=false,loadingUsers=false,error=null,notice="Loading saved draft…",uncertain=false)
  sendJob=viewModelScope.launch{
   try{
    val row=history.detail(id);ensureActive()
    require(row.canEdit){"This announcement is ${row.status.label} and can no longer be edited."}
    val restored=restoreBroadcastDraft(row.channel,row.recipients,row.title,row.message,row.plainTextMessage,row.emailTemplateName,row.templateVariables,row.customVariables)
    val local=row.scheduledFor?.let{utcIsoToLocalDateTime(it.toString(),deviceTimeZoneId())}
    val draft=if(local!=null)restored.copy(scheduleOn=true,scheduleDate=local.substringBefore(' '),scheduleTime=local.substringAfter(' '))else restored
    if(token==generation)mutable.value=mutable.value.copy(draft=draft,savedAttachments=row.attachments,notice="Draft restored from the server. Text is shown as saved, including any rendered placeholders.")
   }catch(e:CancellationException){throw e}catch(e:Exception){if(token==generation)mutable.value=mutable.value.copy(error=e.message?:"Unable to restore this draft",restoreFailed=true,notice=null,allowed=if(e is SchoolApiHttpException&&e.statusCode==403)false else mutable.value.allowed)}
   finally{if(token==generation)mutable.value=mutable.value.copy(busy=false)}
  }
 }
 fun addAttachment(name:String,mime:String,bytes:ByteArray){
  val s=mutable.value;if(!s.allowed||s.busy||s.uncertain||s.restoreFailed)return
  try{require(s.savedAttachments.size+s.draft.attachments.orEmpty().size<5){"A broadcast can contain at most 5 files"}
   val file=broadcastAttachment(name,mime,bytes)
   mutable.value=s.copy(draft=s.draft.copy(attachments=s.draft.attachments.orEmpty()+file),error=null)
  }catch(e:Exception){mutable.value=s.copy(error=e.message)}
 }
 fun fileError(message:String){mutable.value=mutable.value.copy(error=message)}
 fun fileNotice(message:String){mutable.value=mutable.value.copy(notice=message)}
 fun closeDownloadedAttachment(){if(!mutable.value.attachmentBusy)mutable.value=mutable.value.copy(downloadedAttachment=null)}
 fun downloadAttachment(attachmentId:String)=savedAttachmentAction(attachmentId,false)
 fun removeSavedAttachment(attachmentId:String)=savedAttachmentAction(attachmentId,true)
 private fun savedAttachmentAction(attachmentId:String,delete:Boolean){
  val s=mutable.value;val id=s.editingId?:return
  if(!s.allowed||s.busy||s.attachmentBusy||s.uncertain||s.restoreFailed)return
  val file=s.savedAttachments.firstOrNull{it.id==attachmentId}?:return
  val token=generation;mutable.value=s.copy(busy=true,error=null,notice=null)
  sendJob=viewModelScope.launch{
   try{
    if(delete){history.deleteAttachment(id,attachmentId);ensureActive();if(token==generation)mutable.value=mutable.value.copy(savedAttachments=mutable.value.savedAttachments.filter{it.id!=attachmentId},downloadedAttachment=null,notice="Attachment removed from the saved draft")}
    else{val bytes=history.attachment(id,attachmentId);ensureActive();if(token==generation)mutable.value=mutable.value.copy(downloadedAttachment=BroadcastAttachmentDownload(file,bytes))}
   }catch(e:CancellationException){throw e}catch(e:Exception){
    val fresh=if(e is SchoolApiHttpException&&e.statusCode in listOf(404,409))try{history.detail(id)}catch(cancel:CancellationException){throw cancel}catch(_:Exception){null}else null
    ensureActive();if(token==generation)mutable.value=mutable.value.copy(
     error=e.message.orEmpty()+(if(fresh!=null)" Current status: ${fresh.status.label}."else ""),
     savedAttachments=fresh?.attachments?:mutable.value.savedAttachments,
     allowed=if(e is SchoolApiHttpException&&e.statusCode==403)false else mutable.value.allowed,
     uncertain=(e is SchoolApiHttpException&&e.statusCode==409)||(delete&&(e !is SchoolApiHttpException||e.statusCode>=500)),
     restoreFailed=(fresh!=null&&!fresh.canEdit)||(e is SchoolApiHttpException&&e.statusCode==404&&fresh==null))
   }finally{if(token==generation)mutable.value=mutable.value.copy(busy=false)}
  }
 }
 fun send(action:String="SEND_NOW"){val s=mutable.value;val user=(session.state.value as? SessionState.SignedIn)?.session
  if(!s.allowed||s.busy||s.attachmentBusy||s.uncertain||s.restoreFailed||s.savedAttachments.size+s.draft.attachments.orEmpty().size>5||!(if(action=="SAVE_DRAFT")s.draft.draftValid else s.draft.valid)||user==null||session.activeBranchId.value!=s.branch||!PermissionEvaluator.hasPermissionForMenu(user,s.branch,"ANNOUNCEMENT_PUBLISH"))return
  require(action in listOf("SEND_NOW","SAVE_DRAFT"));
  val token=generation;mutable.value=s.copy(busy=true,error=null,notice=null)
  sendJob=viewModelScope.launch{var submitted=false;try{
   // Only upload a replacement list when new files exist. Otherwise omit it.
   val draft=if(s.editingId!=null&&s.draft.channel.email&&!s.draft.attachments.isNullOrEmpty()){
    val kept=s.savedAttachments.map{file->
     val bytes=history.attachment(s.editingId,file.id);ensureActive()
     broadcastAttachment(file.fileName,file.contentType,bytes)
    }
    s.draft.copy(attachments=kept+s.draft.attachments.orEmpty())
   }else if(s.editingId!=null)s.draft.copy(attachments=null)else s.draft
   submitted=true
   val id=if(s.editingId!=null)history.update(s.editingId,draft,action).id else repository.send(draft,action)
   ensureActive();if(token==generation){   mutable.value=mutable.value.copy(draft=ComposeBroadcastDraft(),editingId=null,replacement=false,step=0,openHistoryId=id,savedAttachments=emptyList(),downloadedAttachment=null,restoreFailed=false,notice=if(action=="SAVE_DRAFT")"Draft saved" else if(s.draft.scheduleOn)"Scheduled for ${s.draft.scheduleDate} ${s.draft.scheduleTime}" else "Queued for sending")}
  }
   catch(e:CancellationException){throw e}catch(e:Exception){
    if(e is SchoolApiHttpException&&e.statusCode==409&&s.editingId!=null){
     val fresh=try{history.detail(s.editingId)}catch(cancel:CancellationException){throw cancel}catch(_:Exception){null}
     ensureActive();if(token==generation)mutable.value=mutable.value.copy(error="${e.message.orEmpty()} Current status: ${fresh?.status?.label?:"unavailable"}.",uncertain=true)
    }else if(token==generation)mutable.value=mutable.value.copy(error=e.message?:"Unable to queue broadcast",allowed=if(e is SchoolApiHttpException&&e.statusCode==403)false else mutable.value.allowed,uncertain=submitted&&e !is IllegalArgumentException&&(e !is SchoolApiHttpException||e.statusCode>=500))}
   finally{if(token==generation)mutable.value=mutable.value.copy(busy=false)}
  }
 }
}
