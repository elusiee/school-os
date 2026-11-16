package com.empuci.schoolmgt.feature.settings
import androidx.lifecycle.*
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
data class SchoolSettingsState(val profile:SchoolProfile?=null,val edits:Map<String,String> = emptyMap(),val general:Map<String,String> = emptyMap(),val loading:Boolean=false,val busy:Boolean=false,val denied:Boolean=false,val error:String?=null,val notice:String?=null){
 val changed get()=edits.isNotEmpty()||general.isNotEmpty()
 val config get()=edits.entries.fold(profile?.branding?:kotlinx.serialization.json.JsonObject(emptyMap())){c,(path,value)->val field=brandingSections.flatMap{it.fields}.first{it.path==path};if(brandingFieldError(field,value)==null)c.withSetting(path,brandingValue(field,value))else c}
 fun value(field:BrandingField)=edits[field.path]?:profile?.branding?.setting(field.path,field.fallback)?:field.fallback
 val valid get()=profile!=null&&edits.all{(path,value)->brandingFieldError(brandingSections.flatMap{it.fields}.first{it.path==path},value)==null}&&general["name"]?.isBlank()!=true&&general["email"]?.let{it.isBlank()||it.contains('@')}!=false
}
class SchoolSettingsViewModel(private val store:SchoolSettingsStore):ViewModel(){
 private val mutable=MutableStateFlow(SchoolSettingsState());val state=mutable.asStateFlow();private var job:Job?=null
 init{viewModelScope.launch{store.profile.collect{p->val s=mutable.value;if(p?.id!=s.profile?.id){job?.cancel();mutable.value=SchoolSettingsState(profile=p)} }};load()}
 fun load(){val s=mutable.value;if(s.loading||s.busy)return;mutable.value=s.copy(loading=true,error=null);job=viewModelScope.launch{try{val p=store.refresh(true);mutable.value=SchoolSettingsState(profile=p,notice="Settings loaded") }catch(e:CancellationException){throw e}catch(e:Exception){mutable.value=mutable.value.copy(error=e.message,denied=e is SchoolApiHttpException&&e.statusCode==403)}finally{mutable.value=mutable.value.copy(loading=false)}}}
 fun edit(field:BrandingField,value:String){val s=mutable.value;if(s.busy||s.loading||s.denied||field.kind==SettingKind.READONLY)return;val original=s.profile?.branding?.setting(field.path,field.fallback);mutable.value=s.copy(edits=if(value==original)s.edits-field.path else s.edits+(field.path to value),notice=null,error=null)}
 fun general(key:String,value:String){val s=mutable.value;if(s.busy||s.loading||s.denied)return;mutable.value=s.copy(general=if(value==s.profile?.raw?.setting(key))s.general-key else s.general+(key to value),notice=null,error=null)}
 fun save(){val s=mutable.value;if(!s.valid||!s.changed||s.busy||s.loading||s.denied)return;mutable.value=s.copy(busy=true,error=null);job=viewModelScope.launch{try{val p=store.save(s.profile!!,s.edits,s.general);mutable.value=SchoolSettingsState(profile=p,notice="School settings saved") }catch(e:CancellationException){throw e}catch(e:Exception){mutable.value=mutable.value.copy(error=e.message,denied=e is SchoolApiHttpException&&e.statusCode==403)}finally{mutable.value=mutable.value.copy(busy=false)}}}
}
