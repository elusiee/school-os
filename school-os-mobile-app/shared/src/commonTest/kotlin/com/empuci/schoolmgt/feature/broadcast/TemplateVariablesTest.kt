package com.empuci.schoolmgt.feature.broadcast
import com.empuci.schoolmgt.feature.broadcast.domain.*
import com.empuci.schoolmgt.feature.broadcast.data.decodeBroadcastVariableCatalog
import com.empuci.schoolmgt.feature.communication.BroadcastChannel
import kotlinx.serialization.json.*
fun verifyTemplateVariables() {
 var count=0
 fun verify(b:Boolean){check(b);count++}
 val catalog=decodeBroadcastVariableCatalog("""{"system":[{"name":"schoolName","label":"School name","example":"Example School"}],"recipient":[{"name":"studentName","label":"Student name","example":"Ada"}],"customVariablesSupported":true}""")
 verify(catalog.fields.map{it.name}==listOf("schoolName","studentName"))
 verify(catalog.fields.last().recipient)
 verify(catalog.customVariablesSupported)
 verify(decodeBroadcastVariableCatalog("{}").fields.isEmpty())
 verify(!decodeBroadcastVariableCatalog("{}").customVariablesSupported)
 verify(runCatching{decodeBroadcastVariableCatalog("""{"system":[{"label":"Missing name"}]}""")}.isFailure)
 verify(runCatching{decodeBroadcastVariableCatalog("""{"system":[{"name":"<script>"}]}""")}.isFailure)
 val names=catalog.fields.map{it.name}.toSet()
 for(channel in BroadcastChannel.entries){
  val draft=ComposeBroadcastDraft(channel=channel,audience=BroadcastAudience(groups=setOf(AudienceGroup.PARENTS)),title="Hello {{studentName}}",values=mapOf("customHtmlContent" to "{{schoolName}}: {{deadline}}"),plainText="Hi {{studentName}}: {{deadline}}",fillIns=listOf(BroadcastFillIn("Deadline","<Friday & Monday>")),serverFields=names)
  verify(draft.valid)
  val body=draft.body()
  verify(body["title"]!!.jsonPrimitive.content=="Hello {{studentName}}")
  if(channel.email){
   val html=body["templateVariables"]!!.jsonObject["customHtmlContent"]!!.jsonPrimitive.content
   verify(html=="<p>{{schoolName}}: {{deadline}}</p>")
  }else{verify(body["emailTemplateName"]==JsonNull);verify(body["templateVariables"]!!.jsonObject.isEmpty())}
  if(channel!=BroadcastChannel.EMAIL)verify(body["plainTextMessage"]!!.jsonPrimitive.content=="Hi {{studentName}}: {{deadline}}")
  verify(draft.copy(title="{{unknown}}").valid) // Backend validates unknown placeholders.
  verify(!draft.copy(fillIns=listOf(BroadcastFillIn("Deadline",""))).valid)
  verify(draft.previewText(draft.title)=="Hello {{studentName}}")
 }
 verify(substituteBroadcastFields("{{studentName}} {{x}}",mapOf("x" to "<a>"),true,names)=="{{studentName}} &lt;a&gt;")
 val draft=ComposeBroadcastDraft(serverFields=setOf("school_name"))
 verify(runCatching{draft.addFillIn("School name","override")}.isFailure)
 verify(draft.insertFillIn("school_name",true).plainText=="{{school_name}}")
 println("Template variable tests passed: $count assertions")
}

class TemplateVariablesTest { @kotlin.test.Test fun serverFieldsAndPayloads()=verifyTemplateVariables() }
