package com.empuci.schoolmgt.feature.communication

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.security.*
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class CommunicationState(val branch:String?=null,val tab:CommTab=CommTab.ANNOUNCEMENTS,
    val rows:List<CommItem> = emptyList(),val page:Int=0,val more:Boolean=false,
    val canDeleteNotifications:Boolean=false,val canBroadcast:Boolean=false,val broadcastUncertain:Boolean=false,val broadcastDenied:Boolean=false,
    val ownRoles:List<CommChoice> = emptyList(),val roles:List<CommChoice> = emptyList(),val role:String="",val read:Boolean=false,
    val users:List<CommChoice> = emptyList(),val usersPage:Int=0,val usersMore:Boolean=false,val userSearch:String="",
    val loading:Boolean=false,val busy:Boolean=false,val error:String?=null,val notice:String?=null,val completed:Int=0,
    val uncertain:Boolean=false,val uncertainTab:CommTab?=null,val denied:Set<CommTab> = emptySet(),val detail:CommItem?=null)
class CommunicationViewModel(private val repository:CommunicationRepository,private val session:SessionManager,private val center:NotificationCenter?=null):ViewModel(){
    private val mutable=MutableStateFlow(CommunicationState());val state=mutable.asStateFlow()
    private var work:Job?=null;private var generation=0
    private val confirmedReads=mutableSetOf<String>()
    init{viewModelScope.launch{combine(session.state,session.activeBranchId){s,b->(s as? SessionState.SignedIn)?.session to b}.distinctUntilChanged().collect{(user,branch)->
        work?.cancel();generation++;confirmedReads.clear()
        val roles=user?.let{PermissionEvaluator.applicableAssignments(it,branch).map{a->CommChoice(a.role.name,a.role.name)}.distinctBy{it.id}}.orEmpty()
        mutable.value=CommunicationState(branch=if(user==null)null else branch,canBroadcast=user?.let{PermissionEvaluator.hasPermissionForMenu(it,branch,"ANNOUNCEMENT_PUBLISH")}==true,canDeleteNotifications=user?.let{PermissionEvaluator.hasPermissionForMenu(it,branch,"NOTIFICATION_VIEW")}==true,ownRoles=roles,roles=roles,role=roles.firstOrNull()?.id.orEmpty())
        if(user!=null&&branch!=null)refresh()
    }}}
    private fun run(write:Boolean=false,dispatch:Boolean=false,task:suspend()->Unit){
        val s=mutable.value;if(s.busy||s.loading)return
        if(session.state.value !is SessionState.SignedIn||s.branch==null||session.activeBranchId.value!=s.branch){mutable.value=s.copy(error="Sign in and select a campus");return}
        if(write&&(if(dispatch)s.broadcastUncertain||s.broadcastDenied else s.uncertain||s.tab in s.denied))return
        val token=generation;mutable.value=s.copy(loading=!write,busy=write,error=null)
        work=viewModelScope.launch{try{task()}catch(e:CancellationException){throw e}catch(e:Exception){if(token==generation)mutable.value=mutable.value.copy(error=e.message?:"Communication request failed",
            broadcastDenied=mutable.value.broadcastDenied||(dispatch&&e is SchoolApiHttpException&&e.statusCode==403),
            broadcastUncertain=mutable.value.broadcastUncertain||(dispatch&&e !is IllegalArgumentException&&(e !is SchoolApiHttpException||e.statusCode>=500)),
            denied=if(write&&!dispatch&&e is SchoolApiHttpException&&e.statusCode==403)mutable.value.denied+s.tab else mutable.value.denied,
            uncertain=mutable.value.uncertain || (write&&!dispatch&&e !is IllegalArgumentException&&(e !is SchoolApiHttpException||e.statusCode>=500)),
            uncertainTab=if(write&&!dispatch&&e !is IllegalArgumentException&&(e !is SchoolApiHttpException||e.statusCode>=500))s.tab else mutable.value.uncertainTab)}finally{if(token==generation)mutable.value=mutable.value.copy(loading=false,busy=false)}}
    }
    private suspend fun load(more:Boolean=false){
        val s=mutable.value;val p=if(more)s.page+1 else 0
        if(s.tab.personal)require(s.ownRoles.any{it.id==s.role}){"Choose one of your assigned roles"}
        val result=repository.list(s.tab,p,s.role,s.read);currentCoroutineContext().ensureActive()
        val scoped=result.rows.filter{it.branch==null||it.branch==s.branch}.map{if(it.id in confirmedReads)it.copy(read=true)else it}.filter{!s.tab.personal||it.read==s.read}
        if(more)require(result.page>s.page){"The server repeated a page. Refresh the list."}
        mutable.value=mutable.value.copy(rows=if(more)(s.rows+scoped).distinctBy{it.id} else scoped,page=result.page,more=result.more)
    }
    fun refresh()=run{load();center?.refresh();if(mutable.value.uncertainTab==mutable.value.tab)mutable.value=mutable.value.copy(uncertain=false,uncertainTab=null)}
    fun more()=run{if(mutable.value.more)load(true)}
    fun tab(tab:CommTab){if(mutable.value.busy||mutable.value.loading)return;mutable.value=mutable.value.copy(tab=tab,read=if(tab.personal)tab==CommTab.HISTORY else mutable.value.read,rows=emptyList(),page=0,more=false,detail=null,error=null);refresh()}
    fun inbox(role:String,read:Boolean){if(mutable.value.busy||mutable.value.loading)return;require(mutable.value.ownRoles.any{it.id==role});mutable.value=mutable.value.copy(role=role,read=read,rows=emptyList(),page=0,more=false);refresh()}
    fun prepareRecipients()=run{
        try{val roles=repository.roles();currentCoroutineContext().ensureActive();mutable.value=mutable.value.copy(roles=(roles+mutable.value.ownRoles).distinctBy{it.id})}
        catch(e:CancellationException){throw e}catch(e:Exception){mutable.value=mutable.value.copy(error=e.message?:"Role directory unavailable")}
    }
    fun users(search:String,more:Boolean=false)=run{
        val s=mutable.value;val result=repository.users(if(more)s.userSearch else search,if(more)s.usersPage+1 else 0);currentCoroutineContext().ensureActive()
        if(more)require(result.page>s.usersPage){"The server repeated a directory page"}
        mutable.value=mutable.value.copy(users=if(more)(s.users+result.rows).distinctBy{it.id} else result.rows,usersPage=result.page,usersMore=result.more,userSearch=search)
    }
    fun open(row:CommItem)=run{
        val value=if(mutable.value.tab==CommTab.ANNOUNCEMENTS)repository.detail(row.id) else row
        currentCoroutineContext().ensureActive();require(value.branch==null||value.branch==mutable.value.branch){"Record belongs to a different campus"}
        mutable.value=mutable.value.copy(detail=value)
        if(mutable.value.tab.personal && !value.read) {
            repository.action(mutable.value.tab,value.id,"read");currentCoroutineContext().ensureActive()
            confirmedReads.add(value.id);center?.confirmedRead(value.id)
            mutable.value=mutable.value.copy(detail=value.copy(read=true),rows=mutable.value.rows.map{if(it.id==value.id)it.copy(read=true)else it})
            if(mutable.value.tab.personal && !mutable.value.read) {
                mutable.value=mutable.value.copy(rows=mutable.value.rows.filterNot{it.id==value.id})
                try{load()}catch(e:CancellationException){throw e}catch(e:Exception){mutable.value=mutable.value.copy(more=false,error="Read confirmed; refresh to continue paging")}
            }
        }
    }
    fun close(){mutable.value=mutable.value.copy(detail=null)}
    fun save(draft:CommDraft)=run(true){
        require(!draft.kind.personal&&draft.kind==mutable.value.tab&&draft.valid){"Check the message and its recipient"}
        if(draft.recipient.isNotBlank())require(mutable.value.users.any{it.id==draft.recipient&&it.label==draft.recipientLabel}){"Choose the recipient from the current campus directory"}
        if(draft.role.isNotBlank())require(mutable.value.roles.any{it.id==draft.role} || (draft.id!=null && (mutable.value.rows.find{it.id==draft.id}?.role ?: mutable.value.detail?.takeIf{it.id==draft.id}?.role)==draft.role)){"Choose a known role audience"}
        val row=repository.save(draft);currentCoroutineContext().ensureActive()
        check(row.branch==null||row.branch==mutable.value.branch){"Server returned another campus. Refresh and review before retrying."}
        if(draft.kind==CommTab.HISTORY)center?.refresh()
        mutable.value=mutable.value.copy(rows=listOf(row)+mutable.value.rows.filterNot{it.id==row.id},completed=mutable.value.completed+1,detail=null,
            notice=if(draft.kind==CommTab.ANNOUNCEMENTS)"Announcement saved" else "Submitted to the server. Delivery is not confirmed.")
    }
    fun action(row:CommItem,action:String)=run(true){
        val s=mutable.value
        require(s.rows.any{it.id==row.id}||s.detail?.id==row.id){"Reload this record"}
        require((s.tab.personal&&action=="read"&&!row.read)||(s.tab==CommTab.ANNOUNCEMENTS&&
            ((action=="publish"&&row.status=="DRAFT")||(action=="archive"&&row.status!="ARCHIVED")))){"This action is unavailable for the current status"}
        val updated=repository.action(s.tab,row.id,action);currentCoroutineContext().ensureActive()
        if(action=="read"){confirmedReads.add(row.id);center?.confirmedRead(row.id)}
        val rows=if(action=="read") {if(s.tab.personal&&!s.read)s.rows.filterNot{it.id==row.id} else s.rows.map{if(it.id==row.id)it.copy(read=true)else it}} else s.rows.map{if(it.id==row.id)updated?:it else it}
        mutable.value=mutable.value.copy(rows=rows,detail=null,completed=s.completed+1,notice=if(action=="read")"Marked as read" else "Announcement $action request completed")
        if(action=="read"&&s.tab.personal&&!s.read) {
            // Removing an unread item shifts offset-based pages. Restart paging after the confirmed mutation.
            try { load() } catch(e:CancellationException) { throw e }
            catch(e:Exception) { mutable.value=mutable.value.copy(more=false,page=0,error="Marked as read. Refresh the inbox to continue paging: ${e.message.orEmpty()}") }
        }
    }
    fun broadcast(draft:BroadcastDraft)=run(write=true,dispatch=true){
        val s=mutable.value
        val user=(session.state.value as? SessionState.SignedIn)?.session
        require(user!=null&&PermissionEvaluator.hasPermissionForMenu(user,s.branch,"ANNOUNCEMENT_PUBLISH")){"Publishing permission is required to broadcast"}
        require(draft.valid){"Check the recipients, title, template variables and attachments"}
        repository.broadcast(draft);currentCoroutineContext().ensureActive()
        mutable.value=mutable.value.copy(completed=mutable.value.completed+1,notice="Broadcast queued. Delivery is not yet confirmed.")
        center?.refresh()
    }
    private fun requireNotificationAccess(){
        val s=mutable.value
        val user=(session.state.value as? SessionState.SignedIn)?.session
        require(s.tab.personal&&user!=null&&PermissionEvaluator.hasPermissionForMenu(user,s.branch,"NOTIFICATION_VIEW")){"Notification view permission is required"}
    }
    private suspend fun deletionCompleted(message:String){
        mutable.value=mutable.value.copy(detail=null,completed=mutable.value.completed+1,notice=message,rows=emptyList(),page=0,more=false)
        center?.refresh()
        try{load()}catch(e:CancellationException){throw e}catch(e:Exception){mutable.value=mutable.value.copy(error="Deletion confirmed. Refresh to reload notifications: ${e.message.orEmpty()}")}
    }
    fun deleteNotification(row:CommItem)=run(true){
        requireNotificationAccess()
        require(mutable.value.rows.any{it.id==row.id}||mutable.value.detail?.id==row.id){"Reload this notification"}
        repository.deleteNotification(row.id);currentCoroutineContext().ensureActive()
        confirmedReads.remove(row.id)
        deletionCompleted("Notification deleted")
    }
    fun clearReadNotifications()=run(true){
        requireNotificationAccess()
        val deleted=repository.clearReadNotifications();currentCoroutineContext().ensureActive()
        require(deleted>=0){"Invalid deletion count"}
        confirmedReads.clear()
        deletionCompleted("$deleted read notification${if(deleted==1) "" else "s"} deleted")
    }
    fun clearNotice(){mutable.value=mutable.value.copy(notice=null)}
}
