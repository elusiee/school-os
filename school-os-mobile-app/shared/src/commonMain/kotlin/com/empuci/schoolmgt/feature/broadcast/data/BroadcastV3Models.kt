@file:OptIn(kotlin.time.ExperimentalTime::class)
package com.empuci.schoolmgt.feature.broadcast.data

import kotlinx.serialization.json.*
import kotlin.time.Instant
import com.empuci.schoolmgt.feature.broadcast.domain.deviceTimeZoneId
import com.empuci.schoolmgt.feature.broadcast.domain.utcIsoToLocalDateTime

enum class BroadcastStatus(val label:String) {
 DRAFT("Draft"), SCHEDULED("Scheduled"), PENDING("Queued"), PROCESSING("Sending"), COMPLETED("Completed"), PARTIALLY_FAILED("Partially failed"), FAILED("Failed"), UNKNOWN("Unknown status");
 val canEdit get()=this==DRAFT||this==SCHEDULED
 val canRetry get()=this==FAILED||this==PARTIALLY_FAILED
 val active get()=this==PENDING||this==PROCESSING
 val hasReport get()=this==COMPLETED||canRetry
 companion object { fun fromWire(value:String?)=entries.firstOrNull{it.name==value}?:UNKNOWN }
}
enum class DeliveryStatus { PENDING,SENT,FAILED,UNKNOWN;
 companion object { fun fromWire(value:String?)=entries.firstOrNull{it.name==value}?:UNKNOWN }
}
enum class BroadcastFilter(val label:String,val statuses:List<String>) {
 ALL("All",emptyList()),DRAFTS("Drafts",listOf("DRAFT")),SCHEDULED("Scheduled",listOf("SCHEDULED")),QUEUED("Queued",listOf("PENDING","PROCESSING")),COMPLETED("Completed",listOf("COMPLETED")),FAILED("Failed",listOf("FAILED","PARTIALLY_FAILED"))
}
val broadcastStatuses=BroadcastStatus.entries.filter{it!=BroadcastStatus.UNKNOWN}.map{it.name}
internal fun broadcastId(value:String):String=value.also{require(Regex("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}").matches(it)){"Invalid broadcast reference"}}
internal fun decodeBroadcastId(raw:String):String {
 val value=raw.trim();return broadcastId(if(value.startsWith('"'))Json.parseToJsonElement(value).jsonPrimitive.content else value)
}
data class BroadcastHistoryItem(val id:String,val title:String="",val message:String="",val channel:String="",val status:BroadcastStatus=BroadcastStatus.UNKNOWN,
 val error:String?=null,val createdAt:Instant?=null,val dispatchedAt:Instant?=null,val updatedAt:Instant?=null,val attempts:Int=0,val nextAttemptAt:Instant?=null,
 val total:Long=0,val sent:Long=0,val failed:Long=0,val pending:Long=0,val branchId:String?=null,val createdById:String?=null,
 val recipients:List<String> = emptyList(),val plainTextMessage:String?=null,val emailTemplateName:String?=null,
 val templateVariables:Map<String,JsonElement> = emptyMap(),val customVariables:Map<String,JsonElement> = emptyMap(),
 val attachments:List<BroadcastSavedAttachment> = emptyList(),val scheduledFor:Instant?=null) {
 val canEdit get()=status.canEdit
 val canRetry get()=status.canRetry
}
data class BroadcastAttachmentDownload(val metadata:BroadcastSavedAttachment,val bytes:ByteArray){
 val safeFileName get()=metadata.fileName.substringAfterLast('/').substringAfterLast('\\').map{if(it.isLetterOrDigit()||it in " ._-()")it else '_'}.joinToString("").trim(' ','.').take(120).ifBlank{"attachment"}
}
data class BroadcastSavedAttachment(val id:String,val fileName:String="",val contentType:String="application/octet-stream",val sizeBytes:Long=0)
data class BroadcastHistoryPage(val rows:List<BroadcastHistoryItem>,val number:Int,val hasNext:Boolean)
data class BroadcastDelivery(val id:String,val channel:String="",val recipient:String="",val status:DeliveryStatus=DeliveryStatus.UNKNOWN,val attempts:Int=0,val error:String?=null,val provider:String?=null,val sentAt:Instant?=null)
private fun JsonObject.text(key:String)=this[key]?.jsonPrimitive?.contentOrNull
private fun JsonObject.instant(key:String)=text(key)?.let{runCatching{Instant.parse(it)}.getOrNull()}
internal fun decodeBroadcast(o:JsonObject)=BroadcastHistoryItem(
 id=broadcastId(o.text("id").orEmpty()),title=o.text("title").orEmpty(),message=o.text("message").orEmpty(),channel=o.text("channel").orEmpty(),status=BroadcastStatus.fromWire(o.text("dispatchStatus")),
 error=o.text("dispatchError"),createdAt=o.instant("createdAt"),dispatchedAt=o.instant("dispatchedAt"),updatedAt=o.instant("updatedAt"),attempts=o["attemptCount"]?.jsonPrimitive?.intOrNull?:0,nextAttemptAt=o.instant("nextAttemptAt"),scheduledFor=o.instant("scheduledFor"),
 total=o["totalDeliveries"]?.jsonPrimitive?.longOrNull?:0,sent=o["sentDeliveries"]?.jsonPrimitive?.longOrNull?:0,failed=o["failedDeliveries"]?.jsonPrimitive?.longOrNull?:0,pending=o["pendingDeliveries"]?.jsonPrimitive?.longOrNull?:0,branchId=o.text("branchId"),createdById=o.text("createdById"),
 recipients=(o["recipients"] as? JsonArray)?.mapNotNull{(it as? JsonPrimitive)?.contentOrNull}.orEmpty(),
 plainTextMessage=o.text("plainTextMessage"),emailTemplateName=o.text("emailTemplateName"),
 templateVariables=(o["templateVariables"] as? JsonObject).orEmpty(),customVariables=(o["customVariables"] as? JsonObject).orEmpty(),
 attachments=(o["attachments"] as? JsonArray)?.map{element->val a=element.jsonObject;BroadcastSavedAttachment(broadcastId(a.text("id").orEmpty()),a.text("fileName").orEmpty(),a.text("contentType")?:"application/octet-stream",a["sizeBytes"]?.jsonPrimitive?.longOrNull?:0)}.orEmpty())
internal fun decodeDelivery(o:JsonObject)=BroadcastDelivery(o.text("id").orEmpty(),o.text("channel").orEmpty(),o.text("recipient").orEmpty(),DeliveryStatus.fromWire(o.text("status")),o["attemptCount"]?.jsonPrimitive?.intOrNull?:0,o.text("lastError"),o.text("provider"),o.instant("sentAt"))
internal fun decodeBroadcastPage(raw:String,requestedPage:Int):BroadcastHistoryPage {
 val root=Json.parseToJsonElement(raw).jsonObject
 val meta=(root["page"] as? JsonObject)?:root
 val number=meta["number"]?.jsonPrimitive?.intOrNull?:requestedPage
 val more=root["last"]?.jsonPrimitive?.booleanOrNull?.not()?:meta["totalPages"]?.jsonPrimitive?.intOrNull?.let{number+1<it}?:error("Missing broadcast pagination")
 return BroadcastHistoryPage(root["content"]!!.jsonArray.map{decodeBroadcast(it.jsonObject)},number,more)
}
/** Shows a UTC instant in this device's time zone, e.g. "2026-11-05 09:00 (Africa/Lagos)". */
fun broadcastLocalTimeText(value:Instant?):String=value?.let{utcIsoToLocalDateTime(it.toString(),deviceTimeZoneId())?.let{local->"$local (${deviceTimeZoneId()})"}}?:broadcastTimeText(value)
fun broadcastTimeText(value:Instant?)=value?.toString()?.replace('T',' ')?.replace("Z"," UTC")?:"—"
