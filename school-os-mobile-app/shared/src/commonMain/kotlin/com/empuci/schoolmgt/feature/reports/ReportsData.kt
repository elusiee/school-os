package com.empuci.schoolmgt.feature.reports

import com.empuci.schoolmgt.core.network.*
import com.empuci.schoolmgt.core.ui.components.SchoolOSCalendar
import com.empuci.schoolmgt.feature.communication.commRows
import io.ktor.client.request.setBody
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.utils.io.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

internal fun JsonObject.reportText(key:String)=(get(key) as? JsonPrimitive)?.contentOrNull
internal fun reportId(id:String)=id.also{require(Regex("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}").matches(it)){"Invalid report record reference"}}
data class ReportJob(val id:String,val type:String,val parameters:String?,val status:String,val created:String?,val completed:String?,val branch:String?){val ready get()=status=="COMPLETED"}
data class AuditRecord(val id:String,val actor:String?,val action:String,val entityType:String,val entityId:String?,val details:String?,val created:String?,val branch:String?)
data class ReportPage<T>(val rows:List<T>,val page:Int,val more:Boolean)
data class ReportDraft(val type:String="",val parameters:String=""){val valid get()=type.isNotBlank()}
data class AuditFilter(val action:String="",val entityType:String="",val fromDate:String="",val toDate:String=""){
    val valid get()=(fromDate.isBlank()||SchoolOSCalendar.epochMillis(fromDate)!=null)&&(toDate.isBlank()||SchoolOSCalendar.epochMillis(toDate)!=null)&&(fromDate.isBlank()||toDate.isBlank()||fromDate<=toDate)
    val from get()=fromDate.takeIf{it.isNotBlank()}?.plus("T00:00:00Z")
    val to get()=toDate.takeIf{it.isNotBlank()}?.plus("T23:59:59.999999999Z")
}
const val REPORT_FILE_LIMIT=20*1024*1024
data class ReportFile(val name:String,val mime:String,val bytes:ByteArray){val pdf get()=bytes.size>=5&&bytes.copyOfRange(0,5).decodeToString()=="%PDF-"}
internal fun reportJob(o:JsonObject)=ReportJob(o.reportText("id")?:error("Missing report reference"),o.reportText("reportType")?:"Report",o.reportText("parameters"),o.reportText("status")?:"UNKNOWN",o.reportText("createdAt"),o.reportText("completedAt"),o.reportText("branchId"))
internal fun auditRecord(o:JsonObject)=AuditRecord(o.reportText("id")?:error("Missing audit reference"),o.reportText("actorId"),o.reportText("action")?:"Activity",o.reportText("entityType")?:"Record",o.reportText("entityId"),o.reportText("details"),o.reportText("createdAt"),o.reportText("branchId"))
internal fun reportBody(d:ReportDraft)=buildJsonObject{require(d.valid){"Enter a report type"};put("reportType",d.type.trim());put("parameters",d.parameters.takeIf{it.isNotBlank()}?.let{JsonPrimitive(it)}?:JsonNull)}
internal fun reportFile(bytes:ByteArray,contentType:String?,disposition:String?,printable:Boolean,id:String):ReportFile{
    require(bytes.isNotEmpty()){ "The report file is empty" };require(bytes.size<=REPORT_FILE_LIMIT){"This report exceeds the 20 MB mobile download limit"}
    val mime=contentType?.substringBefore(';')?.trim()?.takeIf{it.isNotBlank()&&it!="application/octet-stream"}
        ?:if(bytes.size>=5&&bytes.copyOfRange(0,5).decodeToString()=="%PDF-")"application/pdf" else "application/octet-stream"
    // HTTP filenames are data, never filesystem paths. No URLs, tokens or directories are opened.
    val header=disposition?.let{runCatching{ContentDisposition.parse(it).parameter(ContentDisposition.Parameters.FileName)}.getOrNull()}
    val safe=header?.substringAfterLast('/')?.substringAfterLast('\\')?.map{if(it.isLetterOrDigit()||it in " ._-()")it else '_'}?.joinToString("")?.trim(' ','.')?.take(120)?.takeIf{it.isNotBlank()}
    val extension=when(mime){"application/pdf"->"pdf";"text/csv"->"csv";"text/plain"->"txt";"text/html"->"html";"application/zip"->"zip";"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"->"xlsx";else->"bin"}
    return ReportFile(safe?:"report-${id.take(8)}-${if(printable) "print" else "export"}.$extension",mime,bytes)
}
interface ReportsRepository{
    suspend fun reports(page:Int):ReportPage<ReportJob>
    suspend fun report(id:String):ReportJob
    suspend fun create(draft:ReportDraft):ReportJob
    suspend fun file(id:String,printable:Boolean):ReportFile
    suspend fun audit(filter:AuditFilter,page:Int):ReportPage<AuditRecord>
}
class ReportsApi(private val client:AuthenticatedSchoolApiClient):ReportsRepository{
    private val scope=SchoolRequestScope.ACTIVE_BRANCH
    override suspend fun reports(page:Int):ReportPage<ReportJob>{
        require(page>=0);val raw=client.request("/reports/jobs",HttpMethod.Get,scope){url.parameters.append("page",page.toString());url.parameters.append("size","20")}.bodyAsText()
        val(rows,p,more)=commRows(raw,page);return ReportPage(rows.map(::reportJob),p,more)
    }
    override suspend fun report(id:String)=reportJob(Json.parseToJsonElement(client.get("/reports/jobs/${reportId(id)}",scope).bodyAsText()).jsonObject)
    override suspend fun create(draft:ReportDraft)=reportJob(Json.parseToJsonElement(client.request("/reports/jobs",HttpMethod.Post,scope){contentType(ContentType.Application.Json);setBody(reportBody(draft).toString())}.bodyAsText()).jsonObject)
    override suspend fun audit(filter:AuditFilter,page:Int):ReportPage<AuditRecord>{
        require(filter.valid&&page>=0){"Check the UTC date range"}
        val raw=client.request("/audit/logs",HttpMethod.Get,scope){
            url.parameters.append("page",page.toString());url.parameters.append("size","20")
            if(filter.action.isNotBlank())url.parameters.append("action",filter.action.trim())
            if(filter.entityType.isNotBlank())url.parameters.append("entityType",filter.entityType.trim())
            filter.from?.let{url.parameters.append("from",it)};filter.to?.let{url.parameters.append("to",it)}
        }.bodyAsText()
        val(rows,p,more)=commRows(raw,page);return ReportPage(rows.map(::auditRecord),p,more)
    }
    override suspend fun file(id:String,printable:Boolean):ReportFile{
        val response=client.get("/reports/jobs/${reportId(id)}/${if(printable) "print" else "export"}",scope)
        val channel=response.bodyAsChannel();val chunks=mutableListOf<ByteArray>();var total=0
        try{
            while(true){currentCoroutineContext().ensureActive();val buffer=ByteArray(8192);val count=channel.readAvailable(buffer,0,buffer.size)
                if(count<0)break;if(count==0){yield();continue};total+=count
                require(total<=REPORT_FILE_LIMIT){"This report exceeds the 20 MB mobile download limit"};chunks.add(buffer.copyOf(count))
            }
        }catch(e:Exception){channel.cancel(e);throw e}
        val bytes=ByteArray(total);var offset=0;for(chunk in chunks){chunk.copyInto(bytes,offset);offset+=chunk.size}
        return reportFile(bytes,response.headers[HttpHeaders.ContentType],response.headers[HttpHeaders.ContentDisposition],printable,id)
    }
}
