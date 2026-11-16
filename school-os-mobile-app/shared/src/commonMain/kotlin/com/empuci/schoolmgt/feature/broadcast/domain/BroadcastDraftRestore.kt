package com.empuci.schoolmgt.feature.broadcast.domain

import com.empuci.schoolmgt.feature.communication.BroadcastChannel
import com.empuci.schoolmgt.core.ui.components.SchoolOSCalendar
import kotlinx.serialization.json.*

/** Preserve JSON types and exact keys when an existing value is not edited. */
fun broadcastVariableText(value:JsonElement):String = when(value){
 JsonNull->""
 is JsonPrimitive->value.content
 else->value.toString()
}
fun restoreBroadcastAudience(tokens:List<String>,channel:BroadcastChannel):BroadcastAudience {
 val remaining=tokens.distinct().toMutableList();val groups=mutableSetOf<AudienceGroup>()
 for(group in AudienceGroup.entries){
  if(AudienceGroup.EVERYONE in groups)break
  val expected=buildRecipientTokens(BroadcastAudience(groups=setOf(group)),channel)
  if(expected.isNotEmpty()&&remaining.containsAll(expected)){groups+=group;remaining.removeAll(expected.toSet())}
 }
 val users=linkedMapOf<String,String>()
 if(channel!=BroadcastChannel.IN_APP){
  val ids=remaining.mapNotNull{Regex("USER_ID_(?:EMAIL|PHONE):([a-fA-F0-9-]{36})").matchEntire(it)?.groupValues?.get(1)}.distinct()
  for(id in ids){val expected=buildRecipientTokens(BroadcastAudience(users=mapOf(id to "")),channel)
   if(remaining.containsAll(expected)){users[id]="Selected person ${users.size+1}";remaining.removeAll(expected.toSet())}
  }
 }
 val contacts=if(channel!=BroadcastChannel.IN_APP)remaining.filter{!it.contains(':')&&(it.contains('@')||Regex("\\+[0-9]+").matches(it))}else emptyList()
 remaining.removeAll(contacts.toSet())
 return BroadcastAudience(groups,users,contacts.joinToString("\n"),remaining)
}
fun savedRecipientLabel(token:String):String {
 if(token.startsWith("USER_ID_"))return "Saved person · "+if(token.startsWith("USER_ID_PHONE"))"Phone"else "Email"
 if(token.startsWith("ROLE:ALL_"))return "Everyone · "+token.substringAfter("ROLE:ALL_").replace('_',' ').lowercase()
 if(token.startsWith("ROLE:")){
  val role=token.substringAfter(':').substringBefore(':');val group=AudienceGroup.entries.firstOrNull{role in it.roles}
  return (if(role=="PRINCIPAL")"Principal"else if(role=="VICE_PRINCIPAL")"Vice principal"else group?.label?:role.replace('_',' ').lowercase())+" · "+token.substringAfterLast(':').replace('_',' ').lowercase()
 }
 return token
}
/** Display text for the existing plain composer; untouched HTML is retained separately. */
fun restoredAnnouncementText(html:String):String {
 val plain=html.replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"),"")
  .replace(Regex("(?i)<br\\s*/?>"),"\n").replace(Regex("(?i)</(?:p|div|h[1-6]|li|blockquote)>"),"\n")
  .replace(Regex("<[^>]+>"),"").trimEnd('\n')
 return Regex("&(#x[0-9a-fA-F]+|#[0-9]+|amp|lt|gt|quot|apos|nbsp);",RegexOption.IGNORE_CASE).replace(plain){m->
  when(m.groupValues[1].lowercase()){"amp"->"&";"lt"->"<";"gt"->">";"quot"->"\"";"apos"->"'";"nbsp"->" ";else->{val raw=m.groupValues[1];val n=if(raw.startsWith("#x",true))raw.drop(2).toIntOrNull(16)else raw.drop(1).toIntOrNull();if(n!=null&&n in 1..65535&&n !in 0xD800..0xDFFF)n.toChar().toString()else m.value}}
 }
}
private fun restoredDate(value:String):String {
 if(SchoolOSCalendar.epochMillis(value)!=null)return value
 val m=Regex("(?:[A-Za-z]+, )?([0-9]{1,2}) ([A-Za-z]+) ([0-9]{4})").matchEntire(value)?:return value
 val month=listOf("January","February","March","April","May","June","July","August","September","October","November","December").indexOfFirst{it.equals(m.groupValues[2],true)}+1
 val iso="${m.groupValues[3]}-${month.toString().padStart(2,'0')}-${m.groupValues[1].padStart(2,'0')}"
 return if(SchoolOSCalendar.epochMillis(iso)!=null)iso else value
}
private fun restoredTime(value:String):String {
 val m=Regex("([0-9]{1,2}):([0-9]{2}) (AM|PM)",RegexOption.IGNORE_CASE).matchEntire(value)?:return value
 val h=m.groupValues[1].toInt();val minute=m.groupValues[2].toInt()
 if(h !in 1..12||minute !in 0..59)return value
 return "${(h%12+if(m.groupValues[3].equals("PM",true))12 else 0).toString().padStart(2,'0')}:${m.groupValues[2]}"
}
fun restoreBroadcastDraft(channel:String,recipients:List<String>,title:String,message:String,plainTextMessage:String?,emailTemplateName:String?,templateVariables:Map<String,JsonElement>,customVariables:Map<String,JsonElement>):ComposeBroadcastDraft {
 val selected=BroadcastChannel.entries.firstOrNull{it.name==channel}?:error("This draft uses an unsupported delivery channel.")
 val key=emailTemplateName?:"custom-notification"
 require(!selected.email||broadcastTemplates.any{it.key==key}){"This draft uses a message type the composer does not support."}
 val template=broadcastTemplates.firstOrNull{it.key==key}?:broadcastTemplates.first()
 val values=template.fields.associate{field->
  val original=templateVariables[field.key]?.let(::broadcastVariableText)?:field.default
  field.key to when(field.input){FieldInput.CONTENT->restoredAnnouncementText(original);FieldInput.DATE->restoredDate(original);FieldInput.TIME->restoredTime(original);else->original}
 }
 return ComposeBroadcastDraft(channel=selected,audience=restoreBroadcastAudience(recipients,selected),title=title,
  templateKey=template.key,values=values,plainText=plainTextMessage?:if(selected!=BroadcastChannel.EMAIL)message else "",
  fillIns=customVariables.map{(key,value)->BroadcastFillIn(key.replace('_',' '),broadcastVariableText(value),wireKey=key)},
  restoredTemplateKey=template.key,restoredValues=values,restoredTemplateVariables=templateVariables,restoredCustomVariables=customVariables)
}
