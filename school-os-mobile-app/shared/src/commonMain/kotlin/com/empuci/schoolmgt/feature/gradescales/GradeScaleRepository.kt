package com.empuci.schoolmgt.feature.gradescales

import com.empuci.schoolmgt.core.network.*
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.serialization.json.*

class GradeScaleApi(private val client: AuthenticatedSchoolApiClient) {
 private fun path(id: String): String {
  require(Regex("[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}").matches(id))
  return "/grade-scales/$id"
 }
 suspend fun list() = Json.parseToJsonElement(client.get("/grade-scales", SchoolRequestScope.ORGANIZATION).bodyAsText()).jsonArray.map(::decodeGradeScale)
 suspend fun detail(id: String) = decodeGradeScale(Json.parseToJsonElement(client.get(path(id), SchoolRequestScope.ORGANIZATION).bodyAsText()))
 suspend fun save(draft: GradeScaleDraft): GradeScale = decodeGradeScale(Json.parseToJsonElement(client.request(if(draft.id == null) "/grade-scales" else path(draft.id), if(draft.id == null) HttpMethod.Post else HttpMethod.Put, SchoolRequestScope.ORGANIZATION) { contentType(ContentType.Application.Json); setBody(draft.body().toString()) }.bodyAsText()))
 suspend fun delete(id: String) { client.request(path(id), HttpMethod.Delete, SchoolRequestScope.ORGANIZATION) }
}
class GradeScaleRepository(private val api: GradeScaleApi) {
 suspend fun list() = api.list()
 suspend fun detail(id: String) = api.detail(id)
 suspend fun save(draft: GradeScaleDraft) = api.save(draft)
 suspend fun delete(id: String) = api.delete(id)
}
