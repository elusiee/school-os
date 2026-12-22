package com.empuci.schoolmgt.feature.settings
import com.empuci.schoolmgt.core.network.*
import com.empuci.schoolmgt.core.security.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import kotlinx.serialization.json.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
interface SettingsRepository{ suspend fun read(settings:Boolean=false):SchoolProfile; suspend fun update(body:JsonObject):SchoolProfile; suspend fun updateOrganization(body:JsonObject):SchoolProfile = error("Organization update unavailable") }
class SettingsApi(private val client:AuthenticatedSchoolApiClient):SettingsRepository{
 override suspend fun read(settings:Boolean)=decode(client.get(if(settings)"/organizations/settings" else "/organizations/me",SchoolRequestScope.ORGANIZATION).bodyAsText())
 override suspend fun update(body:JsonObject)=decode(client.request("/organizations/settings",HttpMethod.Patch,SchoolRequestScope.ORGANIZATION){contentType(ContentType.Application.Json);setBody(body.toString())}.bodyAsText())
 override suspend fun updateOrganization(body:JsonObject)=decode(client.request("/organizations/me",HttpMethod.Patch,SchoolRequestScope.ORGANIZATION){contentType(ContentType.Application.Json);setBody(body.toString())}.bodyAsText())
 private fun decode(text:String)=SchoolProfile(Json.parseToJsonElement(text).jsonObject).also{require(it.id.isNotBlank()){ "Missing school reference" };it.branding}
}
/** Tenant-scoped memory only; never persists a school's configuration across sign-out. */
class SchoolSettingsStore(private val repository:SettingsRepository,private val session:SessionManager){
 private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
 private val mutable=MutableStateFlow<SchoolProfile?>(null);val profile=mutable.asStateFlow()
 private val failure=MutableStateFlow<String?>(null);val error=failure.asStateFlow()
 private var identity:String?=null;private var generation=0;private var initial:Job?=null
 init{scope.launch{session.state.map{(it as? SessionState.SignedIn)?.session?.let{u->"${u.schoolSlug}:${u.user.organizationId}:${u.user.id}"}}.distinctUntilChanged().collect{key->identity=key;generation++;initial?.cancel();mutable.value=null;failure.value=null;if(key!=null)initial=scope.launch{try{refresh()}catch(e:CancellationException){throw e}catch(e:Exception){failure.value=e.message?:"School settings unavailable"}}}}}
 private fun org()=(session.state.value as? SessionState.SignedIn)?.session?.user?.organizationId?:error("Sign in to load school settings")
 private fun publish(value:SchoolProfile,token:Int,organization:String):SchoolProfile{check(token==generation&&org()==organization){"School context changed"};require(value.id==organization){"The settings belong to another school"};mutable.value=value;failure.value=null;return value}
 suspend fun refresh(settings:Boolean=false):SchoolProfile{val organization=org();val token=generation;val value=repository.read(settings);currentCoroutineContext().ensureActive();return publish(value,token,organization)}
 suspend fun save(baseline:SchoolProfile,edits:Map<String,String>,general:Map<String,String>):SchoolProfile{
  val organization=org();val token=generation;require(baseline.id==organization)
  val latest=repository.read(true);currentCoroutineContext().ensureActive();require(latest.id==organization)
  edits.keys.forEach{require(baseline.branding.at(it)==latest.branding.at(it)){"School settings changed elsewhere. Reload before saving."}}
  general.keys.forEach{require(baseline.raw[it]==latest.raw[it]){"School contact details changed elsewhere. Reload before saving."}}
  var config=latest.branding
  edits.forEach{(path,value)->val field=brandingSections.flatMap{it.fields}.first{it.path==path};require(brandingFieldError(field,value)==null){brandingFieldError(field,value).orEmpty()};config=config.withSetting(path,brandingValue(field,value))}
  if(edits["admissionConfig.enabled"]=="true")brandingSections.last().fields.filter{it.kind!=SettingKind.READONLY&&it.path!="admissionConfig.enabled"}.forEach{field->if(config.at(field.path)==null)config=config.withSetting(field.path,brandingValue(field,field.fallback))}
  val body=buildJsonObject{general.forEach{(key,value)->require(key in listOf("name","address","phone","email"));put(key,value)}
   if(edits.isNotEmpty())put("brandingConfig",if(latest.raw["brandingConfig"] is JsonObject)config else JsonPrimitive(config.toString()))
  }
  check(token==generation&&org()==organization){"School context changed"}
  val saved=repository.update(body);currentCoroutineContext().ensureActive();return publish(saved,token,organization)
 }
}
