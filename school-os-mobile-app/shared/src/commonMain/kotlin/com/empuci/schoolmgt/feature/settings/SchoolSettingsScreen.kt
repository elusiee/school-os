package com.empuci.schoolmgt.feature.settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Clock

@Composable fun SchoolSettingsRoute(onBack:()->Unit,vm:SchoolSettingsViewModel=koinViewModel()){
 val s by vm.state.collectAsStateWithLifecycle();var files by remember{mutableStateOf(false)}
 if(files)com.empuci.schoolmgt.feature.assets.AssetLibraryRoute({files=false}) else key(s.profile?.id){SchoolSettingsScreen(s,vm,onBack,onOpenFiles={files=true})}
}
@OptIn(kotlin.time.ExperimentalTime::class,androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable internal fun SchoolSettingsScreen(s:SchoolSettingsState,vm:SchoolSettingsViewModel,onBack:()->Unit,initialSection:String="General",onOpenFiles:(()->Unit)?=null){
 var selected by remember{mutableStateOf(initialSection)};var discard by remember{mutableStateOf(false)};var reload by remember{mutableStateOf(false)};var confirm by remember{mutableStateOf(false)}
 val enabled=s.profile!=null&&!s.loading&&!s.busy&&!s.denied
 fun back(){if(!s.busy){if(s.changed)discard=true else onBack()}}
 androidx.compose.ui.backhandler.BackHandler{back()};SchoolOSNavigationDraftGuard(s.changed,s.busy||s.loading)
 Scaffold(containerColor=MaterialTheme.colorScheme.background,topBar={SchoolOSTopBar("School settings",leading={SchoolOSIconAction(onClick={back()},enabled=!s.busy,description="Back",icon=Icons.Default.ArrowBack)},actions={SchoolOSIconAction(onClick={if(s.changed)reload=true else vm.load()},enabled=!s.busy&&!s.loading,description="Reload settings",icon=Icons.Default.Refresh)})},bottomBar={SchoolOSStickyActionBar("Save settings",{confirm=true},enabled=enabled&&s.valid&&s.changed,busy=s.busy,onCancel={back()})}){padding->
  Column(Modifier.fillMaxSize().padding(padding).imePadding().padding(SchoolOSSpace.screen),verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.sm)){
   if(s.loading)LinearProgressIndicator(Modifier.fillMaxWidth());s.error?.let{SchoolOSErrorBanner(it)};s.notice?.let{Text(it,color=MaterialTheme.colorScheme.primary)}
   if(s.denied)Text("The server denied access to school settings.")
   if(s.profile!=null){
    if(onOpenFiles!=null)SchoolOSCenteredAction{SchoolOSOutlinedButton(onClick=onOpenFiles,enabled=!s.busy){Text("Files & school logo")}}
    SchoolOSDropdownField("Settings section",selected,(listOf("General")+brandingSections.map{it.title}+"Preview").map{it to it},{selected=it},enabled=!s.busy)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.md)){
     when(selected){
      "General"->{Text("Organization details",style=MaterialTheme.typography.titleMedium);listOf("name" to "Registered school name","address" to "Address","phone" to "Phone","email" to "Email").forEach{(key,label)->SchoolOSTextField(s.general[key]?:s.profile.raw.setting(key),{vm.general(key,it)},label,enabled=enabled,singleLine=key!="address")};SchoolOSKeyValueRow("School URL slug",s.profile.raw.setting("slug"));Text("School settings apply across all campuses. The school URL slug is read-only here.",style=MaterialTheme.typography.bodySmall)}
      "Preview"->BrandingPreview(s.config,s.profile.name)
      else->{val section=brandingSections.first{it.title==selected};Text(section.title,style=MaterialTheme.typography.titleMedium)
       if(selected=="Admission numbers"){
        Text(if(s.config.setting("admissionConfig.enabled")=="true")"Automatic: the server assigns each new admission number." else "Manual: admission numbers must be entered during enrollment.")
        SchoolOSKeyValueRow("Example next number",admissionPreview(s.config,Clock.System.now().toString().take(4).toInt()))
        Text("Example only. The server allocates unique numbers and maintains the sequence. Existing students keep their numbers.",style=MaterialTheme.typography.bodySmall)
       }
       section.fields.forEach{field->val value=s.value(field);when(field.kind){
        SettingKind.BOOLEAN->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(field.label,Modifier.weight(1f));Switch(value=="true",{vm.edit(field,it.toString())},enabled=enabled)}
        SettingKind.READONLY->SchoolOSKeyValueRow(field.label,value.ifBlank{"Not set"})
        else->{SchoolOSTextField(value,{vm.edit(field,it)},field.label,enabled=enabled,singleLine=field.kind!=SettingKind.ASSET)
         if(field.kind==SettingKind.COLOR)Surface(Modifier.fillMaxWidth().height(SchoolOSSize.pill),color=schoolBrandColor(value,MaterialTheme.colorScheme.primary),shape=SchoolOSShape.control){}
         brandingFieldError(field,value)?.let{Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)}
        }
       };if(field.helper.isNotBlank())Text(field.helper,style=MaterialTheme.typography.bodySmall)}
      }
     }
    }
   }
  }
 }
 if(discard||reload)AlertDialog(onDismissRequest={discard=false;reload=false},title={Text("Discard unsaved settings?")},text={Text("Your saved settings will be kept.")},dismissButton={SchoolOSTextButton({discard=false;reload=false}){Text("Keep editing")}},confirmButton={SchoolOSButton({val loading=reload;discard=false;reload=false;if(loading)vm.load()else onBack()}){Text("Discard")}})
 if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Save school settings?")},text={Text("These changes apply across the school. Admission mode affects new enrollments; existing admission numbers are unchanged.")},dismissButton={SchoolOSTextButton({confirm=false}){Text("Cancel")}},confirmButton={SchoolOSButton({confirm=false;vm.save()},enabled=enabled&&s.valid){Text("Save")}})
}
@Composable internal fun BrandingPreview(config:kotlinx.serialization.json.JsonObject,name:String){
 val primary=schoolBrandColor(config.setting("theme.primaryColor"),MaterialTheme.colorScheme.primary)
 val show=config.setting("portal.showSchoolBranding","true")=="true"
 Surface(color=primary,contentColor=schoolBrandInk(primary),shape=SchoolOSShape.card){Column(Modifier.fillMaxWidth().padding(SchoolOSSpace.screen),verticalArrangement=Arrangement.spacedBy(SchoolOSSpace.sm)){
  Text(if(show)config.setting("school.shortName").ifBlank{"School"}else "School portal",style=MaterialTheme.typography.titleMedium)
  if(show){Text(config.setting("school.name").ifBlank{name});Text(config.setting("school.motto"))}
 }}
 Text("Report card branding",style=MaterialTheme.typography.titleMedium)
 if(config.setting("documents.reportCard.showLogo","true")=="true")SchoolOSKeyValueRow("Logo",config.setting("assets.logo").ifBlank{"No logo configured"})
 if(config.setting("documents.reportCard.showSchoolMotto","true")=="true")Text(config.setting("school.motto"))
 if(config.setting("documents.reportCard.showWatermark","true")=="true")Text(config.setting("assets.watermark"),color=MaterialTheme.colorScheme.onSurfaceVariant)
 SchoolOSKeyValueRow("Document font",config.setting("typography.fontFamily","Inter"))
 SchoolOSKeyValueRow("Currency",config.setting("localization.currencySymbol","₦")+" 1,234.50 · "+config.setting("localization.currency","NGN"))
 SchoolOSKeyValueRow("Date and time",config.setting("localization.dateFormat","DD/MM/YYYY")+" · "+config.setting("localization.timeFormat","12-hour"))
 SchoolOSKeyValueRow("Locale and timezone",config.setting("localization.locale","en-NG")+" · "+config.setting("localization.timezone","Africa/Lagos"))
 SchoolOSKeyValueRow("Sidebar",config.setting("layout.sidebar.position","left")+" · "+if(config.setting("layout.sidebar.collapsible","true")=="true")"Collapsible" else "Permanent on wide screens")
 SchoolOSKeyValueRow("Portal favicon",config.setting("assets.favicon").ifBlank{"Not configured"})
 Text("Asset links and document settings are supplied to the school's portal and document renderers. Favicon applies to web pages.",style=MaterialTheme.typography.bodySmall)
}
