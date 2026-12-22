package com.empuci.schoolmgt.feature.branches

import com.empuci.schoolmgt.core.network.*
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.serialization.json.*

data class Campus(val id: String, val name: String, val address: String, val timezone: String)
data class CampusDraft(val id: String? = null, val name: String = "", val address: String = "", val timezone: String = "")
class BranchApi(private val client: AuthenticatedSchoolApiClient) {
 private val scope = SchoolRequestScope.ORGANIZATION
 private fun path(id: String): String { require(Regex("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}").matches(id)); return "/branches/$id" }
 private fun row(value: JsonElement): Campus { val o = value.jsonObject; fun text(key: String) = o[key]?.jsonPrimitive?.contentOrNull.orEmpty()
  return Campus(text("id"), text("name"), text("address"), text("timezone")) }
 suspend fun list() = Json.parseToJsonElement(client.get("/branches", scope).bodyAsText()).jsonArray.map(::row)
 suspend fun detail(id: String) = row(Json.parseToJsonElement(client.get(path(id), scope).bodyAsText()))
 suspend fun save(d: CampusDraft): Campus {
  require(d.name.isNotBlank()) { "Enter the campus name." }
  val body = buildJsonObject { put("name", d.name.trim()); put("address", d.address.trim()); if(d.timezone.isNotBlank()) put("timezone", d.timezone.trim()) }
  return row(Json.parseToJsonElement(client.request(if(d.id == null) "/branches" else path(d.id), if(d.id == null) HttpMethod.Post else HttpMethod.Put, scope) { contentType(ContentType.Application.Json); setBody(body.toString()) }.bodyAsText()))
 }
 suspend fun setDefault(id: String) {
  client.request("${path(id)}/set-default", HttpMethod.Post, scope)
 }
 suspend fun delete(id: String) {
  client.request(path(id), HttpMethod.Delete, scope)
 }
 suspend fun restore(id: String) {
  client.request("${path(id)}/restore", HttpMethod.Post, scope)
 }
}
class BranchRepository(private val api: BranchApi) {
 suspend fun list() = api.list()
 suspend fun detail(id: String) = api.detail(id)
 suspend fun save(draft: CampusDraft) = api.save(draft)
 suspend fun setDefault(id: String) = api.setDefault(id)
 suspend fun delete(id: String) = api.delete(id)
 suspend fun restore(id: String) = api.restore(id)
}
