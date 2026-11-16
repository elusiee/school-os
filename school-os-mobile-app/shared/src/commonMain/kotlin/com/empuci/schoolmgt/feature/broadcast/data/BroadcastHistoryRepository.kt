package com.empuci.schoolmgt.feature.broadcast.data

import com.empuci.schoolmgt.core.network.*
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.bodyAsChannel
import io.ktor.utils.io.*
import com.empuci.schoolmgt.feature.communication.BROADCAST_FILE_LIMIT
import io.ktor.http.*
import com.empuci.schoolmgt.feature.broadcast.domain.ComposeBroadcastDraft
import kotlinx.serialization.json.*
import kotlinx.coroutines.*

class BroadcastHistoryApi(private val client: AuthenticatedSchoolApiClient) {
 private val scope = SchoolRequestScope.ACTIVE_BRANCH
 private fun JsonObject.text(key: String) = this[key]?.jsonPrimitive?.contentOrNull.orEmpty()
 suspend fun page(page: Int,status:String?=null): BroadcastHistoryPage {
  require(page >= 0); require(status==null||status in broadcastStatuses)
  val raw = client.request("/notifications/broadcasts", HttpMethod.Get, scope) { if(status!=null)url.parameters.append("status",status); url.parameters.append("page", page.toString()); url.parameters.append("size", "20"); url.parameters.append("sort", "createdAt,desc") }.bodyAsText()
  return decodeBroadcastPage(raw,page)
 }
 suspend fun detail(id: String): BroadcastHistoryItem {
  require(Regex("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}").matches(id))
  return decodeBroadcast(Json.parseToJsonElement(client.get("/notifications/broadcasts/$id", scope).bodyAsText()).jsonObject)
 }
 suspend fun update(id:String,draft:ComposeBroadcastDraft,action:String="SAVE_DRAFT"):BroadcastHistoryItem {
  val response=client.request("/notifications/broadcasts/${broadcastId(id)}",HttpMethod.Put,scope){contentType(ContentType.Application.Json);setBody(draft.body(action,editing=true).toString())}
  return decodeBroadcast(Json.parseToJsonElement(response.bodyAsText()).jsonObject)
 }
 suspend fun delete(id:String){client.request("/notifications/broadcasts/${broadcastId(id)}",HttpMethod.Delete,scope)}
 suspend fun attachment(id:String,attachmentId:String):ByteArray {
  val response=client.get("/notifications/broadcasts/${broadcastId(id)}/attachments/${broadcastId(attachmentId)}",scope)
  val channel=response.bodyAsChannel();val chunks=mutableListOf<ByteArray>();var total=0
  try{
   while(true){currentCoroutineContext().ensureActive();val buffer=ByteArray(8192);val count=channel.readAvailable(buffer,0,buffer.size)
    if(count<0)break;if(count==0){yield();continue};total+=count
    require(total<=BROADCAST_FILE_LIMIT){"The attachment exceeds the 10 MB limit"};chunks+=buffer.copyOf(count)
   }
   require(total>0){"The attachment is empty"}
  }catch(e:Exception){channel.cancel(e);throw e}
  val bytes=ByteArray(total);var offset=0;for(chunk in chunks){chunk.copyInto(bytes,offset);offset+=chunk.size};return bytes
 }
 suspend fun deleteAttachment(id:String,attachmentId:String){client.request("/notifications/broadcasts/${broadcastId(id)}/attachments/${broadcastId(attachmentId)}",HttpMethod.Delete,scope)}
 suspend fun action(id:String,action:String):BroadcastHistoryItem {
  require(action in listOf("send","retry"))
  return decodeBroadcast(Json.parseToJsonElement(client.request("/notifications/broadcasts/${broadcastId(id)}/$action",HttpMethod.Post,scope).bodyAsText()).jsonObject)
 }
 suspend fun deliveries(id:String):List<BroadcastDelivery> = Json.parseToJsonElement(client.get("/notifications/broadcasts/${broadcastId(id)}/deliveries",scope).bodyAsText()).jsonArray.map{decodeDelivery(it.jsonObject)}
 suspend fun catalog(): BroadcastVariableCatalog {
  return decodeBroadcastVariableCatalog(client.get("/notifications/template-variables", scope).bodyAsText())
 }
 suspend fun variables() = catalog().fields

}
class BroadcastHistoryRepository(private val api: BroadcastHistoryApi) {
 suspend fun page(page: Int,status:String?=null) = api.page(page,status)
 suspend fun filteredPage(page:Int,filter:BroadcastFilter):BroadcastHistoryPage {
  require(page>=0)
  if(filter.statuses.size<2)return api.page(page,filter.statuses.firstOrNull())
  // Fetch enough of both sorted streams to form a correctly ordered global page.
  val batches=coroutineScope { filter.statuses.map{status->async {
   val rows=mutableListOf<BroadcastHistoryItem>();var more=true
   for(index in 0..page){if(!more)break;val batch=api.page(index,status);require(batch.number==index){"The server repeated a broadcast page"};rows+=batch.rows;more=batch.hasNext}
   rows to more
  }}.awaitAll() }
  val rows=batches.flatMap{it.first}.distinctBy{it.id}.sortedWith(compareByDescending<BroadcastHistoryItem>{it.createdAt}.thenByDescending{it.id})
  val offset=page*20
  return BroadcastHistoryPage(rows.drop(offset).take(20),page,rows.size>offset+20||batches.any{it.second})
 }
 suspend fun attachment(id:String,attachmentId:String)=api.attachment(id,attachmentId)
 suspend fun deleteAttachment(id:String,attachmentId:String)=api.deleteAttachment(id,attachmentId)
 suspend fun detail(id: String) = api.detail(id)
 suspend fun update(id:String,draft:ComposeBroadcastDraft,action:String="SAVE_DRAFT")=api.update(id,draft,action)
 suspend fun delete(id:String)=api.delete(id)
 suspend fun action(id:String,action:String)=api.action(id,action)
 suspend fun deliveries(id:String)=api.deliveries(id)
 suspend fun variables() = api.variables()
 suspend fun catalog() = api.catalog()
}

