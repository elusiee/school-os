package com.empuci.schoolmgt.feature.broadcast.data
import com.empuci.schoolmgt.core.network.*
import com.empuci.schoolmgt.feature.broadcast.domain.*
import com.empuci.schoolmgt.feature.communication.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.*
interface AnnouncementBroadcastRepository{
 suspend fun send(draft:ComposeBroadcastDraft, action:String="SEND_NOW"):String
 suspend fun users(query:String,page:Int):CommChoices
}
class AnnouncementBroadcastApi(private val client:AuthenticatedSchoolApiClient):AnnouncementBroadcastRepository{
 override suspend fun send(draft:ComposeBroadcastDraft, action:String):String {
  val response=client.request("/notifications/broadcast",HttpMethod.Post,SchoolRequestScope.ACTIVE_BRANCH){contentType(ContentType.Application.Json);setBody(draft.body(action).toString())}
  check(response.status.value in 200..299){"Unexpected broadcast response. Check history before submitting again."}
  return decodeBroadcastId(response.bodyAsText())
 }
 override suspend fun users(query:String,page:Int):CommChoices{
  require(page>=0)
  val raw=client.request("/users/branch",HttpMethod.Get,SchoolRequestScope.ACTIVE_BRANCH){url.parameters.append("page",page.toString());url.parameters.append("size","20")}.bodyAsText()
  val(rows,index,more)=commRows(raw,page)
  return CommChoices(rows.map{r->val id=r.commText("id")?:error("Missing user reference");require(validCommId(id)){"Invalid user reference"}
   val name=listOfNotNull(r.commText("firstName"),r.commText("lastName")).filter{it.isNotBlank()}.joinToString(" ").ifBlank{"Unnamed user"}
   CommChoice(id,listOfNotNull(name,r.commText("email")?.takeIf{it.isNotBlank()}).joinToString(" · "))
  },index,more)
 }
}
