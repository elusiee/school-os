package com.empuci.schoolmgt.feature.reports
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.security.*
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

enum class ReportsTab(val title:String){REPORTS("Reports"),AUDIT("Audit trail")}
data class ReportsState(val branch:String?=null,val tab:ReportsTab=ReportsTab.REPORTS,val reports:List<ReportJob> = emptyList(),val audit:List<AuditRecord> = emptyList(),val filter:AuditFilter=AuditFilter(),
 val page:Int=0,val more:Boolean=false,val selected:ReportJob?=null,val auditDetail:AuditRecord?=null,val file:ReportFile?=null,val loading:Boolean=false,val busy:Boolean=false,
 val error:String?=null,val notice:String?=null,val completed:Int=0,val denied:Set<String> = emptySet(),val uncertain:Boolean=false,val reviewedRefresh:Boolean=false)
class ReportsViewModel(private val repository:ReportsRepository,private val session:SessionManager):ViewModel(){
 private val mutable=MutableStateFlow(ReportsState());val state=mutable.asStateFlow();private var work:Job?=null;private var generation=0
 init{viewModelScope.launch{combine(session.state,session.activeBranchId){s,b->(s as? SessionState.SignedIn)?.session to b}.distinctUntilChanged().collect{(user,b)->
  work?.cancel();generation++;mutable.value=ReportsState(branch=if(user==null)null else b);if(user!=null&&b!=null)refresh()
 }}}
 private fun run(operation:String,write:Boolean=false,task:suspend()->Unit){
  val s=mutable.value;if(s.loading||s.busy||operation in s.denied||(write&&s.uncertain))return
  if(s.branch==null||session.state.value !is SessionState.SignedIn||session.activeBranchId.value!=s.branch){mutable.value=s.copy(error="Sign in and select a campus");return}
  val token=generation;mutable.value=s.copy(loading=!write,busy=write,error=null)
  work=viewModelScope.launch{try{task()}catch(e:CancellationException){throw e}catch(e:Exception){if(token==generation){val unknown=write&&e !is IllegalArgumentException&&(e !is SchoolApiHttpException||e.statusCode>=500)
   mutable.value=mutable.value.copy(error=e.message?:"Reports request failed",denied=if(e is SchoolApiHttpException&&e.statusCode==403)mutable.value.denied+operation else mutable.value.denied,uncertain=mutable.value.uncertain||unknown,reviewedRefresh=if(unknown)false else mutable.value.reviewedRefresh)
  }}finally{if(token==generation)mutable.value=mutable.value.copy(loading=false,busy=false)}}
 }
 private suspend fun load(more:Boolean=false){
  val s=mutable.value;val page=if(more)s.page+1 else 0
  when(s.tab){
   ReportsTab.REPORTS->{val r=repository.reports(page);currentCoroutineContext().ensureActive();require(r.page==page){"The server repeated a report page"};val rows=r.rows.filter{it.branch==null||it.branch==s.branch}
    mutable.value=mutable.value.copy(reports=if(more)(s.reports+rows).distinctBy{it.id}else rows,page=page,more=r.more,reviewedRefresh=s.uncertain||s.reviewedRefresh)}
   ReportsTab.AUDIT->{val r=repository.audit(s.filter,page);currentCoroutineContext().ensureActive();require(r.page==page){"The server repeated an audit page"};val rows=r.rows.filter{it.branch==null||it.branch==s.branch}
    mutable.value=mutable.value.copy(audit=if(more)(s.audit+rows).distinctBy{it.id}else rows,page=page,more=r.more)}
  }
 }
 fun refresh()=run(if(mutable.value.tab==ReportsTab.REPORTS)"reports" else "audit"){load()}
 fun more()=run(if(mutable.value.tab==ReportsTab.REPORTS)"reports" else "audit"){if(mutable.value.more)load(true)}
 fun tab(value:ReportsTab){val s=mutable.value;if(s.loading||s.busy)return;mutable.value=s.copy(tab=value,page=0,more=false,error=null,selected=null,auditDetail=null,file=null);refresh()}
 fun filters(value:AuditFilter){val s=mutable.value;if(s.loading||s.busy)return;if(!value.valid){mutable.value=s.copy(error="Choose a valid UTC date range; From must not be after Through");return};mutable.value=s.copy(filter=value,audit=emptyList(),page=0,more=false);refresh()}
 fun open(id:String)=run("detail"){
  val r=repository.report(id);currentCoroutineContext().ensureActive();require(r.id==id&&(r.branch==null||r.branch==mutable.value.branch)){"The report does not belong to the selected campus"};mutable.value=mutable.value.copy(selected=r,file=null)
 }
 fun openAudit(row:AuditRecord){if(!mutable.value.loading&&!mutable.value.busy&&mutable.value.audit.any{it.id==row.id})mutable.value=mutable.value.copy(auditDetail=row)}
 fun close(){if(!mutable.value.busy&&!mutable.value.loading)mutable.value=mutable.value.copy(selected=null,auditDetail=null,file=null)}
 fun create(draft:ReportDraft)=run("create",true){
  require(draft.valid){"Enter the report type"};val row=repository.create(draft);currentCoroutineContext().ensureActive()
  check(row.branch==null||row.branch==mutable.value.branch){"Unexpected campus in the response. Review report history before requesting again."}
  mutable.value=mutable.value.copy(completed=mutable.value.completed+1,notice="Report request saved: ${row.status.lowercase()}",reports=(listOf(row)+mutable.value.reports).distinctBy{it.id},selected=null,file=null)
 }
 fun download(printable:Boolean)=run(if(printable)"print" else "export"){
  val selected=mutable.value.selected?:error("Open a report first")
  mutable.value=mutable.value.copy(file=null)
  val latest=repository.report(selected.id);currentCoroutineContext().ensureActive()
  require(latest.id==selected.id&&(latest.branch==null||latest.branch==mutable.value.branch)){"Report context changed. Reopen the report."}
  mutable.value=mutable.value.copy(selected=latest,reports=mutable.value.reports.map{if(it.id==latest.id)latest else it})
  require(latest.ready){"This report is ${latest.status.lowercase()}. Refresh its status before downloading."}
  val file=repository.file(latest.id,printable);currentCoroutineContext().ensureActive();mutable.value=mutable.value.copy(file=file)
 }
 fun acknowledgeReview(){if(!mutable.value.busy&&!mutable.value.loading&&mutable.value.uncertain&&mutable.value.reviewedRefresh)mutable.value=mutable.value.copy(uncertain=false,reviewedRefresh=false,error=null)}
 fun fileError(message:String){mutable.value=mutable.value.copy(error=message)}
 fun saved(message:String){mutable.value=mutable.value.copy(notice=message)}
 fun clearNotice(){mutable.value=mutable.value.copy(notice=null)}
}
