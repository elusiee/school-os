@file:OptIn(kotlin.time.ExperimentalTime::class)
package com.empuci.schoolmgt.feature.broadcast.domain

import com.empuci.schoolmgt.feature.communication.BroadcastChannel
import com.empuci.schoolmgt.feature.communication.BroadcastAttachment
import com.empuci.schoolmgt.core.ui.components.SchoolOSCalendar
import kotlinx.serialization.json.*
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

enum class AudienceGroup(val label:String,val roles:List<String>){
 EVERYONE("Everyone",emptyList()),PARENTS("Parents",listOf("PARENT")),STUDENTS("Students",listOf("STUDENT")),TEACHERS("Teachers",listOf("TEACHER")),CLASS_TEACHERS("Class teachers",listOf("CLASS_TEACHER")),LEADERS("Principal and Vice principal",listOf("PRINCIPAL","VICE_PRINCIPAL")),ADMIN("Admin staff",listOf("SCHOOL_ADMINISTRATOR")),ACCOUNTS("Accountants",listOf("ACCOUNTANT")),FRONT_DESK("Front desk",listOf("FRONT_DESK")),HR("HR",listOf("HR_MANAGER")),LIBRARY("Librarians",listOf("LIBRARIAN"))
}
data class BroadcastAudience(val groups:Set<AudienceGroup> = emptySet(),val users:Map<String,String> = emptyMap(),val extra:String="",val savedTokens:List<String> = emptyList())
/** All recipient syntax lives here. No role-list permission or API is required. */
fun buildRecipientTokens(audience:BroadcastAudience,channel:BroadcastChannel):List<String>{
 val suffixes=when(channel){BroadcastChannel.EMAIL->listOf("EMAIL");BroadcastChannel.SMS,BroadcastChannel.WHATSAPP->listOf("PHONE");BroadcastChannel.IN_APP->listOf("IN_APP");BroadcastChannel.ALL->listOf("EMAIL","PHONE","IN_APP")}
 return buildList{
  addAll(audience.savedTokens)
  if(AudienceGroup.EVERYONE in audience.groups)suffixes.forEach{add("ROLE:ALL_$it")}
  else audience.groups.forEach{g->g.roles.forEach{role->suffixes.forEach{add("ROLE:$role:$it")}}}
  if(channel!=BroadcastChannel.IN_APP){audience.users.keys.forEach{id->suffixes.filter{it!="IN_APP"}.forEach{add("USER_ID_$it:$id")}}
   audience.extra.split(Regex("[,;\\s]+")).filter{it.isNotBlank()}.forEach{add(it)}
  }
 }.distinct()
}
enum class FieldInput{TEXT,MULTILINE,DATE,TIME,URL,CONTENT}
data class TemplateField(val key:String,val label:String,val input:FieldInput=FieldInput.TEXT,val required:Boolean=false,val helper:String="",val default:String="")
data class BroadcastTemplate(val key:String,val label:String,val description:String,val fields:List<TemplateField>)
private fun f(key:String,label:String,type:FieldInput=FieldInput.TEXT,required:Boolean=false,default:String="")=TemplateField(key,label,type,required,default=default)
val broadcastTemplates=listOf(
 BroadcastTemplate("custom-notification","Announcement","A general school update",listOf(f("announcementHeader","Announcement heading",default="School Announcement"),f("customHtmlContent","Announcement message",FieldInput.CONTENT,true),f("actionButtonLabel","Button label",default="Open School Portal"),f("actionButtonUrl","Button link",FieldInput.URL))),
 BroadcastTemplate("emergency-alert","Emergency alert","An urgent school-wide message",listOf(f("alertHeadline","Alert headline",required=true),f("alertMessage","Alert message",FieldInput.MULTILINE,true),f("branchName","Campus"),f("broadcastTime","Broadcast time"))),
 BroadcastTemplate("school-closure-alert","School closure","Closure and resumption details",listOf(f("closureReason","Reason for closure",required=true),f("closureDetails","Closure details",FieldInput.MULTILINE),f("closureDuration","Closure duration"),f("lastDayOfClasses","Last day of classes",FieldInput.DATE),f("resumptionDate","Resumption date",FieldInput.DATE),f("portalCalendarUrl","Calendar link",FieldInput.URL))),
 BroadcastTemplate("school-event-announcement","Event announcement","Invite your community to an event",listOf(f("eventName","Event name",required=true),f("eventDescription","Event description",FieldInput.MULTILINE),f("eventDate","Event date",FieldInput.DATE),f("eventTime","Event time",FieldInput.TIME),f("eventVenue","Event venue"),f("portalCalendarUrl","Calendar link",FieldInput.URL))),
 BroadcastTemplate("parent-meeting-invitation","Parent meeting invitation","Meeting details for parents",listOf(f("meetingTitle","Meeting title",required=true),f("meetingAgenda","Meeting agenda",FieldInput.MULTILINE),f("meetingDate","Meeting date",FieldInput.DATE),f("meetingTime","Meeting time",FieldInput.TIME),f("meetingVenue","Meeting venue"),f("portalRsvpUrl","RSVP link",FieldInput.URL)))
)
fun escapeBroadcastHtml(value:String)=value.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;")
/** Server fields are preserved for backend resolution; local values are escaped once. */
fun substituteBroadcastFields(text:String,fields:Map<String,String>,html:Boolean,serverFields:Set<String> = emptySet()):String=Regex("\\{\\{([A-Za-z0-9_]+)\\}\\}").replace(text){m->if(m.groupValues[1] in serverFields)return@replace m.value;val value=fields[m.groupValues[1]];require(!value.isNullOrBlank()){"A fill-in field has no value"};if(html)escapeBroadcastHtml(value)else value}
fun plainAnnouncementHtml(text:String)=text.lines().joinToString("<br>","<p>","</p>"){escapeBroadcastHtml(it)}
fun readableBroadcastDate(date:String):String{val epoch=SchoolOSCalendar.epochMillis(date)?:error("Choose a valid date");val day=((epoch/86400000+4)%7).toInt();val days=listOf("Sunday","Monday","Tuesday","Wednesday","Thursday","Friday","Saturday");val months=listOf("January","February","March","April","May","June","July","August","September","October","November","December");return "${days[day]}, ${date.takeLast(2).toInt()} ${months[date.substring(5,7).toInt()-1]} ${date.take(4)}"}
fun readableBroadcastTime(value:String):String{val parts=value.split(":");require(parts.size==2);val h=parts[0].toInt();val m=parts[1].toInt();require(h in 0..23&&m in 0..59);return "${if(h%12==0)12 else h%12}:${m.toString().padStart(2,'0')} ${if(h<12)"AM" else "PM"}"}
data class BroadcastFillIn(val name:String,val value:String="",val wireKey:String?=null){val key get()=wireKey?:broadcastFillInKey(name)}
fun broadcastFillInKey(name:String)=name.trim().lowercase().replace(Regex("[^a-z0-9]+"),"_").trim('_').take(64)
private val fillInPattern=Regex("\\{\\{([A-Za-z0-9_]+)\\}\\}")
fun usedBroadcastFields(text:String)=fillInPattern.findAll(text).map{it.groupValues[1]}.toSet()
/** Both system and custom placeholders remain raw for the background worker. */
data class ComposeBroadcastDraft(val channel:BroadcastChannel=BroadcastChannel.EMAIL,val audience:BroadcastAudience=BroadcastAudience(),val title:String="",val templateKey:String="custom-notification",val values:Map<String,String> = emptyMap(),val plainText:String="",val fillIns:List<BroadcastFillIn> = emptyList(),val serverFields:Set<String> = emptySet(),val attachments:List<BroadcastAttachment>?=null,
 val restoredTemplateKey:String?=null,val restoredValues:Map<String,String> = emptyMap(),
 val restoredTemplateVariables:Map<String,JsonElement> = emptyMap(),val restoredCustomVariables:Map<String,JsonElement> = emptyMap(),
 val scheduleOn:Boolean=false,val scheduleDate:String="",val scheduleTime:String="") {
 /** UTC instant for the chosen local date and time, or null while incomplete or invalid. */
 val scheduleIso get()=if(!scheduleOn||scheduleDate.isBlank()||scheduleTime.isBlank())null else localDateTimeToUtcIso(scheduleDate,scheduleTime,deviceTimeZoneId())
 val scheduleValid get()=!scheduleOn||(scheduleIso?.let{iso->runCatching{Instant.parse(iso)>Clock.System.now()+1.minutes}.getOrDefault(false)}==true)
 fun toggleGroup(group:AudienceGroup):ComposeBroadcastDraft{val groups=if(group in audience.groups)audience.groups-group else if(group==AudienceGroup.EVERYONE)setOf(group)else (audience.groups-AudienceGroup.EVERYONE)+group;return copy(audience=audience.copy(groups=groups))}
 fun editField(field:TemplateField,value:String)=copy(values=values+(field.key to value),plainText=if(channel==BroadcastChannel.ALL&&field.input==FieldInput.CONTENT&&(plainText.isBlank()||plainText==this.value(field)))value else plainText)
 val template get()=broadcastTemplates.first{it.key==templateKey}
 private val fieldValues get()=fillIns.associate{it.key to it.value}
 private val activeText get()=buildList{add(title);if(channel.email)template.fields.forEach{add(value(it))};if(channel!=BroadcastChannel.EMAIL)add(plainText)}.joinToString("\n")
 val usedFillIns get()=usedBroadcastFields(activeText)
 val unusedFillIns get()=fillIns.filter{it.key !in usedFillIns}
 val missingFillIns get()=fillIns.filter{it.key in usedFillIns&&it.value.isBlank()}.map{it.key}
 val fillInsValid get()=fillIns.all{it.key.isNotEmpty()&&it.key !in serverFields}&&fillIns.map{it.key}.distinct().size==fillIns.size&&missingFillIns.isEmpty()
 fun addFillIn(name:String,value:String):ComposeBroadcastDraft{val field=BroadcastFillIn(name.trim(),value);require(field.key.isNotEmpty()){"Use a field name containing letters or numbers"};require(field.key !in serverFields){"This name is reserved for a server field"};require(fillIns.none{it.key==field.key}){"A field with that name already exists"};return copy(fillIns=fillIns+field)}
 fun fillInValue(key:String,value:String)=copy(fillIns=fillIns.map{if(it.key==key)it.copy(value=value)else it})
 fun removeFillIn(key:String)=copy(fillIns=fillIns.filter{it.key!=key})
 fun resolveText(text:String)=substituteBroadcastFields(text,fieldValues,false,serverFields)
 fun previewText(text:String)=text
 fun insertFillIn(key:String,plain:Boolean):ComposeBroadcastDraft{require(key in serverFields||fillIns.any{it.key==key});val token="{{"+key+"}}";if(plain)return copy(plainText=plainText+token)
  val field=template.fields.first{it.input==FieldInput.CONTENT};return editField(field,value(field)+token)
 }

 fun value(field:TemplateField)=values[field.key]?:field.default
 val audienceValid get()=buildRecipientTokens(audience,channel).isNotEmpty()&&(channel==BroadcastChannel.IN_APP||audience.extra.split(Regex("[,;\\s]+")).filter{it.isNotBlank()}.all{it.contains('@')||Regex("\\+[0-9]+").matches(it)})
 val messageValid get()=fillInsValid&&title.isNotBlank()&&(!channel.email||template.fields.all{field->val v=previewText(value(field));(!field.required||v.isNotBlank())&&(v.isBlank()||when(field.input){FieldInput.URL->v.startsWith("https://")||v.startsWith("http://");FieldInput.DATE->(restoredTemplateKey==templateKey&&restoredValues[field.key]==v)||SchoolOSCalendar.epochMillis(v)!=null;FieldInput.TIME->(restoredTemplateKey==templateKey&&restoredValues[field.key]==v)||runCatching{readableBroadcastTime(v)}.isSuccess;else->true})})&&(channel==BroadcastChannel.EMAIL||plainText.isNotBlank())
 private val contentValid get()=audienceValid&&messageValid&&(attachments==null||(attachments.size<=5&&attachments.all{it.valid}))
 val valid get()=contentValid&&scheduleValid
 val draftValid get()=contentValid
 fun body(action:String="SEND_NOW",editing:Boolean=false):JsonObject {
  require(action in listOf("SAVE_DRAFT","SEND_NOW"))
  val saving=action=="SAVE_DRAFT"
  require(if(saving)draftValid else valid){"Check the audience and required message fields"}
  fun text(value:String)=value
  return buildJsonObject {
   put("action",action)
   put("customVariables",buildJsonObject{fillIns.forEach{field->val original=restoredCustomVariables[field.key];put(field.key,if(original!=null&&broadcastVariableText(original)==field.value)original else JsonPrimitive(field.value))}})
   put("recipients",JsonArray(buildRecipientTokens(audience,channel).map{JsonPrimitive(it)}))
   put("channel",channel.name);put("title",text(title).trim())
   if(!saving)scheduleIso?.let{put("scheduledFor",it)}
   put("plainTextMessage",if(channel==BroadcastChannel.EMAIL&&plainText.isEmpty())JsonNull else JsonPrimitive(text(plainText)))
   put("emailTemplateName",if(channel.email)JsonPrimitive(templateKey)else JsonNull)
   put("templateVariables",buildJsonObject {
    if(channel.email&&restoredTemplateKey==templateKey)restoredTemplateVariables.forEach{(key,value)->put(key,value)}
    if(channel.email)template.fields.forEach{field->
     if(restoredTemplateKey==templateKey&&field.key in restoredTemplateVariables&&restoredValues[field.key]==value(field)){
      put(field.key,restoredTemplateVariables.getValue(field.key));return@forEach
     }
     val original=value(field);val v=text(original)
     val rendered=runCatching{when {
      v.isBlank()->""
      field.input==FieldInput.CONTENT->plainAnnouncementHtml(original)
      field.input==FieldInput.DATE->readableBroadcastDate(v)
      field.input==FieldInput.TIME->readableBroadcastTime(v)
      else->v
     }}
     put(field.key,if(saving)rendered.getOrElse{if(field.input==FieldInput.CONTENT)plainAnnouncementHtml(original)else v}else rendered.getOrThrow())
    }
   })
   if(channel.email&&(attachments!=null||!editing))put("attachments",JsonArray(attachments.orEmpty().map{a->buildJsonObject{put("fileName",a.fileName);put("base64Content",a.base64Content);put("contentType",a.contentType)}}))
  }
 }
}
