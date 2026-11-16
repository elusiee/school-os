package com.empuci.schoolmgt.feature.broadcast.data

import kotlinx.serialization.json.*

data class BroadcastVariable(val name: String, val label: String, val description: String, val example: String, val recipient: Boolean)
data class BroadcastVariableCatalog(val fields: List<BroadcastVariable>, val customVariablesSupported: Boolean)
internal fun decodeBroadcastVariableCatalog(raw: String): BroadcastVariableCatalog {
 val root = Json.parseToJsonElement(raw).jsonObject
 fun JsonObject.text(key: String) = this[key]?.jsonPrimitive?.contentOrNull.orEmpty()
 val fields = listOf("system", "recipient").flatMap { group ->
  root[group]?.jsonArray.orEmpty().map { value ->
   val o = value.jsonObject
   val name = o.text("name").trim()
   require(Regex("[A-Za-z_][A-Za-z0-9_]*").matches(name)) { "The server returned an unsupported template variable name" }
   BroadcastVariable(name, o.text("label").ifBlank { name }, o.text("description"), o.text("example"), group == "recipient")
  }
 }
 require(fields.map { it.name }.distinct().size == fields.size) { "The server returned duplicate template variable names" }
 return BroadcastVariableCatalog(fields, root["customVariablesSupported"]?.jsonPrimitive?.booleanOrNull == true)
}
