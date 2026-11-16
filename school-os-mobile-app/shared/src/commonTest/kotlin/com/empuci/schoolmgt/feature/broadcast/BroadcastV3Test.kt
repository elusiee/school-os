@file:OptIn(kotlin.time.ExperimentalTime::class)
package com.empuci.schoolmgt.feature.broadcast
import com.empuci.schoolmgt.feature.broadcast.domain.*
import com.empuci.schoolmgt.feature.broadcast.data.*
import com.empuci.schoolmgt.feature.communication.*
import kotlinx.serialization.json.*
import kotlin.time.Instant
fun verifyWorkerContract(){
 var n=0;fun verify(b:Boolean){check(b){"Assertion ${n+1} failed"};n++}
 val id="30000000-0000-4000-8000-000000000004"
 val minimal=decodeBroadcast(Json.parseToJsonElement("""{"id":"$id","futureProperty":true}""").jsonObject)
 verify(minimal.status==BroadcastStatus.UNKNOWN);verify(minimal.error==null&&minimal.branchId==null&&minimal.createdAt==null&&minimal.nextAttemptAt==null)
 verify(minimal.attempts==0&&minimal.total==0L&&!minimal.canEdit&&!minimal.canRetry)
 for(wire in broadcastStatuses+listOf("NEW_STATUS","")){
  val row=decodeBroadcast(Json.parseToJsonElement("""{"id":"$id","dispatchStatus":"$wire","createdAt":"2026-10-27T10:30:00Z","totalDeliveries":10000000000,"dispatchError":null,"nextAttemptAt":null}""").jsonObject)
  verify(row.canEdit==(wire in listOf("DRAFT","SCHEDULED")));verify(row.canRetry==(wire in listOf("FAILED","PARTIALLY_FAILED")))
  verify(row.status.active==(wire in listOf("PENDING","PROCESSING")))
  verify(row.status.hasReport==(wire in listOf("FAILED","PARTIALLY_FAILED","COMPLETED")))
  verify(row.createdAt==Instant.parse("2026-10-27T10:30:00Z"));verify(row.total==10000000000L)
 }
 val delivery=decodeDelivery(Json.parseToJsonElement("""{"id":"$id","status":"NEW","lastError":null,"provider":null,"sentAt":null}""").jsonObject)
 verify(delivery.status==DeliveryStatus.UNKNOWN&&delivery.error==null&&delivery.sentAt==null&&delivery.provider==null&&delivery.attempts==0)
 for(page in listOf("""{"content":[{"id":"$id"}],"number":0,"totalPages":2,"last":false}""","""{"content":[{"id":"$id"}],"page":{"number":0,"totalPages":2}}""")){
  val decoded=decodeBroadcastPage(page,0);verify(decoded.hasNext&&decoded.rows.single().id==id&&decoded.number==0)
 }
 verify(!decodeBroadcastPage("""{"content":[],"number":0,"last":true}""",0).hasNext)
 verify(BroadcastFilter.QUEUED.statuses==listOf("PENDING","PROCESSING"))
 verify(BroadcastFilter.SCHEDULED.statuses==listOf("SCHEDULED"))
 val scheduled=decodeBroadcast(Json.parseToJsonElement("""{"id":"$id","dispatchStatus":"SCHEDULED","scheduledFor":"2026-11-05T09:00:00Z"}""").jsonObject)
 verify(scheduled.status==BroadcastStatus.SCHEDULED&&scheduled.scheduledFor==Instant.parse("2026-11-05T09:00:00Z")&&scheduled.canEdit&&!scheduled.status.active)
 verify(BroadcastFilter.FAILED.statuses.toSet()==setOf("FAILED","PARTIALLY_FAILED"))
 val file=BroadcastAttachment("a.txt","text/plain","YQ==",1)
 verify(file.valid);verify(!file.copy(base64Content="%%%").valid);verify(file.copy(base64Content="data:text/plain;base64,YQ==").valid)
 verify(!file.copy(sizeBytes=BROADCAST_FILE_LIMIT+1).valid);verify(BROADCAST_FILE_LIMIT==10*1024*1024)
 for(channel in BroadcastChannel.entries)for(action in listOf("SAVE_DRAFT","SEND_NOW")){
  val draft=ComposeBroadcastDraft(channel=channel,audience=BroadcastAudience(groups=setOf(AudienceGroup.PARENTS)),title="Hello {{student_name}}",values=mapOf("customHtmlContent" to "Dear {{student_name}}: {{term}}"),plainText="Dear {{student_name}}: {{term}}",fillIns=listOf(BroadcastFillIn("Term","<Second & Third>")),serverFields=setOf("student_name"))
  verify(draft.valid&&draft.draftValid)
  val body=draft.body(action)
  verify(body["action"]!!.jsonPrimitive.content==action)
  verify(body["title"]!!.jsonPrimitive.content==draft.title)
  verify(body["customVariables"]!!.jsonObject["term"]!!.jsonPrimitive.content=="<Second & Third>")
  if(channel.email){verify(body["templateVariables"]!!.jsonObject["customHtmlContent"]!!.jsonPrimitive.content=="<p>Dear {{student_name}}: {{term}}</p>")
   verify("attachments" !in draft.body(action,editing=true))
   verify(draft.copy(attachments=emptyList()).body(action,true)["attachments"]!!.jsonArray.isEmpty())
   verify(draft.copy(attachments=listOf(file)).body(action,true)["attachments"]!!.jsonArray.size==1)
  }else{verify(body["emailTemplateName"]==JsonNull);verify("attachments" !in body)}
  if(channel!=BroadcastChannel.EMAIL)verify(body["plainTextMessage"]!!.jsonPrimitive.content==draft.plainText)
  verify(!draft.copy(attachments=List(6){file}).valid)
  verify(runCatching{draft.body("UNKNOWN")}.isFailure)
 }
 val empty=ComposeBroadcastDraft(title="Title",audience=BroadcastAudience(groups=setOf(AudienceGroup.PARENTS)))
 verify(!empty.valid&&!empty.draftValid)
 verify(decodeBroadcastId("\"$id\"")==id)
 println("Worker contract: $n assertions passed")
}
class BroadcastV3Test { @kotlin.test.Test fun workerContract()=verifyWorkerContract() }
