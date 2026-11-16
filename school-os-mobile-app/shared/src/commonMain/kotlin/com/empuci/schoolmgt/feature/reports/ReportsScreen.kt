package com.empuci.schoolmgt.feature.reports
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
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
fun ReportsRoute(onBack:()->Unit,vm:ReportsViewModel=koinViewModel()){
 val state by vm.state.collectAsStateWithLifecycle();key(state.branch){ReportsScreen(state,vm,onBack)}
}
@Composable
internal expect fun ReportFileActions(file:ReportFile,enabled:Boolean,onBusy:(Boolean)->Unit,onError:(String)->Unit,onSaved:(String)->Unit)
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun ReportsScreen(s:ReportsState,vm:ReportsViewModel,onBack:()->Unit){
 var creating by remember{mutableStateOf(false)};var filtering by remember{mutableStateOf(false)};var reviewUnknown by remember{mutableStateOf(false)}
 var nativeBusy by remember{mutableStateOf(false)};var query by rememberSaveable(s.tab){mutableStateOf("")}
 val active=s.branch!=null&&!s.loading&&!s.busy&&!nativeBusy;val snack=remember{SnackbarHostState()}
 SchoolOSNavigationDraftGuard(creating||filtering,s.busy||s.loading||nativeBusy)
 BackHandler(enabled=!creating&&!filtering&&s.selected==null&&s.auditDetail==null){if(active)onBack()}
 LaunchedEffect(s.completed){creating=false};LaunchedEffect(s.notice){s.notice?.let{snack.showSnackbar(it);vm.clearNotice()}}
 Scaffold(containerColor=MaterialTheme.colorScheme.background,snackbarHost={SnackbarHost(snack)},topBar={
  SchoolOSTopBar("Reports & audit",leading={SchoolOSIconAction(onClick=onBack,enabled=!s.busy&&!s.loading&&!nativeBusy,description="Back",icon=Icons.Default.ArrowBack)},actions={
   SchoolOSIconAction(onClick=vm::refresh,enabled=active,description="Refresh reports and audit",icon=Icons.Default.Refresh)
  })
 }){padding->Column(Modifier.fillMaxSize().padding(padding).padding(horizontal=SchoolOSSpace.md),verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.sm)){
  if(s.branch==null)Text("Select a campus to open reports and audit.")
  s.error?.let{SchoolOSErrorBanner(it)};if(s.loading)LinearProgressIndicator(Modifier.fillMaxWidth())
  SchoolOSSegmented(s.tab,ReportsTab.entries.map{it to it.title},vm::tab,enabled=active)
  val denied=(if(s.tab==ReportsTab.REPORTS)"reports" else "audit") in s.denied
  if(denied)Text("Access to this section was denied by the server. Sign in again after your permissions are updated.")
  if(s.tab==ReportsTab.REPORTS){
   SchoolOSButton(onClick={creating=true},enabled=active&&!s.uncertain&&"create" !in s.denied){Text("Request report")}
   if("create" in s.denied)Text("Report creation was denied. Existing reports may still be available.",style=MaterialTheme.typography.bodySmall)
   if(s.uncertain){Text("The request outcome is uncertain. Refresh and review report history before requesting again.",style=MaterialTheme.typography.bodySmall)
    SchoolOSOutlinedButton(onClick={reviewUnknown=true},enabled=active&&s.reviewedRefresh){Text("I reviewed report history")}}
  }else{
   SchoolOSOutlinedButton(onClick={filtering=true},enabled=active){Text("Filter audit trail")}
   if(s.filter!=AuditFilter()){
    Text(listOfNotNull(s.filter.action.takeIf{it.isNotBlank()},s.filter.entityType.takeIf{it.isNotBlank()},s.filter.fromDate.takeIf{it.isNotBlank()}?.let{"From $it UTC"},s.filter.toDate.takeIf{it.isNotBlank()}?.let{"Through $it UTC"}).joinToString(" · "),style=MaterialTheme.typography.bodySmall)
    SchoolOSTextButton(onClick={vm.filters(AuditFilter())},enabled=active){Text("Clear filters")}
   }
  }
  SchoolOSTextField(query,{query=it},"Search loaded records",enabled=active)
  LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.sm)){
   if(s.tab==ReportsTab.REPORTS){
    val rows=s.reports.filter{it.type.contains(query,true)||it.status.contains(query,true)}
    if(rows.isEmpty()&&!s.loading&&!denied)item{Text("No matching report jobs loaded.")}
    items(rows,key={it.id}){r->SchoolOSListRow(r.type,"${r.status} · ${r.created?.replace('T',' ')?:"Date unavailable"}",onClick=if(active){{vm.open(r.id)}}else null,icon=Icons.Default.Assessment)}
   }else{
    val rows=s.audit.filter{it.action.contains(query,true)||it.entityType.contains(query,true)||it.details.orEmpty().contains(query,true)}
    if(rows.isEmpty()&&!s.loading&&!denied)item{Text("No matching audit records loaded.")}
    items(rows,key={it.id}){r->SchoolOSListRow(r.action.replace('_',' '),"${r.entityType}\n${r.created?.replace('T',' ')?:"Date unavailable"}",onClick=if(active){{vm.openAudit(r)}}else null,icon=Icons.Default.History)}
   }
   if(s.more)item{SchoolOSCenteredAction{SchoolOSOutlinedButton(onClick=vm::more,enabled=active){Text("Load more")}}}
  }
 }}
 s.selected?.let{r->SchoolOSSheet(r.type,{if(active)vm.close()}){
  SchoolOSKeyValueRow("Status",r.status);SchoolOSKeyValueRow("Requested",r.created?.replace('T',' ')?:"—");SchoolOSKeyValueRow("Completed",r.completed?.replace('T',' ')?:"—")
  r.parameters?.let{Text("Parameters",style=MaterialTheme.typography.titleSmall);SelectionContainer{Text(it)}}
  if(!r.ready)Text(if(r.status=="FAILED")"The backend reported that this job failed. Review the request parameters or contact your administrator." else "Refresh status when processing has finished. Downloads are available for completed reports.")
  SchoolOSCenteredAction{
   SchoolOSOutlinedButton(onClick={vm.open(r.id)},enabled=active&&"detail" !in s.denied){Text("Refresh status")}
   SchoolOSButton(onClick={vm.download(false)},enabled=active&&r.ready&&"export" !in s.denied){Text("Prepare export")}
   SchoolOSOutlinedButton(onClick={vm.download(true)},enabled=active&&r.ready&&"print" !in s.denied){Text("Prepare printable copy")}
  }
  s.file?.let{f->Text(f.name,style=MaterialTheme.typography.titleSmall);Text("${(f.bytes.size+1023)/1024} KB · ${f.mime}",style=MaterialTheme.typography.bodySmall)
   ReportFileActions(f,active,{nativeBusy=it},vm::fileError,vm::saved)
  }
  s.error?.let{SchoolOSErrorBanner(it)}
 }}
 s.auditDetail?.let{r->SchoolOSSheet("Audit record",vm::close){
  SchoolOSKeyValueRow("Action",r.action);SchoolOSKeyValueRow("Entity",r.entityType);SchoolOSKeyValueRow("Recorded",r.created?.replace('T',' ')?:"—")
  Text("Details",style=MaterialTheme.typography.titleSmall);SelectionContainer{Text(r.details?.takeIf{it.isNotBlank()}?:"No additional details supplied.")}
  var references by remember(r.id){mutableStateOf(false)}
  SchoolOSTextButton(onClick={references=!references}){Text(if(references)"Hide references" else "Show references")}
  if(references)SelectionContainer{Column{SchoolOSKeyValueRow("Record",r.id);SchoolOSKeyValueRow("Actor",r.actor?:"—");SchoolOSKeyValueRow("Entity",r.entityId?:"—")}}
 }}
 if(creating)ReportRequestForm(s,{creating=false},vm::create)
 if(filtering)AuditFilterForm(s.filter,{filtering=false}){value->filtering=false;vm.filters(value)}
 if(reviewUnknown)AlertDialog(onDismissRequest={reviewUnknown=false},title={Text("Start another report request?")},text={Text("Confirm that you refreshed and reviewed report history. The previous request may already exist; requesting again can create another job.")},dismissButton={SchoolOSTextButton(onClick={reviewUnknown=false}){Text("Cancel")}},confirmButton={SchoolOSButton(onClick={reviewUnknown=false;vm.acknowledgeReview()}){Text("History reviewed")}})
}
@Composable
internal fun ReportRequestForm(s:ReportsState,onClose:()->Unit,onRequest:(ReportDraft)->Unit){
 var draft by remember{mutableStateOf(ReportDraft())};var review by remember{mutableStateOf(false)}
 SchoolOSFormContainer("Request report",onClose,{review=true},draft.valid&&!s.uncertain&&"create" !in s.denied,draft!=ReportDraft(),s.busy,s.error,"Review request"){ReportRequestFields(draft,{draft=it})}
 if(review)AlertDialog(onDismissRequest={if(!s.busy)review=false},title={Text("Request this report?")},text={Column{Text(draft.type);if(draft.parameters.isNotBlank())Text(draft.parameters);Text("The server will create a report job. Completion may take time.");s.error?.let{SchoolOSErrorBanner(it)}}},dismissButton={SchoolOSTextButton(onClick={review=false},enabled=!s.busy){Text("Cancel")}},confirmButton={SchoolOSButton(onClick={onRequest(draft)},enabled=!s.busy&&!s.uncertain&&"create" !in s.denied){Text(if(s.busy)"Submitting…" else "Request report")}})
}
@Composable
internal fun ReportRequestFields(d:ReportDraft,onChange:(ReportDraft)->Unit){
 SchoolOSTextField(d.type,{onChange(d.copy(type=it))},"Report type")
 Text("Enter a report type configured by your school.",style=MaterialTheme.typography.bodySmall)
 SchoolOSTextField(d.parameters,{onChange(d.copy(parameters=it))},"Parameters (optional)",singleLine=false)
 Text("Use the parameter text required by that report.",style=MaterialTheme.typography.bodySmall)
}
@Composable
internal fun AuditFilterForm(initial:AuditFilter,onClose:()->Unit,onApply:(AuditFilter)->Unit){
 var draft by remember(initial){mutableStateOf(initial)}
 SchoolOSFormContainer("Filter audit trail",onClose,{onApply(draft)},draft.valid,draft!=initial,saveLabel="Apply filters"){AuditFilterFields(draft,{draft=it});SchoolOSTextButton(onClick={draft=AuditFilter()}){Text("Reset fields")}}
}
@Composable
internal fun AuditFilterFields(d:AuditFilter,onChange:(AuditFilter)->Unit){
 SchoolOSTextField(d.action,{onChange(d.copy(action=it))},"Action (optional)")
 SchoolOSTextField(d.entityType,{onChange(d.copy(entityType=it))},"Entity type (optional)")
 SchoolOSDateField(d.fromDate,{onChange(d.copy(fromDate=it))},"From date (UTC)")
 SchoolOSDateField(d.toDate,{onChange(d.copy(toDate=it))},"Through date (UTC)")
 Text("Dates include the full UTC day. Leave a date blank for an open-ended range.",style=MaterialTheme.typography.bodySmall)
 if(!d.valid)Text("Choose valid dates with From on or before Through.")
}
