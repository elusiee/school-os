package com.empuci.schoolmgt.feature.communication

import com.empuci.schoolmgt.core.network.*
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.serialization.json.*

internal fun JsonObject.commText(key:String)=(get(key) as? JsonPrimitive)?.contentOrNull
internal fun validCommId(value:String)=Regex("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}").matches(value)
enum class CommTab(val title:String,val path:String){
    ANNOUNCEMENTS("Announcements","/communication/announcements"),MESSAGES("Messages","/communication/messages"),
    INBOX("Alerts","/notifications"),HISTORY("History","/notifications");
    val personal get()=this==INBOX||this==HISTORY
}
data class CommItem(val id:String,val title:String,val body:String,val status:String="",val role:String?=null,
    val recipient:String?=null,val time:String?=null,val read:Boolean=false,val branch:String?=null)
data class CommPage(val rows:List<CommItem>,val page:Int,val more:Boolean,val coverageKnown:Boolean=true)
data class CommChoice(val id:String,val label:String)
data class CommChoices(val rows:List<CommChoice>,val page:Int,val more:Boolean)
data class CommDraft(val kind:CommTab,val id:String?=null,val title:String="",val body:String="",val role:String="",val recipient:String="",val recipientLabel:String=""){
    val valid get()=title.isNotBlank()&&body.isNotBlank()&&
        if(kind==CommTab.ANNOUNCEMENTS)role.isNotBlank()&&recipient.isBlank()
        else (role.isNotBlank() xor recipient.isNotBlank())&&(recipient.isBlank()||validCommId(recipient))
}
internal fun commItem(row:JsonObject)=CommItem(row.commText("id")?.takeIf{it.isNotBlank()}?:error("Missing communication record ID"),
    row.commText("title")?:row.commText("subject")?:"Untitled",row.commText("body")?:row.commText("message").orEmpty(),
    row.commText("status").orEmpty(),row.commText("audienceRole")?:row.commText("targetRole"),row.commText("recipientId")?:row.commText("targetUserId"),
    row.commText("publishedAt")?:row.commText("sentAt")?:row.commText("createdAt"),
    ((row["isRead"] as? JsonPrimitive)?.booleanOrNull==true || (row["read"] as? JsonPrimitive)?.booleanOrNull==true),row.commText("branchId"))
/** Accept only documented singleton records or identifiable list/page envelopes. Never invent totals. */
internal fun commRows(raw:String,page:Int):Triple<List<JsonObject>,Int,Boolean>{
    val parsed=Json.parseToJsonElement(raw)
    if(parsed is JsonArray)return Triple(parsed.map{it.jsonObject},page,false)
    val o=parsed as? JsonObject?:error("Unexpected communication response")
    val content=o["content"] as? JsonArray
    if(content==null){require(o.commText("id")!=null){"Expected communication list/page"};return Triple(listOf(o),page,false)}
    val metadata=o["page"] as? JsonObject
    val actual=((o["number"]?:metadata?.get("number")?:o["page"]) as? JsonPrimitive)?.intOrNull?:page
    val last=(o["last"] as? JsonPrimitive)?.booleanOrNull
    val total=((o["totalPages"]?:metadata?.get("totalPages")) as? JsonPrimitive)?.intOrNull
        ?: ((o["totalElements"]?:metadata?.get("totalElements")) as? JsonPrimitive)?.longOrNull?.let { count ->
            val size=((o["size"]?:metadata?.get("size")) as? JsonPrimitive)?.intOrNull?.takeIf{it>0}?:20
            ((count+size-1)/size).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }
    return Triple(content.map{it.jsonObject},actual,content.isNotEmpty()&&when{last!=null->!last;total!=null->actual+1<total;else->false})
}
internal fun commBody(d:CommDraft):JsonObject{
    require(d.valid){"Enter a title, message and exactly one recipient or role audience"}
    return buildJsonObject{
        put(if(d.kind==CommTab.MESSAGES)"subject" else "title",d.title.trim())
        put(if(d.kind==CommTab.HISTORY)"message" else "body",d.body.trim())
        if(d.role.isNotBlank())put(if(d.kind==CommTab.HISTORY)"targetRole" else "audienceRole",d.role)
        if(d.recipient.isNotBlank())put(if(d.kind==CommTab.HISTORY)"targetUserId" else "recipientId",d.recipient)
    }
}
interface CommunicationRepository{
    suspend fun broadcast(draft:BroadcastDraft):Unit = error("Broadcast is unavailable")
    suspend fun deleteNotification(id:String):Unit = error("Notification deletion is unavailable")
    suspend fun clearReadNotifications():Int = error("Clearing notifications is unavailable")
    suspend fun unreadCount():Int? = null
    suspend fun list(tab:CommTab,page:Int,role:String,read:Boolean):CommPage
    suspend fun save(draft:CommDraft):CommItem
    suspend fun action(tab:CommTab,id:String,action:String):CommItem?
    suspend fun detail(id:String):CommItem
    suspend fun users(search:String,page:Int):CommChoices
    suspend fun roles():List<CommChoice>
}
class CommunicationApi(private val client:AuthenticatedSchoolApiClient):CommunicationRepository{
    private val scope=SchoolRequestScope.ACTIVE_BRANCH
    private fun id(s:String)=s.also{require(validCommId(it)){"Invalid communication ID"}}
    override suspend fun broadcast(draft:BroadcastDraft){
        val response=client.request("/notifications/broadcast",HttpMethod.Post,scope){
            contentType(ContentType.Application.Json);setBody(broadcastBody(draft).toString())
        }
        check(response.status.value in 200..299){"The broadcast response was unexpected. Check delivery history before sending again."}
        com.empuci.schoolmgt.feature.broadcast.data.decodeBroadcastId(response.bodyAsText())
    }
    override suspend fun deleteNotification(id:String){
        client.request("/notifications/${id(id)}",HttpMethod.Delete,scope)
    }
    override suspend fun unreadCount():Int? = try {
        val raw = client.get("/notifications/unread-count", scope).bodyAsText()
        val parsed = Json.parseToJsonElement(raw)
        when (parsed) {
            is JsonPrimitive -> parsed.intOrNull
            is JsonObject -> (parsed["count"] ?: parsed["unreadCount"] ?: parsed["unread"])?.jsonPrimitive?.intOrNull
            else -> null
        }
    } catch (_: Exception) { null }
    override suspend fun clearReadNotifications():Int{
        val raw=client.request("/notifications/read",HttpMethod.Delete,scope).bodyAsText()
        return Json.parseToJsonElement(raw).jsonObject["deleted"]?.jsonPrimitive?.intOrNull?.takeIf{it>=0}
            ?:error("The server did not confirm the deleted count. Refresh before retrying.")
    }
    override suspend fun list(tab:CommTab,page:Int,role:String,read:Boolean):CommPage{
        require(page>=0)
        if(tab.personal)require(role.isNotBlank()){ "Choose one of your assigned roles" }
        val raw=client.request(tab.path,HttpMethod.Get,scope){
            url.parameters.append("page",page.toString());url.parameters.append("size","20")
            if(tab.personal){url.parameters.append("role",role);url.parameters.append("isRead",read.toString())}
        }.bodyAsText()
        val (rows,index,more)=commRows(raw,page)
        val envelope=Json.parseToJsonElement(raw) as? JsonObject
        val metadata=envelope?.get("page") as? JsonObject
        val coverage=!tab.personal || (envelope?.get("content") is JsonArray &&
            listOf("last","totalPages","totalElements").any{key->(envelope[key]?:metadata?.get(key)) is JsonPrimitive && (envelope[key]?:metadata?.get(key))!=JsonNull})
        return CommPage(rows.map(::commItem),index,more,coverage)
    }
    override suspend fun save(draft:CommDraft):CommItem{
        require(!draft.kind.personal){"Personal notification history cannot be composed here"}
        require(draft.kind!=CommTab.INBOX)
        require(draft.id==null||draft.kind==CommTab.ANNOUNCEMENTS)
        val raw=client.request(draft.kind.path+(draft.id?.let{"/${id(it)}"}?:""),if(draft.id==null)HttpMethod.Post else HttpMethod.Put,scope){
            contentType(ContentType.Application.Json);setBody(commBody(draft).toString())
        }.bodyAsText()
        return commItem(Json.parseToJsonElement(raw).jsonObject)
    }
    override suspend fun detail(id:String)=commItem(Json.parseToJsonElement(client.get("/communication/announcements/${id(id)}",scope).bodyAsText()).jsonObject)
    override suspend fun action(tab:CommTab,id:String,action:String):CommItem?{
        require((tab==CommTab.ANNOUNCEMENTS&&action in listOf("publish","archive"))||(tab.personal&&action=="read"))
        val raw=client.request("${if(action=="read") "/notifications" else tab.path}/${id(id)}/$action",if(action=="read")HttpMethod.Patch else HttpMethod.Post,scope).bodyAsText()
        return if(action=="read")null else commItem(Json.parseToJsonElement(raw).jsonObject)
    }
    override suspend fun users(search:String,page:Int):CommChoices{
        val raw=client.request("/users/branch",HttpMethod.Get,scope){url.parameters.append("search",search.trim());url.parameters.append("page",page.toString());url.parameters.append("size","20")}.bodyAsText()
        val (rows,index,more)=commRows(raw,page)
        return CommChoices(rows.map{r->val key=r.commText("id")?:error("Missing user ID");require(validCommId(key));CommChoice(key,
            listOfNotNull(r.commText("firstName"),r.commText("lastName")).joinToString(" ").ifBlank{"User"}+" · "+(r.commText("email")?:key))},index,more)
    }
    override suspend fun roles():List<CommChoice>{
        val raw=client.get("/roles",scope).bodyAsText();return (Json.parseToJsonElement(raw) as? JsonArray?:error("Expected role list")).mapNotNull{
            val r=it.jsonObject;val name=r.commText("name")?.takeIf{n->n.isNotBlank()};name?.let{n->CommChoice(n,n)}
        }.distinctBy{it.id}
    }
}
