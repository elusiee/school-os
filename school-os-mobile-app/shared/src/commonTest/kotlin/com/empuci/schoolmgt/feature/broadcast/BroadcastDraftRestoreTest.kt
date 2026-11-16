@file:OptIn(kotlin.time.ExperimentalTime::class)
package com.empuci.schoolmgt.feature.broadcast
import com.empuci.schoolmgt.feature.broadcast.data.*
import com.empuci.schoolmgt.feature.broadcast.domain.*
import com.empuci.schoolmgt.feature.communication.*
import kotlinx.serialization.json.*
fun verifyDraftRestore(){
 var checks=0
 fun verify(value:Boolean){check(value){"Restore assertion ${checks+1} failed"};checks++}
 val id="30000000-0000-4000-8000-000000000004"
 val fileId="30000000-0000-4000-8000-000000000005"
 val minimal=decodeBroadcast(Json.parseToJsonElement("""{"id":"$id","dispatchStatus":"DRAFT"}""").jsonObject)
 verify(minimal.recipients.isEmpty()&&minimal.plainTextMessage==null&&minimal.emailTemplateName==null)
 verify(minimal.templateVariables.isEmpty()&&minimal.customVariables.isEmpty()&&minimal.attachments.isEmpty())
 val nulls=decodeBroadcast(Json.parseToJsonElement("""{"id":"$id","recipients":null,"templateVariables":null,"customVariables":null,"attachments":null}""").jsonObject)
 verify(nulls.recipients.isEmpty()&&nulls.templateVariables.isEmpty()&&nulls.customVariables.isEmpty()&&nulls.attachments.isEmpty())
 val json="""{"id":"$id","dispatchStatus":"DRAFT","channel":"ALL","title":"Greenwich notice","message":"Hello Ada","plainTextMessage":"Dear Ada, resumption is Monday","emailTemplateName":"custom-notification","recipients":["ROLE:PARENT:EMAIL","ROLE:TEACHER:IN_APP","someone@mail.com","USER_ID_PHONE:$id"],"templateVariables":{"customHtmlContent":"<p>Hello <strong>Ada &amp; family</strong></p><p>Welcome</p>","announcementHeader":"Saved heading","futureData":{"count":2}},"customVariables":{"studentName":"Ada","count":7,"enabled":true,"detail":{"term":"Second"},"empty":null},"attachments":[{"id":"$fileId","fileName":"letter.pdf","contentType":"application/pdf","sizeBytes":2048}],"futureField":1}"""
 val row=decodeBroadcast(Json.parseToJsonElement(json).jsonObject)
 verify(row.attachments.single()==BroadcastSavedAttachment(fileId,"letter.pdf","application/pdf",2048))
 fun restored(r:BroadcastHistoryItem)=restoreBroadcastDraft(r.channel,r.recipients,r.title,r.message,r.plainTextMessage,r.emailTemplateName,r.templateVariables,r.customVariables)
 val d=restored(row)
 verify(d.title=="Greenwich notice"&&d.plainText=="Dear Ada, resumption is Monday")
 verify(d.values["customHtmlContent"]=="Hello Ada & family\nWelcome")
 verify(d.valid&&d.attachments==null)
 verify(d.fillIns.first().key=="studentName")
 val body=d.body("SAVE_DRAFT",true)
 verify(body["recipients"]!!.jsonArray.map{it.jsonPrimitive.content}.toSet()==row.recipients.toSet())
 verify(body["templateVariables"]!!.jsonObject["customHtmlContent"]==row.templateVariables["customHtmlContent"])
 verify(body["templateVariables"]!!.jsonObject["futureData"]==row.templateVariables["futureData"])
 verify(body["customVariables"]!!.jsonObject==JsonObject(row.customVariables))
 verify("attachments" !in body)
 verify(d.body("SEND_NOW",true)["templateVariables"]==body["templateVariables"])
 val edited=d.fillInValue("count","8").body("SAVE_DRAFT",true)["customVariables"]!!.jsonObject
 verify(edited["count"]==JsonPrimitive("8")&&edited["studentName"]==JsonPrimitive("Ada")&&edited["enabled"]==JsonPrimitive(true))
 val removed=d.removeFillIn("empty").body("SAVE_DRAFT",true)["customVariables"]!!.jsonObject
 verify("empty" !in removed)
 val content=d.template.fields.first{it.key=="customHtmlContent"}
 val changed=d.editField(content,"Hi <new> & friends").body("SAVE_DRAFT",true)["templateVariables"]!!.jsonObject
 verify(changed["customHtmlContent"]==JsonPrimitive("<p>Hi &lt;new&gt; &amp; friends</p>"))
 verify(changed["futureData"]==row.templateVariables["futureData"])
 for(channel in BroadcastChannel.entries){
  for(group in AudienceGroup.entries){
   val tokens=buildRecipientTokens(BroadcastAudience(setOf(group)),channel)
   val restored=restoreBroadcastAudience(tokens,channel)
   verify(restored.groups==setOf(group))
   verify(buildRecipientTokens(restored,channel).toSet()==tokens.toSet())
  }
  val tokens=listOf("ROLE:PRINCIPAL:EMAIL","ROLE:ALL_PHONE","USER_ID_PHONE:$id","raw@example.com","+2348012345678")
  verify(buildRecipientTokens(restoreBroadcastAudience(tokens,channel),channel).toSet()==tokens.toSet())
 }
 for(channel in listOf(BroadcastChannel.EMAIL,BroadcastChannel.ALL,BroadcastChannel.SMS,BroadcastChannel.WHATSAPP)){
  val tokens=buildRecipientTokens(BroadcastAudience(users=mapOf(id to "Ada"),extra="one@example.com, +234123"),channel)
  val restored=restoreBroadcastAudience(tokens,channel)
  verify(id in restored.users&&restored.extra.contains("one@example.com"))
  verify(buildRecipientTokens(restored,channel).toSet()==tokens.toSet())
 }
 val dates=mapOf("eventName" to JsonPrimitive("Sports day"),"eventDate" to JsonPrimitive("Monday, 3 November 2026"),"eventTime" to JsonPrimitive("12:05 AM"))
 val event=restoreBroadcastDraft("EMAIL",listOf("one@example.com"),"Sports","",null,"school-event-announcement",dates,emptyMap())
 verify(event.values["eventDate"]=="2026-11-03"&&event.values["eventTime"]=="00:05")
 verify(event.valid&&event.body("SAVE_DRAFT",true)["templateVariables"]!!.jsonObject["eventDate"]==dates["eventDate"])
 verify(event.body("SAVE_DRAFT",true)["templateVariables"]!!.jsonObject["eventTime"]==dates["eventTime"])
 val eventField=event.template.fields.first{it.key=="eventDate"}
 verify(event.editField(eventField,"2026-11-04").body("SAVE_DRAFT",true)["templateVariables"]!!.jsonObject["eventDate"]==JsonPrimitive("Wednesday, 4 November 2026"))
 val sms=restoreBroadcastDraft("SMS",listOf("+234123"),"Rendered title","Rendered stored message",null,null,emptyMap(),emptyMap())
 verify(sms.plainText=="Rendered stored message"&&sms.valid)
 val explicit=restoreBroadcastDraft("SMS",listOf("+234123"),"Rendered title","fallback","",null,emptyMap(),emptyMap())
 verify(explicit.plainText.isEmpty()&&!explicit.valid)
 verify(runCatching{restoreBroadcastDraft("EMAIL",listOf("one@example.com"),"x","",null,"unknown-template",emptyMap(),emptyMap())}.isFailure)
 verify(runCatching{restoreBroadcastDraft("FUTURE",listOf("one@example.com"),"x","",null,null,emptyMap(),emptyMap())}.isFailure)
 val files=d.copy(attachments=listOf(broadcastAttachment("new.txt","text/plain",byteArrayOf(1,2,3))))
 verify(files.body("SAVE_DRAFT",true)["attachments"]!!.jsonArray.single().jsonObject["fileName"]==JsonPrimitive("new.txt"))
 verify(d.copy(attachments=emptyList()).body("SAVE_DRAFT",true)["attachments"]!!.jsonArray.isEmpty())
 println("Draft restore: $checks assertions passed")
}
class BroadcastDraftRestoreTest { @kotlin.test.Test fun restoreContract()=verifyDraftRestore() }
