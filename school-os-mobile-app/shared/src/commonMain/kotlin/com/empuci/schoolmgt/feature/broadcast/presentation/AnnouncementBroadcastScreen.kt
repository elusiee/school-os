package com.empuci.schoolmgt.feature.broadcast.presentation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.broadcast.domain.*
import com.empuci.schoolmgt.feature.communication.BroadcastChannel
import org.koin.compose.viewmodel.koinViewModel

@Composable fun AnnouncementBroadcastRoute(onBack:()->Unit,vm:AnnouncementBroadcastViewModel=koinViewModel()){
 var history by remember { mutableStateOf(true) }
 var selectedId by remember { mutableStateOf<String?>(null) }
 val state by vm.state.collectAsStateWithLifecycle()
 LaunchedEffect(state.openHistoryId){state.openHistoryId?.let{selectedId=it;history=true;vm.historyOpened()}}
 if(history) BroadcastHistoryRoute(onBack=onBack,onEdit={vm.beginEdit(it);selectedId=null;history=false},onCompose={vm.newDraft();selectedId=null;history=false},initialId=selectedId)
 else key(state.branch){AnnouncementBroadcastScreen(state,vm,{history=true;selectedId=null},{history=true;selectedId=null})}
}
@OptIn(ExperimentalLayoutApi::class,ExperimentalMaterial3Api::class,androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable internal fun AnnouncementBroadcastScreen(s:AnnouncementBroadcastState,vm:AnnouncementBroadcastViewModel,onBack:()->Unit,onHistory:()->Unit){
 var confirm by remember{mutableStateOf(false)};var second by remember{mutableStateOf(false)};var discard by remember{mutableStateOf(false)};var confirmAction by remember{mutableStateOf("SEND_NOW")};var deleteConfirm by remember{mutableStateOf(false)}
 val d=s.draft;val enabled=s.allowed&&!s.busy&&!s.attachmentBusy&&!s.uncertain&&!s.restoreFailed
 val readyForSubmission=d.valid&&s.savedAttachments.size+d.attachments.orEmpty().size<=5
 val changed=d.fillIns.isNotEmpty()||d.title.isNotBlank()||d.audience!=BroadcastAudience()||d.plainText.isNotBlank()||d.values.keys.any{it!="branchName"&&it!="broadcastTime"}
 fun leave(){if(!s.busy&&!s.attachmentBusy){if(changed)discard=true else onBack()}}
 SchoolOSNavigationDraftGuard(changed,s.busy||s.attachmentBusy);BackHandler{if(s.step>0)vm.step(s.step-1)else leave()}
 val compact=schoolOSCompact()
 Scaffold(containerColor=MaterialTheme.colorScheme.background,topBar={SchoolOSTopBar("Announcement broadcast",leading={SchoolOSIconAction(onClick={leave()},enabled=!s.busy&&!s.attachmentBusy,description="Back",icon=Icons.Default.ArrowBack)},actions={SchoolOSIconAction(onClick=onHistory,enabled=s.allowed&&!s.busy&&(!changed||s.uncertain),description="Broadcast history",icon=Icons.Default.History)})},bottomBar={
  if(s.allowed)SchoolOSStickyActionBar(if(!compact||s.step==2)(if(d.scheduleOn)"Schedule" else "Send now") else "Next",{if(!compact||s.step==2){confirmAction="SEND_NOW";confirm=true} else vm.step(s.step+1)},enabled=enabled&&(if(!compact||s.step==2)readyForSubmission else if(s.step==0)d.audienceValid else d.messageValid),busy=s.busy,onCancel={if(s.step>0)vm.step(s.step-1)else leave()},cancelLabel=if(s.step>0)"Back" else "Cancel")
 }){padding->
  if(!s.allowed){Column(Modifier.padding(padding).padding(SchoolOSSpace.screen)){Text("Announcement publishing permission is required.");s.error?.let{SchoolOSErrorBanner(it)}}}
  else Column(Modifier.fillMaxSize().padding(padding).imePadding().padding(SchoolOSSpace.screen),verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.sm)){
   if(s.editingId==null)SchoolOSCenteredAction{SchoolOSOutlinedButton({vm.send("SAVE_DRAFT")},enabled=enabled&&d.draftValid){Text("Save as draft")}}
   if(s.editingId!=null)SchoolOSCenteredAction{SchoolOSOutlinedButton({if(s.replacement){confirmAction="SAVE_DRAFT";confirm=true}else vm.send("SAVE_DRAFT")},enabled=enabled&&d.draftValid){Text("Save changes")}}
   if(s.editingId!=null)SchoolOSCenteredAction{SchoolOSTextButton({deleteConfirm=true},enabled=enabled){Text("Delete draft")}}
   if(s.busy)LinearProgressIndicator(Modifier.fillMaxWidth())
   if(s.editingId!=null&&(s.restoreFailed||s.uncertain))SchoolOSOutlinedButton(vm::reloadDraft,enabled=!s.busy&&!s.attachmentBusy){Text("Reload saved draft (discard local changes)")}
   s.notice?.let{Text(it,color=MaterialTheme.colorScheme.primary)};s.error?.let{SchoolOSErrorBanner(it)}
   if(s.uncertain)Text("The submission outcome is unknown. Check with your administrator before sending again.")
   if(compact){Text("${s.step+1} of 3 · ${listOf("Audience and channel","Message","Review and send")[s.step]}",style=MaterialTheme.typography.titleSmall);LinearProgressIndicator(progress={(s.step+1)/3f},modifier=Modifier.fillMaxWidth())
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.md)){
     when(s.step){0->BroadcastAudienceFields(s,vm,enabled);1->{BroadcastMessageFields(d,vm::edit,enabled);if(d.channel.email)BroadcastComposeAttachments(s,vm,enabled)};else->{BroadcastReview(d,s.savedAttachments);BroadcastScheduleSection(d,vm::edit,enabled)}}
    }
   }else Row(Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(SchoolOSSpace.lg)){
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.md)){
     Text("Audience and channel",style=MaterialTheme.typography.titleMedium);BroadcastAudienceFields(s,vm,enabled)
     HorizontalDivider();Text("Message",style=MaterialTheme.typography.titleMedium);BroadcastMessageFields(d,vm::edit,enabled);if(d.channel.email)BroadcastComposeAttachments(s,vm,enabled)
    }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.md)){Text("Review",style=MaterialTheme.typography.titleMedium);BroadcastReview(d,s.savedAttachments);BroadcastScheduleSection(d,vm::edit,enabled)}
   }
  }
 }
 s.downloadedAttachment?.let{download->SchoolOSSheet(download.metadata.fileName,vm::closeDownloadedAttachment){

  com.empuci.schoolmgt.feature.reports.ReportFileActions(com.empuci.schoolmgt.feature.reports.ReportFile(download.safeFileName,download.metadata.contentType,download.bytes),!s.attachmentBusy,vm::attachmentBusy,vm::fileError,vm::fileNotice)
 }}
 if(discard)AlertDialog(onDismissRequest={discard=false},title={Text("Discard this broadcast?")},text={Text("Your unsent changes will be lost.")},dismissButton={SchoolOSTextButton({discard=false}){Text("Keep editing")}},confirmButton={SchoolOSButton({discard=false;onBack()}){Text("Discard")}})
 if(deleteConfirm)AlertDialog(onDismissRequest={deleteConfirm=false},title={Text("Delete draft?")},text={Text("This permanently deletes the saved draft.")},dismissButton={SchoolOSTextButton({deleteConfirm=false}){Text("Cancel")}},confirmButton={SchoolOSButton({deleteConfirm=false;vm.deleteDraft()},enabled=enabled){Text("Delete")}})
 if(confirm||second)AlertDialog(onDismissRequest={if(!s.busy){confirm=false;second=false}},title={Text(if(confirmAction=="SAVE_DRAFT")"Replace saved draft?"else if(second)"Confirm broad or urgent delivery"else if(d.scheduleOn)"Schedule broadcast?" else "Send now?")},text={Text(if(confirmAction=="SAVE_DRAFT")"This saves the complete replacement draft without sending it."else "This will be sent to the selected audience: ${audienceSummary(d.audience)}. Channel: ${d.channel.title}. "+(if(d.scheduleOn)"It will be sent on ${d.scheduleDate} at ${d.scheduleTime} (${deviceTimeZoneId()})." else "It will be queued for sending."))},dismissButton={SchoolOSTextButton({confirm=false;second=false},enabled=!s.busy){Text("Cancel")}},confirmButton={SchoolOSButton({if(confirmAction=="SEND_NOW"&&!second&&(AudienceGroup.EVERYONE in d.audience.groups||(d.channel.email&&d.templateKey=="emergency-alert"))){confirm=false;second=true}else{confirm=false;second=false;vm.send(confirmAction)}},enabled=enabled&&readyForSubmission){Text(if(confirmAction=="SAVE_DRAFT")"Save changes"else if(second)"Confirm and queue"else if(d.scheduleOn)"Schedule" else "Send now")}})

}
internal fun audienceSummary(a:BroadcastAudience)=buildList{addAll(a.groups.map{it.label});if(a.users.isNotEmpty())add("${a.users.size} selected people");if(a.extra.isNotBlank())add("Additional contacts");if(a.savedTokens.isNotEmpty())add("${a.savedTokens.size} saved recipient selections")}.joinToString(", ")
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun BroadcastAudienceFields(s:AnnouncementBroadcastState,vm:AnnouncementBroadcastViewModel,enabled:Boolean){
 val d=s.draft
 Text("Channel",style=MaterialTheme.typography.titleSmall)
 FlowRow(horizontalArrangement=Arrangement.spacedBy(SchoolOSSpace.xs)){
  BroadcastChannel.entries.forEach{c->FilterChip(d.channel==c,{vm.edit(d.copy(channel=c))},enabled=enabled,label={Text(c.title)})}
 }
 Text("Audience",style=MaterialTheme.typography.titleSmall)
 FlowRow(horizontalArrangement=Arrangement.spacedBy(SchoolOSSpace.xs)){
  AudienceGroup.entries.forEach{g->FilterChip(g in d.audience.groups,{vm.edit(d.toggleGroup(g))},enabled=enabled,label={Text(g.label)})}
 }
 if(d.audience.savedTokens.isNotEmpty()){
  Text("Saved recipient selections",style=MaterialTheme.typography.titleSmall)
  FlowRow(horizontalArrangement=Arrangement.spacedBy(SchoolOSSpace.xs)){d.audience.savedTokens.forEach{token->InputChip(true,{vm.edit(d.copy(audience=d.audience.copy(savedTokens=d.audience.savedTokens-token)))},enabled=enabled,label={Text(savedRecipientLabel(token))},trailingIcon={Icon(Icons.Default.Close,"Remove",Modifier.size(SchoolOSSize.icon))})}}
  Text("These selections keep their saved delivery channels. Remove any you no longer want.",style=MaterialTheme.typography.bodySmall)
 }
 if(d.channel!=BroadcastChannel.IN_APP){
  var people by remember{mutableStateOf(false)}
  if(s.userView)SchoolOSOutlinedButton({people=true;vm.loadUsers()},enabled=enabled){Text("Select users (${d.audience.users.size})")}
  if(d.audience.users.isNotEmpty())FlowRow(horizontalArrangement=Arrangement.spacedBy(SchoolOSSpace.xs)){d.audience.users.forEach{(id,name)->InputChip(true,{vm.edit(d.copy(audience=d.audience.copy(users=d.audience.users-id)))},enabled=enabled,label={Text(name)},trailingIcon={Icon(Icons.Default.Close,"Remove",Modifier.size(SchoolOSSize.icon))})}}
  SchoolOSTextField(d.audience.extra,{vm.edit(d.copy(audience=d.audience.copy(extra=it)))},"Extra emails or phone numbers",singleLine=false,enabled=enabled)
  Text("Separate contacts with commas or new lines. Use + and country code for phone numbers.",style=MaterialTheme.typography.bodySmall)
  if(people)SchoolOSSheet("Select users",{people=false}){
   BroadcastPeopleSelector(s,vm::toggleUser,{vm.loadUsers(true)},{vm.loadUsers()},{people=false},enabled)
  }
 }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun BroadcastMessageFields(d:ComposeBroadcastDraft,onChange:(ComposeBroadcastDraft)->Unit,enabled:Boolean){
 SchoolOSTextField(d.title,{onChange(d.copy(title=it))},"Title",enabled=enabled)
 TemplateVariablesPicker(enabled,{name,names->onChange(d.copy(serverFields=names,title=d.title+"{{"+name+"}}"))})
 Text("${d.title.length} characters · aim for 60 or fewer",style=MaterialTheme.typography.bodySmall)
 if(d.channel.email){
  var types by remember{mutableStateOf(false)}
  SchoolOSOutlinedButton({types=true},enabled=enabled){Text("Message type: ${d.template.label}")}
  if(types)SchoolOSSheet("Message type",{types=false}){broadcastTemplates.forEach{t->SchoolOSListRow(t.label,t.description,onClick={onChange(d.copy(templateKey=t.key));types=false},icon=when(t.key){"emergency-alert"->Icons.Default.Warning;"school-event-announcement"->Icons.Default.Event;"school-closure-alert"->Icons.Default.School;"parent-meeting-invitation"->Icons.Default.Groups;else->Icons.Default.Campaign})}}
  d.template.fields.forEach{field->
   val value=d.value(field);val label=field.label+if(field.required)" *" else ""
   val update:(String)->Unit={onChange(d.editField(field,it))}
   when(field.input){
    FieldInput.DATE->SchoolOSDateField(value,update,label,enabled=enabled)
    FieldInput.TIME->BroadcastTimeField(value,update,label,enabled)
    else->SchoolOSTextField(value,update,label,singleLine=field.input!=FieldInput.MULTILINE&&field.input!=FieldInput.CONTENT,enabled=enabled,keyboardOptions=KeyboardOptions(keyboardType=if(field.input==FieldInput.URL)KeyboardType.Uri else KeyboardType.Text))
   }
   if(field.input in listOf(FieldInput.TEXT,FieldInput.MULTILINE,FieldInput.CONTENT)) TemplateVariablesPicker(enabled,{name,names->onChange(d.copy(serverFields=names).editField(field,value+"{{"+name+"}}"))})
   if(field.input==FieldInput.URL)Text("Optional. Use an http:// or https:// link.",style=MaterialTheme.typography.bodySmall)
   if(field.input==FieldInput.CONTENT){
    Text(if(d.restoredTemplateKey!=null)"Saved formatting is preserved until you edit this message. Editing here saves plain text with line breaks."else "Enter the announcement text.",style=MaterialTheme.typography.bodySmall)
    BroadcastInsertField(d,onChange,enabled,false)
   }
  }
 }
 if(d.channel!=BroadcastChannel.EMAIL){
  SchoolOSTextField(d.plainText,{onChange(d.copy(plainText=it))},if(d.channel==BroadcastChannel.ALL)"Plain message for SMS, WhatsApp and in-app *" else "Message *",singleLine=false,enabled=enabled)
  TemplateVariablesPicker(enabled,{name,names->onChange(d.copy(serverFields=names,plainText=d.plainText+"{{"+name+"}}"))})
  BroadcastInsertField(d,onChange,enabled,true)
  val length=d.previewText(d.plainText).length
  Text("$length characters"+(if(d.channel==BroadcastChannel.SMS||d.channel==BroadcastChannel.ALL)" · approximately ${maxOf(1,(length+159)/160)} SMS segment(s) at 160 characters" else ""),style=MaterialTheme.typography.bodySmall)
  if(d.channel==BroadcastChannel.ALL)Text("Email uses the selected message type. Other channels receive this plain message; you can edit it separately.",style=MaterialTheme.typography.bodySmall)
 }
 if(d.channel!=BroadcastChannel.EMAIL||d.templateKey=="custom-notification")BroadcastFillInFields(d,onChange,enabled)
 
 if(d.missingFillIns.isNotEmpty())Text("Some fields used in the message are missing or have no value. Add or fill them before sending.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
 if(d.unusedFillIns.isNotEmpty())Text("Unused fields: "+d.unusedFillIns.joinToString{it.name},style=MaterialTheme.typography.bodySmall)
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun BroadcastTimeField(value:String,onChange:(String)->Unit,label:String,enabled:Boolean){
 var open by remember{mutableStateOf(false)}
 SchoolOSOutlinedButton({open=true},enabled=enabled){Text("$label: "+if(value.isBlank())"Choose time"else runCatching{readableBroadcastTime(value)}.getOrDefault(value))}
 if(open){val parts=value.split(":");val state=rememberTimePickerState(parts.firstOrNull()?.toIntOrNull()?:10,parts.getOrNull(1)?.toIntOrNull()?:0,false)
  AlertDialog(onDismissRequest={open=false},title={Text(label)},text={TimeInput(state)},dismissButton={SchoolOSTextButton({open=false}){Text("Cancel")}},confirmButton={SchoolOSButton({onChange("${state.hour.toString().padStart(2,'0')}:${state.minute.toString().padStart(2,'0')}");open=false}){Text("Use time")}})
 }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun BroadcastReview(d:ComposeBroadcastDraft,savedAttachments:List<com.empuci.schoolmgt.feature.broadcast.data.BroadcastSavedAttachment> = emptyList()){
 SchoolOSKeyValueRow("Channel",d.channel.title)
 SchoolOSKeyValueRow("Delivery",if(d.scheduleOn)"Scheduled · ${d.scheduleDate} ${d.scheduleTime} (${deviceTimeZoneId()})" else "Send immediately")
 Text("Audience",style=MaterialTheme.typography.titleSmall)
 FlowRow(horizontalArrangement=Arrangement.spacedBy(SchoolOSSpace.xs)){d.audience.groups.forEach{AssistChip({},label={Text(it.label)})}}
 if(d.channel!=BroadcastChannel.IN_APP){d.audience.users.values.forEach{Text(it,style=MaterialTheme.typography.bodySmall)};if(d.audience.extra.isNotBlank())SelectionContainer{Text(d.audience.extra)}}
 d.audience.savedTokens.forEach{Text(savedRecipientLabel(it),style=MaterialTheme.typography.bodySmall)}
 SchoolOSKeyValueRow("Title",d.previewText(d.title).ifBlank{"Add a title"})
 if(d.channel.email){SchoolOSKeyValueRow("Message type",d.template.label);d.template.fields.forEach{f->val v=d.previewText(d.value(f));if(v.isNotBlank()){Text(f.label,style=MaterialTheme.typography.titleSmall);SelectionContainer{Text(when(f.input){FieldInput.DATE->runCatching{readableBroadcastDate(v)}.getOrDefault(v);FieldInput.TIME->runCatching{readableBroadcastTime(v)}.getOrDefault(v);else->v})}}}}
 if(d.channel!=BroadcastChannel.EMAIL){Text("Plain message",style=MaterialTheme.typography.titleSmall);SelectionContainer{Text(d.previewText(d.plainText))}}
 if(d.fillIns.isNotEmpty()){Text("Shared fill-in fields",style=MaterialTheme.typography.titleSmall);d.fillIns.forEach{SchoolOSKeyValueRow(it.name,it.value.ifBlank{"Value missing"})};Text("Shared custom values are filled in by the server at send time.",style=MaterialTheme.typography.bodySmall)}
 if(d.channel.email){
  if(d.attachments.isNullOrEmpty()&&savedAttachments.isEmpty())Text("Attachments: none",style=MaterialTheme.typography.bodySmall)
  savedAttachments.forEach{SchoolOSKeyValueRow(it.fileName,"${(it.sizeBytes+1023)/1024} KB · saved")}
  d.attachments.orEmpty().forEach{SchoolOSKeyValueRow(it.fileName,"${(it.sizeBytes+1023)/1024} KB · new")}
 }
 Text("Delivery is asynchronous. Server template variables remain as placeholders in this preview and are resolved by the backend.",style=MaterialTheme.typography.bodySmall)
}

@Composable internal fun BroadcastPeopleSelector(s:AnnouncementBroadcastState,onToggle:(String)->Unit,onMore:()->Unit,onRetry:()->Unit,onDone:()->Unit,enabled:Boolean){
 Text("Choose users from this campus. ${s.draft.audience.users.size} selected.",style=MaterialTheme.typography.bodySmall)
 if(!s.userView)Text("User selection requires permission to view users.")
 s.peopleError?.let{SchoolOSErrorBanner(it);if(s.userView)SchoolOSOutlinedButton(onRetry,enabled=enabled&&!s.loadingUsers){Text("Retry loading users")}}
 if(s.loadingUsers)LinearProgressIndicator(Modifier.fillMaxWidth())
 if(s.peopleLoaded&&s.users.isEmpty()&&s.peopleError==null&&!s.loadingUsers)Text("No users were returned for this campus.")
 LazyColumn(Modifier.fillMaxWidth().height(SchoolOSSize.pickerListMax),verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.xs)){
  items(s.users,key={it.id}){user->val selected=user.id in s.draft.audience.users
   SchoolOSListRow(user.label,if(selected)"Selected" else "Tap to select",onClick=if(enabled&&s.userView){{onToggle(user.id)}}else null,icon=if(selected)Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank)
  }
 }
 if(s.userMore&&s.userView)SchoolOSOutlinedButton(onMore,enabled=enabled&&!s.loadingUsers){Text("Load more users")}
 SchoolOSButton(onDone){Text("Done (${s.draft.audience.users.size})")}
}
@Composable private fun BroadcastInsertField(d:ComposeBroadcastDraft,onChange:(ComposeBroadcastDraft)->Unit,enabled:Boolean,plain:Boolean){
 var open by remember{mutableStateOf(false)}
 SchoolOSOutlinedButton({open=true},enabled=enabled&&d.fillIns.isNotEmpty()){Text("Insert field")}
 if(open)SchoolOSSheet("Insert a shared field",{open=false}){
  Text("The same value will appear for every recipient. The field is added at the end of this message.",style=MaterialTheme.typography.bodySmall)
  d.fillIns.forEach{field->SchoolOSListRow(field.name,field.value.ifBlank{"Value not entered"},onClick={onChange(d.insertFillIn(field.key,plain));open=false})}
 }
}
@Composable internal fun BroadcastFillInFields(d:ComposeBroadcastDraft,onChange:(ComposeBroadcastDraft)->Unit,enabled:Boolean){
 var add by remember{mutableStateOf(false)}
 SchoolOSCollapsibleSection("Fill-in fields","${d.fillIns.size} shared fields",initiallyExpanded=d.fillIns.isEmpty()){
  Text("Create reusable values such as Student name = Ada or Fee deadline = 30 November. Every recipient gets the same value. Use Insert template variable for recipient fields advertised by your backend.",style=MaterialTheme.typography.bodySmall)
  d.fillIns.forEach{field->
   SchoolOSTextField(field.value,{onChange(d.fillInValue(field.key,it))},field.name,enabled=enabled,singleLine=false)
   SchoolOSTextButton({onChange(d.removeFillIn(field.key))},enabled=enabled){Text("Remove ${field.name}")}
  }
  SchoolOSOutlinedButton({add=true},enabled=enabled){Text("+ Add field")}
 }
 if(add){var name by remember{mutableStateOf("")};var value by remember{mutableStateOf("")};var error by remember{mutableStateOf<String?>(null)}
  SchoolOSFormContainer("Add fill-in field",{add=false},{runCatching{d.addFillIn(name,value)}.onSuccess{onChange(it);add=false}.onFailure{error=it.message}},valid=name.isNotBlank()&&enabled,changed=name.isNotBlank()||value.isNotBlank(),error=error,saveLabel="Add field"){
   SchoolOSTextField(name,{name=it;error=null},"Field name",placeholder="Student name",enabled=enabled)
   SchoolOSTextField(value,{value=it},"Shared value",placeholder="Ada",singleLine=false,enabled=enabled)
   Text("This value is shared by everyone receiving the broadcast.",style=MaterialTheme.typography.bodySmall)
  }
 }
}

@Composable private fun BroadcastComposeAttachments(s:AnnouncementBroadcastState,vm:AnnouncementBroadcastViewModel,enabled:Boolean){
 val d=s.draft
 var remove by remember{mutableStateOf<com.empuci.schoolmgt.feature.broadcast.data.BroadcastSavedAttachment?>(null)}
 DisposableEffect(Unit){onDispose{vm.attachmentBusy(false)}}
 SchoolOSCollapsibleSection("Attachments","${s.savedAttachments.size+d.attachments.orEmpty().size} files",initiallyExpanded=s.savedAttachments.isNotEmpty()){
  Text("Up to 5 files, 10 MB each. Saved files are kept when you add new ones.",style=MaterialTheme.typography.bodySmall)
  s.savedAttachments.forEach{file->
   SchoolOSKeyValueRow(file.fileName,"${(file.sizeBytes+1023)/1024} KB · saved")
   SchoolOSTextButton({vm.downloadAttachment(file.id)},enabled=enabled){Text("Download")}
   SchoolOSTextButton({remove=file},enabled=enabled){Text("Remove saved file")}
  }
  d.attachments.orEmpty().forEachIndexed{index,file->
   SchoolOSKeyValueRow(file.fileName,"${(file.sizeBytes+1023)/1024} KB · new")
   SchoolOSTextButton({vm.edit(d.copy(attachments=d.attachments.orEmpty().filterIndexed{i,_->i!=index}))},enabled=enabled){Text("Remove new file")}
  }
  com.empuci.schoolmgt.feature.communication.BroadcastAttachmentPicker(enabled&&s.savedAttachments.size+d.attachments.orEmpty().size<5,com.empuci.schoolmgt.feature.communication.BROADCAST_FILE_LIMIT,vm::addAttachment,vm::fileError,vm::attachmentBusy)
 }
 remove?.let{file->AlertDialog(onDismissRequest={remove=null},title={Text("Remove saved attachment?")},text={Text("${file.fileName} will be removed from the saved draft immediately, even if you discard other edits.")},dismissButton={SchoolOSTextButton({remove=null}){Text("Cancel")}},confirmButton={SchoolOSButton({remove=null;vm.removeSavedAttachment(file.id)},enabled=enabled){Text("Remove")}})}
}

/** Lets the sender choose between sending immediately and scheduling a delivery time. */
@Composable internal fun BroadcastScheduleSection(d:ComposeBroadcastDraft,onChange:(ComposeBroadcastDraft)->Unit,enabled:Boolean){
 SchoolOSFormSection("Delivery time"){
  SchoolOSSwitchRow("Schedule for later",d.scheduleOn,{on->onChange(d.copy(scheduleOn=on))},description="Pick when this broadcast goes out. Times use this device's time zone (${deviceTimeZoneId()}).",enabled=enabled)
  if(d.scheduleOn){
   SchoolOSDateField(d.scheduleDate,{onChange(d.copy(scheduleDate=it))},"Send date *",enabled=enabled)
   BroadcastTimeField(d.scheduleTime,{onChange(d.copy(scheduleTime=it))},"Send time *",enabled)
   if(!d.scheduleValid)Text("Choose a date and time at least a minute from now.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
  }
 }
}
