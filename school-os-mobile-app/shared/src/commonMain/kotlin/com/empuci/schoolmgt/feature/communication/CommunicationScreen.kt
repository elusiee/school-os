package com.empuci.schoolmgt.feature.communication

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun CommunicationRoute(onBack:()->Unit,vm:CommunicationViewModel=koinViewModel(),initialTab:CommTab?=null){
    val s by vm.state.collectAsStateWithLifecycle()
    var pending by remember(initialTab) { mutableStateOf(initialTab) }
    LaunchedEffect(pending,s.loading,s.busy){pending?.let{if(!s.loading&&!s.busy&&s.branch!=null){vm.tab(it);pending=null}}}
    var manage by remember{mutableStateOf(false)}
    if(manage)com.empuci.schoolmgt.feature.notifyadmin.NotifyAdminRoute({manage=false})
    else key(s.branch){CommunicationScreen(s,vm,onBack,{manage=true})}
}
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun CommunicationScreen(s:CommunicationState,vm:CommunicationViewModel,onBack:()->Unit,onManage:(()->Unit)?=null){
    var query by rememberSaveable(s.tab){mutableStateOf("")}
    var draft by remember{mutableStateOf<CommDraft?>(null)}
    var confirm by remember{mutableStateOf<Pair<CommItem,String>?>(null)}
    var clearRead by remember{mutableStateOf(false)}
    val snackbar=remember{SnackbarHostState()}
    val active=!s.busy&&!s.loading&&s.branch!=null
    val writable=active&&!s.uncertain&&s.tab !in s.denied
    SchoolOSNavigationDraftGuard(draft!=null,s.busy)
    BackHandler(enabled=draft==null&&confirm==null&&!clearRead&&s.detail==null){if(!s.busy)onBack()}
    LaunchedEffect(s.completed){draft=null;confirm=null;clearRead=false}
    LaunchedEffect(s.notice){s.notice?.let{snackbar.showSnackbar(it);vm.clearNotice()}}
    Scaffold(containerColor=MaterialTheme.colorScheme.background,snackbarHost={SnackbarHost(snackbar)},topBar={
        SchoolOSTopBar("Communication",leading={SchoolOSIconAction(onClick=onBack,enabled=!s.busy,description="Back",icon=Icons.Default.ArrowBack)},actions={
            SchoolOSIconAction(onClick=vm::refresh,enabled=active,description="Refresh messages",icon=Icons.Default.Refresh)
            if(onManage!=null)SchoolOSIconAction(onClick=onManage,enabled=active,description="Alerts and delivery settings",icon=Icons.Default.Settings)
            if(!s.tab.personal)SchoolOSIconAction(onClick={draft=CommDraft(s.tab);vm.prepareRecipients()},enabled=writable,description="Compose",icon=Icons.Default.Add)
        })
    }){padding->Column(Modifier.fillMaxSize().padding(padding).padding(horizontal=SchoolOSSpace.md),verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.sm)){
        ScrollableTabRow(selectedTabIndex=s.tab.ordinal,edgePadding=SchoolOSSpace.none,
            containerColor=MaterialTheme.colorScheme.background){
            CommTab.entries.forEach{tab->Tab(selected=s.tab==tab,onClick={vm.tab(tab)},enabled=active,text={Text(when(tab){CommTab.ANNOUNCEMENTS->"News";CommTab.HISTORY->"Read alerts";CommTab.INBOX->"Alerts";CommTab.MESSAGES->"Messages"},style=MaterialTheme.typography.labelLarge)})}
        }
        if(s.branch==null)Text("Select a campus to open communication.")
        s.error?.let{SchoolOSErrorBanner(it)}
        if(s.uncertain)Text("The submission outcome is uncertain. Refresh and check server records before retrying. Return to ${s.uncertainTab?.title.orEmpty()} to refresh.",style=MaterialTheme.typography.bodySmall)
        if(s.loading)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(s.tab.personal){
            if(s.ownRoles.size>1)SchoolOSDropdownField("Your alert role",s.role,s.ownRoles.map{it.id to it.label},{vm.inbox(it,s.read)},enabled=active)
            SchoolOSSegmented(s.read,listOf(false to "Unread",true to "Read"),{vm.inbox(s.role,it)},enabled=active&&s.role.isNotBlank())
            if(s.canDeleteNotifications)SchoolOSOutlinedButton(onClick={clearRead=true},enabled=writable){Text("Clear read notifications")}
        }
        SchoolOSTextField(query,{query=it},"Search loaded items",enabled=!s.busy)
        val rows=s.rows.filter{it.title.contains(query,true)||it.body.contains(query,true)}
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.sm)){
            if(rows.isEmpty()&&!s.loading)item{Text("No matching items loaded.",color=MaterialTheme.colorScheme.onSurfaceVariant)}
            items(rows,key={it.id}){row->SchoolOSListRow(row.title,
                listOfNotNull(row.role?.let{"Audience: $it"},row.time?.replace('T',' ')?.take(19),row.body.take(110)).joinToString("\n"),
                onClick=if(active){{vm.open(row)}}else null,
                icon=if(s.tab==CommTab.ANNOUNCEMENTS)Icons.Default.Campaign else if(s.tab.personal)Icons.Default.Notifications else Icons.Default.Email,
                trailing={Column{Text(if(row.status.isNotBlank())row.status else if(s.tab==CommTab.MESSAGES)"Message" else if(row.read)"Read" else "Unread",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    if(s.tab.personal&&s.canDeleteNotifications)SchoolOSIconAction(onClick={confirm=row to "delete"},enabled=writable,description="Delete notification",icon=Icons.Default.Delete)
                }})}
            if(s.more)item{SchoolOSCenteredAction{SchoolOSOutlinedButton(onClick=vm::more,enabled=active){Text("Load more")}}}
        }
    }}
    s.detail?.takeIf{draft==null&&confirm==null&&!clearRead}?.let{row->SchoolOSSheet(row.title,vm::close){
        if(row.status.isNotBlank())SchoolOSKeyValueRow("Status",row.status)
        row.role?.let{SchoolOSKeyValueRow("Audience",it)}
        row.recipient?.let{SchoolOSKeyValueRow("Recipient ID",it)}
        row.time?.let{SchoolOSKeyValueRow("Date",it.replace('T',' '))}
        Text(row.body,style=MaterialTheme.typography.bodyMedium)
        if(s.tab==CommTab.ANNOUNCEMENTS){
            SchoolOSCenteredAction{
                SchoolOSIconAction(onClick={draft=CommDraft(s.tab,row.id,row.title,row.body,row.role.orEmpty());vm.prepareRecipients()},enabled=writable&&row.status=="DRAFT",description="Edit draft",icon=Icons.Default.Edit)
                if(row.status=="DRAFT")SchoolOSButton(onClick={confirm=row to "publish"},enabled=writable){Text("Publish")}
                if(row.status!="ARCHIVED")SchoolOSOutlinedButton(onClick={confirm=row to "archive"},enabled=writable){Text("Archive")}
            }
        }
        if(s.tab.personal&&!row.read)SchoolOSCenteredAction{SchoolOSButton(onClick={vm.action(row,"read")},enabled=writable){Text("Mark as read")}}
        if(s.tab.personal&&s.canDeleteNotifications)SchoolOSCenteredAction{SchoolOSOutlinedButton(onClick={confirm=row to "delete"},enabled=writable){Text("Delete notification")}}
        s.error?.let{SchoolOSErrorBanner(it)}
    }}
    draft?.let{initial->CommunicationForm(initial,s,vm,{draft=null}){vm.save(it)}}
    confirm?.let{(row,action)->
        val deleting=action=="delete"
        CommConfirmation(if(deleting)"Delete notification?" else "${action.replaceFirstChar{it.uppercase()}} announcement?",
            if(deleting)row.title+"\n\nThis permanently deletes this notification." else row.title+"\nAudience: "+row.role.orEmpty()+"\n\n"+row.body,
            s.busy,{confirm=null},s.error,!s.uncertain&&s.tab !in s.denied){if(deleting)vm.deleteNotification(row)else vm.action(row,action)}
    }
    if(clearRead)CommConfirmation("Clear read notifications?","Permanently delete all read notifications visible to you in this campus, across your roles. This includes notifications beyond the loaded page. Unread notifications are kept.",s.busy,{clearRead=false},s.error,!s.uncertain&&s.tab !in s.denied){vm.clearReadNotifications()}

}
@Composable
internal fun CommunicationForm(initial:CommDraft,s:CommunicationState,vm:CommunicationViewModel,onClose:()->Unit,onSave:(CommDraft)->Unit){
    var title by remember(initial){mutableStateOf(initial.title)}
    var body by remember(initial){mutableStateOf(initial.body)}
    var role by remember(initial){mutableStateOf(initial.role)}
    var person by remember(initial){mutableStateOf(initial.recipient)}
    var personName by remember(initial){mutableStateOf(initial.recipientLabel)}
    var userMode by remember(initial){mutableStateOf(initial.recipient.isNotBlank())}
    var picker by remember{mutableStateOf(false)}
    var review by remember{mutableStateOf(false)}
    val d=initial.copy(title=title,body=body,role=if(userMode)"" else role,recipient=if(userMode)person else "",recipientLabel=if(userMode)personName else "")
    val isAnnouncement=initial.kind==CommTab.ANNOUNCEMENTS
    SchoolOSFormContainer(if(isAnnouncement)"Announcement" else if(initial.kind==CommTab.MESSAGES)"Compose message" else "Compose notification",onClose,
        {if(isAnnouncement)onSave(d) else review=true},valid=d.valid&&!s.loading&&!s.uncertain&&s.tab !in s.denied,changed=d!=initial,busy=s.busy,error=s.error,
        saveLabel=if(isAnnouncement)"Save" else "Review & send"){
        SchoolOSTextField(title,{title=it},if(isAnnouncement)"Title" else "Subject")
        SchoolOSTextField(body,{body=it},"Message",singleLine=false,maxLines=6)
        com.empuci.schoolmgt.feature.broadcast.presentation.TemplateVariablesPicker(!s.busy,{name,_->body += "{{"+name+"}}"})
        Text("Template placeholders are sent in the message text. This endpoint's specification does not confirm automatic substitution; verify delivery with a test recipient. For broadcast delivery, use Announcement broadcast.",style=MaterialTheme.typography.bodySmall)
        if(!isAnnouncement)SchoolOSSegmented(userMode,listOf(false to "Role audience",true to "One user"),{userMode=it},enabled=!s.busy)
        if(userMode){
            Text(personName.ifBlank{"Choose a recipient"},style=MaterialTheme.typography.bodyMedium)
            SchoolOSCenteredAction{SchoolOSOutlinedButton(onClick={picker=true;vm.users("")},enabled=!s.busy&&!s.loading){Text("Choose campus user")}}
        }else{
            val options=(s.roles+listOfNotNull(initial.role.takeIf{it.isNotBlank()}?.let{CommChoice(it,it)})).distinctBy{it.id}
            SchoolOSDropdownField("Audience role",role,options.map{it.id to it.label},{role=it},enabled=!s.busy&&!s.loading)
            Text("All recipients of this role in the server-authorized scope may receive the message.",style=MaterialTheme.typography.bodySmall)
        }
        if(s.loading)LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(if(isAnnouncement)"The server returns the saved status. Publishing is a separate confirmed action." else "Review the recipient and message before sending. A successful request does not confirm delivery.",style=MaterialTheme.typography.bodySmall)
    }
    if(picker)CommUserPicker(s,vm,{picker=false}){choice->person=choice.id;personName=choice.label;picker=false}
    if(review)CommConfirmation("Send this message?","To: "+(if(userMode)personName else "Role: $role")+"\n\n$title\n\n$body",s.busy,{review=false}){review=false;onSave(d)}
}
@Composable
private fun CommUserPicker(s:CommunicationState,vm:CommunicationViewModel,onClose:()->Unit,onChoose:(CommChoice)->Unit){
    var query by rememberSaveable{mutableStateOf("")}
    SchoolOSSheet("Choose a campus user",onClose){
        SchoolOSTextField(query,{query=it},"Search name or email",enabled=!s.loading)
        SchoolOSCenteredAction{SchoolOSOutlinedButton(onClick={vm.users(query)},enabled=!s.loading){Text("Search")}}
        if(s.loading)LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.fillMaxWidth().heightIn(max=SchoolOSSize.pickerListMax)){items(s.users,key={it.id}){choice->SchoolOSListRow(choice.label,choice.id,onClick=if(!s.loading){{onChoose(choice)}}else null)}}
        if(s.usersMore)SchoolOSCenteredAction{SchoolOSOutlinedButton(onClick={vm.users(s.userSearch,true)},enabled=!s.loading){Text("Load more users")}}
        if(s.users.isEmpty()&&!s.loading)Text("No campus users loaded. Directory access is required for person selection.")
        s.error?.let{SchoolOSErrorBanner(it)}
    }
}
@Composable
private fun CommConfirmation(title:String,summary:String,busy:Boolean,onClose:()->Unit,error:String?=null,enabled:Boolean=true,onConfirm:()->Unit){
    AlertDialog(onDismissRequest={if(!busy)onClose()},title={Text(title)},text={Column(Modifier.verticalScroll(rememberScrollState())){error?.let{SchoolOSErrorBanner(it)};Text(summary)}},
        dismissButton={SchoolOSTextButton(onClick=onClose,enabled=!busy){Text("Cancel")}},
        confirmButton={SchoolOSButton(onClick=onConfirm,enabled=!busy&&enabled){Text(if(busy)"Submitting…" else "Confirm")}})
}
