package com.empuci.schoolmgt.feature.broadcast.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.broadcast.data.*
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class,ExperimentalLayoutApi::class)
@Composable fun BroadcastHistoryRoute(onBack:()->Unit,vm:BroadcastHistoryViewModel=koinViewModel(),onEdit:(BroadcastHistoryItem)->Unit={},onCompose:()->Unit={},initialId:String?=null){
 val s by vm.state.collectAsStateWithLifecycle()
 var confirm by remember{mutableStateOf<String?>(null)}
 var second by remember{mutableStateOf(false)}
 var pending by remember(initialId){mutableStateOf(initialId)}
 val lifecycle=LocalLifecycleOwner.current.lifecycle
 LaunchedEffect(pending,s.allowed,s.busy){if(pending!=null&&s.allowed&&!s.busy){val id=pending!!;pending=null;vm.open(id)}}
 LaunchedEffect(lifecycle,s.detail?.id,s.detail?.status?.active){val id=s.detail?.id?:return@LaunchedEffect;lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED){vm.pollDetail(id)}}
 LaunchedEffect(s.detail?.id){confirm=null;second=false}
 Scaffold(containerColor=MaterialTheme.colorScheme.background,topBar={SchoolOSTopBar("Broadcast history",leading={SchoolOSIconAction(onClick=onBack,description="Back",icon=Icons.Default.ArrowBack)},actions={
  if(s.canPublish)SchoolOSIconAction(onClick=onCompose,enabled=!s.busy,description="Compose broadcast",icon=Icons.Default.Add)
  SchoolOSIconAction(onClick={vm.load(0)},enabled=s.allowed&&!s.busy,description="Refresh",icon=Icons.Default.Refresh)
 })}){padding->
  PullToRefreshBox(isRefreshing=s.busy&&s.detail==null,onRefresh={vm.load(0)},modifier=Modifier.fillMaxSize().padding(padding)){
   LazyColumn(Modifier.fillMaxSize().padding(SchoolOSSpace.screen),verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.md)){
    item{FlowRow(horizontalArrangement=Arrangement.spacedBy(SchoolOSSpace.xs)){BroadcastFilter.entries.forEach{filter->FilterChip(s.filter==filter,{vm.filter(filter)},enabled=s.allowed&&!s.busy,label={Text(filter.label)})}}}
    if(!s.allowed)item{Text("Viewing broadcasts requires ANNOUNCEMENT_VIEW.")}
    s.notice?.let{item{Text(it)}};s.error?.let{item{SchoolOSErrorBanner(it)}}
    if(s.canPublish)item{SchoolOSCenteredAction{SchoolOSTextButton(vm::catalog,enabled=!s.busy){Text("Available template fields")}}}
    if(s.page?.rows?.isEmpty()==true)item{Text("No broadcasts in this filter.")}
    items(s.page?.rows.orEmpty(),key={it.id}){row->Card(Modifier.fillMaxWidth(),shape=SchoolOSShape.card,border=androidx.compose.foundation.BorderStroke(SchoolOSSize.hairline,MaterialTheme.colorScheme.outline),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
     Column(Modifier.padding(SchoolOSSpace.card),verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.sm)){
      Row(horizontalArrangement=Arrangement.spacedBy(SchoolOSSpace.sm)){Icon(when(row.channel){"EMAIL"->Icons.Default.Email;"SMS","WHATSAPP"->Icons.Default.Message;"IN_APP"->Icons.Default.Notifications;else->Icons.Default.Campaign},null,Modifier.size(SchoolOSSize.icon));Text(row.title,style=MaterialTheme.typography.titleMedium)}
      Text(row.channel,style=MaterialTheme.typography.bodySmall);BroadcastStatusChip(row.status)
      Text("Created: ${broadcastTimeText(row.createdAt)}",style=MaterialTheme.typography.bodySmall)
      row.scheduledFor?.let{Text("Scheduled for: ${broadcastLocalTimeText(it)}",style=MaterialTheme.typography.bodySmall)}
      row.dispatchedAt?.let{Text("Dispatched: ${broadcastTimeText(it)}",style=MaterialTheme.typography.bodySmall)}
      if(row.total>0)Text("${row.sent}/${row.total} sent")
      SchoolOSCenteredAction{SchoolOSTextButton({if(row.canEdit&&s.canPublish){vm.close();onEdit(row)}else vm.open(row.id)},enabled=!s.busy){Text(if(row.canEdit&&s.canPublish)(if(row.status==BroadcastStatus.SCHEDULED)"Edit schedule" else "Open draft") else "Details")}}
      if(row.canEdit&&s.canPublish)SchoolOSCenteredAction{SchoolOSTextButton({vm.open(row.id)},enabled=!s.busy){Text("Draft details")}}
     }
    }}
    s.page?.let{page->item{SchoolOSActionGroup{
     SchoolOSTextButton({vm.load(page.number-1)},enabled=!s.busy&&page.number>0){Text("Previous")}
     Text("Page ${page.number+1}")
     SchoolOSTextButton({vm.load(page.number+1)},enabled=!s.busy&&page.hasNext){Text("Next")}
    }}}
   }
  }
 }
 s.detail?.let{row->SchoolOSSheet(row.title,vm::close){
  LazyColumn(Modifier.fillMaxWidth().heightIn(max=SchoolOSSize.dialogBodyMax),verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.sm)){
   item{
    BroadcastStatusChip(row.status);Text(row.message)
    SchoolOSKeyValueRow("Channel",row.channel)
    SchoolOSKeyValueRow("Created",broadcastTimeText(row.createdAt));SchoolOSKeyValueRow("Updated",broadcastTimeText(row.updatedAt))
    row.scheduledFor?.let{SchoolOSKeyValueRow("Scheduled for",broadcastLocalTimeText(it))}
    row.dispatchedAt?.let{SchoolOSKeyValueRow("Dispatched",broadcastTimeText(it))}
    row.error?.let{SchoolOSErrorBanner(it)}
    Text("Attempt ${row.attempts} of 5"+if(row.status==BroadcastStatus.PENDING&&row.nextAttemptAt!=null)", next try at ${broadcastTimeText(row.nextAttemptAt)}"else "")
    SchoolOSKeyValueRow("Delivery counts","${row.sent} sent · ${row.failed} failed · ${row.pending} pending / ${row.total}")
    s.notice?.let{Text(it)};s.error?.let{SchoolOSErrorBanner(it)}
    if(s.uncertain)Text("The action outcome is unknown. Refresh before another attempt.")
    SchoolOSCenteredAction{SchoolOSTextButton({vm.open(row.id)},enabled=!s.busy){Text("Refresh details")}}
    if(row.canEdit&&s.canPublish){
     SchoolOSCenteredAction{SchoolOSOutlinedButton({vm.close();onEdit(row)},enabled=!s.busy&&!s.uncertain){Text(if(row.status==BroadcastStatus.SCHEDULED)"Edit schedule" else "Edit draft")}}
     SchoolOSCenteredAction{SchoolOSButton({confirm="send"},enabled=!s.busy&&!s.uncertain){Text("Send now")}}
     SchoolOSCenteredAction{SchoolOSOutlinedButton({confirm="delete"},enabled=!s.busy&&!s.uncertain){Text(if(row.status==BroadcastStatus.SCHEDULED)"Cancel and delete" else "Delete draft")}}
    }
    if(row.canRetry&&s.canPublish)SchoolOSCenteredAction{SchoolOSButton({confirm="retry"},enabled=!s.busy&&!s.uncertain){Text("Retry")}}
    if(row.status.hasReport&&s.canPublish){Text("Recipient deliveries",style=MaterialTheme.typography.titleSmall);SchoolOSTextButton(vm::deliveries,enabled=!s.busy){Text("Refresh delivery report")};if(s.deliveries?.isEmpty()==true)Text("No delivery records returned.")}
   }
   if(row.status.hasReport&&s.canPublish)items(s.deliveries.orEmpty()){delivery->Column{
    Text(delivery.recipient,style=MaterialTheme.typography.titleSmall);Text("${delivery.channel} · ${delivery.status} · ${delivery.attempts} attempt(s)")
    delivery.provider?.let{Text(it)};delivery.sentAt?.let{Text(broadcastTimeText(it))};delivery.error?.let{SchoolOSErrorBanner(it)}
   }}
  }
 }}
 s.variables?.let{fields->SchoolOSSheet("Available template fields",vm::close){LazyColumn(Modifier.heightIn(max=SchoolOSSize.pickerListMax)){items(fields){field->SchoolOSListRow(field.label,field.description+"\nExample: "+field.example)}}}}
 confirm?.let{action->AlertDialog(onDismissRequest={confirm=null;second=false},title={Text(if(action=="delete")"Delete draft?"else if(action=="retry")"Retry failed deliveries?"else "Send saved draft?")},text={Text(if(action=="delete")"This permanently deletes the draft."else if(action=="retry")"Only recipients who have not received this broadcast will be retried."else "This will be sent to the selected audience saved with this draft. Confirm that audience is correct.")},dismissButton={SchoolOSTextButton({confirm=null;second=false}){Text("Cancel")}},confirmButton={SchoolOSButton({if(action=="send"&&!second)second=true else{confirm=null;second=false;vm.action(action)}},enabled=!s.busy&&!s.uncertain&&s.canPublish){Text(if(action=="send"&&!second)"Continue"else "Confirm")}})}
}

@Composable internal fun BroadcastStatusChip(status:BroadcastStatus){
 val palette=LocalSchoolOSStatus.current
 val (background,foreground)=when(status){
  BroadcastStatus.COMPLETED->palette.success to palette.onSuccess
  BroadcastStatus.PARTIALLY_FAILED->palette.warning to palette.onWarning
  BroadcastStatus.FAILED->palette.error to palette.onError
  BroadcastStatus.SCHEDULED->MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
  BroadcastStatus.PENDING,BroadcastStatus.PROCESSING->MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
  else->MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
 }
 Row(horizontalArrangement=Arrangement.spacedBy(SchoolOSSpace.sm),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
  SchoolOSLabelPill(status.label,background,foreground)
  if(status.active)CircularProgressIndicator(Modifier.size(SchoolOSSize.icon),strokeWidth=SchoolOSSize.progressStroke)
 }
}
