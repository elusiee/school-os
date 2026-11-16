package com.empuci.schoolmgt.feature.communication

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.serialization.json.*

enum class BroadcastChannel(val title:String){IN_APP("In app"),EMAIL("Email"),SMS("SMS"),WHATSAPP("WhatsApp"),ALL("All channels");val email get()=this==EMAIL||this==ALL}
enum class BroadcastValueType(val title:String){TEXT("Text"),NUMBER("Number"),BOOLEAN("True / false"),JSON("Object / list (JSON)")}
data class BroadcastVariable(val name:String="",val value:String="",val type:BroadcastValueType=BroadcastValueType.TEXT){
    fun element():JsonElement=when(type){
        BroadcastValueType.TEXT->JsonPrimitive(value)
        BroadcastValueType.NUMBER->Json.parseToJsonElement(value).also{require(it is JsonPrimitive&&!it.isString&&it.doubleOrNull?.isFinite()==true){"Enter a valid number"}}
        BroadcastValueType.BOOLEAN->JsonPrimitive(value.toBooleanStrict())
        BroadcastValueType.JSON->Json.parseToJsonElement(value).also{require(it is JsonObject||it is JsonArray){"Enter a JSON object or list"}}
    }
    val valid get()=name.isNotBlank()&&runCatching{element()}.isSuccess
}
const val BROADCAST_FILE_LIMIT=10*1024*1024
const val BROADCAST_TOTAL_LIMIT=50*1024*1024
data class BroadcastAttachment(val fileName:String,val contentType:String,val base64Content:String,val sizeBytes:Int){
    val valid =fileName.isNotBlank()&&fileName.none{it<' '||it=='/'||it=='\\'}&&contentType.isNotBlank()&&sizeBytes in 1..BROADCAST_FILE_LIMIT&&validBroadcastBase64(base64Content,sizeBytes)
}
@OptIn(ExperimentalEncodingApi::class)
internal fun broadcastAttachment(name:String,mime:String,bytes:ByteArray):BroadcastAttachment{
    require(bytes.isNotEmpty()&&bytes.size<=BROADCAST_FILE_LIMIT){"Choose a nonempty file up to 10 MB"}
    return BroadcastAttachment(name.substringAfterLast('/').substringAfterLast('\\').trim(),mime.ifBlank{"application/octet-stream"},Base64.encode(bytes),bytes.size).also{require(it.valid){"The attachment name is invalid"}}
}
internal fun broadcastMime(name:String)=when(name.substringAfterLast('.').lowercase()){
    "pdf"->"application/pdf";"png"->"image/png";"jpg","jpeg"->"image/jpeg";"webp"->"image/webp";"txt"->"text/plain";"csv"->"text/csv"
    "docx"->"application/vnd.openxmlformats-officedocument.wordprocessingml.document";"xlsx"->"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";"zip"->"application/zip";else->"application/octet-stream"
}
data class BroadcastDraft(val recipientsText:String="",val channel:BroadcastChannel=BroadcastChannel.IN_APP,val title:String="",val message:String="",
    val emailTemplateName:String="",val variables:List<BroadcastVariable> = emptyList(),val attachments:List<BroadcastAttachment> = emptyList()){
    val recipients get()=recipientsText.lines().map{it.trim()}.filter{it.isNotBlank()}.distinct()
    val valid get()=recipients.isNotEmpty()&&title.isNotBlank()&&(!channel.email||(variables.all{it.valid}&&variables.map{it.name.trim()}.distinct().size==variables.size))&&
        attachments.size<=5&&attachments.all{it.valid}&&attachments.sumOf{it.sizeBytes.toLong()}<=BROADCAST_TOTAL_LIMIT
}
internal fun broadcastBody(d:BroadcastDraft)=buildJsonObject{
    require(d.valid){"Check the broadcast fields"}
    put("action","SEND_NOW");put("customVariables",buildJsonObject {})
    put("recipients",JsonArray(d.recipients.map{JsonPrimitive(it)}));put("channel",d.channel.name);put("title",d.title.trim())
    put("plainTextMessage",d.message.takeIf{it.isNotBlank()}?.let{JsonPrimitive(it)}?:JsonNull)
    put("emailTemplateName",d.emailTemplateName.trim().takeIf{d.channel.email&&it.isNotBlank()}?.let{JsonPrimitive(it)}?:JsonNull)
    put("templateVariables",buildJsonObject{if(d.channel.email)d.variables.forEach{put(it.name.trim(),it.element())}})
    put("attachments",JsonArray(d.attachments.map{a->buildJsonObject{put("fileName",a.fileName);put("base64Content",a.base64Content);put("contentType",a.contentType)}}))
}

internal fun validBroadcastBase64(value:String,expectedBytes:Int):Boolean=runCatching {
 val raw=if(value.startsWith("data:"))value.substringAfter(";base64,","")else value
 val bytes=Base64.decode(raw)
 bytes.size==expectedBytes&&bytes.size in 1..BROADCAST_FILE_LIMIT
}.getOrDefault(false)
