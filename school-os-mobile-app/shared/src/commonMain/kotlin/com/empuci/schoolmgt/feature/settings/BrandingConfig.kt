package com.empuci.schoolmgt.feature.settings
import kotlinx.serialization.json.*

enum class SettingKind{TEXT,BOOLEAN,COLOR,INTEGER,ASSET,FORMAT,READONLY}
data class BrandingField(val path:String,val label:String,val kind:SettingKind=SettingKind.TEXT,val fallback:String="",val helper:String="")
data class BrandingSection(val title:String,val fields:List<BrandingField>)
private fun f(path:String,label:String,kind:SettingKind=SettingKind.TEXT,value:String="",helper:String="")=BrandingField(path,label,kind,value,helper)
val brandingSections=listOf(
 BrandingSection("School identity",listOf(f("school.name","School name"),f("school.shortName","Short name"),f("school.motto","Motto"))),
 BrandingSection("Theme",listOf(f("theme.primaryColor","Primary color",SettingKind.COLOR,"#039c88"),f("theme.secondaryColor","Secondary color",SettingKind.COLOR,"#111111"),f("theme.accentColor","Accent color",SettingKind.COLOR,"#02776a"),f("theme.sidebarColor","Sidebar color",SettingKind.COLOR,"#0b0f0e"),f("theme.backgroundColor","Background color",SettingKind.COLOR,"#f4f7f6"))),
 BrandingSection("Assets",listOf(f("assets.logo","Logo URL",SettingKind.ASSET),f("assets.favicon","Favicon URL",SettingKind.ASSET),f("assets.watermark","Document watermark"))),
 BrandingSection("Layout and portal",listOf(f("layout.sidebar.position","Sidebar position",value="left",helper="left or right"),f("layout.sidebar.collapsible","Collapsible sidebar",SettingKind.BOOLEAN,"true"),f("portal.showSchoolBranding","Show school branding",SettingKind.BOOLEAN,"true"))),
 BrandingSection("Report card documents",listOf(f("documents.reportCard.showLogo","Show logo",SettingKind.BOOLEAN,"true"),f("documents.reportCard.showWatermark","Show watermark",SettingKind.BOOLEAN,"true"),f("documents.reportCard.showSchoolMotto","Show school motto",SettingKind.BOOLEAN,"true"))),
 BrandingSection("Typography",listOf(f("typography.fontFamily","Font family",value="Inter",helper="Used by documents; native screens use the available system font."))),
 BrandingSection("Localization",listOf(f("localization.locale","Locale",value="en-NG"),f("localization.currency","Currency code",value="NGN"),f("localization.currencySymbol","Currency symbol",value="₦"),f("localization.timezone","Timezone",value="Africa/Lagos"),f("localization.dateFormat","Date format",value="DD/MM/YYYY",helper="DD/MM/YYYY, MM/DD/YYYY or YYYY-MM-DD"),f("localization.timeFormat","Time format",value="12-hour",helper="12-hour or 24-hour"))),
 BrandingSection("Admission numbers",listOf(f("admissionConfig.enabled","Automatic admission numbers",SettingKind.BOOLEAN,"false"),f("admissionConfig.format","Number format",SettingKind.FORMAT,"{PREFIX}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}","Tokens: {PREFIX}, {SEPARATOR}, {YEAR}, {SEQ}"),f("admissionConfig.prefix","Prefix",value="SCH"),f("admissionConfig.separator","Separator",value="-"),f("admissionConfig.paddingLength","Sequence digits",SettingKind.INTEGER,"4"),f("admissionConfig.sequenceReset","Sequence reset policy",value="YEARLY",helper="Backend policy, for example YEARLY. The server manages resets."),f("admissionConfig.lastSequenceYear","Last sequence year",SettingKind.READONLY),f("admissionConfig.currentSequenceCounter","Current sequence counter",SettingKind.READONLY)))
)
fun brandingObject(value:JsonElement?):JsonObject=when(value){null,JsonNull->JsonObject(emptyMap());is JsonObject->value;is JsonPrimitive->{require(value.isString){"Branding configuration must be a JSON object"};Json.parseToJsonElement(value.content) as? JsonObject?:error("Branding configuration must be a JSON object")};else->error("Branding configuration must be a JSON object")}
fun JsonObject.at(path:String):JsonElement?=path.split('.').fold(this as JsonElement?){value,key->(value as? JsonObject)?.get(key)}
fun JsonObject.setting(path:String,fallback:String="")=(at(path) as? JsonPrimitive)?.contentOrNull?:fallback
fun JsonObject.withSetting(path:String,value:JsonElement):JsonObject{val keys=path.split('.');fun put(node:JsonObject,index:Int):JsonObject{val key=keys[index];val old=node[key];require(index==keys.lastIndex||old==null||old==JsonNull||old is JsonObject){"Cannot overwrite an incompatible configuration section"};return JsonObject(node+(key to if(index==keys.lastIndex)value else put(old as? JsonObject?:JsonObject(emptyMap()),index+1)))};return put(this,0)}
fun brandingFieldError(field:BrandingField,value:String):String?=when{
 field.kind==SettingKind.COLOR&&!Regex("#[0-9a-fA-F]{6}").matches(value)->"Use a color such as #1e3a8a"
 field.kind==SettingKind.BOOLEAN&&value.toBooleanStrictOrNull()==null->"Choose on or off"
 field.kind==SettingKind.INTEGER&&(value.toIntOrNull() !in 1..12)->"Use 1 to 12 digits"
 field.kind==SettingKind.ASSET&&value.isNotBlank()&&!(value.startsWith("https://")&&value.none{it.isWhitespace()||it in "\"'<>\\"}||Regex("data:image/(png|jpeg|webp);base64,[A-Za-z0-9+/=]+").matches(value))->"Use a secure image URL or PNG/JPEG/WebP data image"
 field.kind==SettingKind.FORMAT&&(Regex("\\{SEQ\\}").findAll(value).count()!=1||Regex("\\{[^}]+\\}").findAll(value).any{it.value !in setOf("{PREFIX}","{SEPARATOR}","{YEAR}","{SEQ}")}||value.replace(Regex("\\{[^}]+\\}"),"").any{it=='{'||it=='}'})->"Include {SEQ} once and use only supported tokens"
 field.path=="layout.sidebar.position"&&value !in listOf("left","right")->"Choose left or right"
 field.path=="localization.dateFormat"&&value !in listOf("DD/MM/YYYY","MM/DD/YYYY","YYYY-MM-DD")->"Choose a supported date format"
 field.path=="localization.timeFormat"&&value !in listOf("12-hour","24-hour")->"Choose 12-hour or 24-hour"
 field.path=="localization.currency"&&!Regex("[A-Z]{3}").matches(value)->"Use a three-letter currency code"
 field.path=="localization.timezone"&&value.isBlank()->"Enter the school timezone"
 else->null
}
fun brandingValue(field:BrandingField,value:String):JsonElement=when(field.kind){SettingKind.BOOLEAN->JsonPrimitive(value.toBooleanStrict());SettingKind.INTEGER->JsonPrimitive(value.toInt());SettingKind.ASSET->if(value.isBlank())JsonNull else JsonPrimitive(value);SettingKind.READONLY->error("Sequence counters are maintained by the server");else->JsonPrimitive(value)}
data class SchoolProfile(val raw:JsonObject){
 val id get()=raw.setting("id")
 val branding get()=brandingObject(raw["brandingConfig"])
 val automaticAdmission get()=(branding.at("admissionConfig.enabled") as? JsonPrimitive)?.booleanOrNull==true
 val name get()=branding.setting("school.name").ifBlank{raw.setting("name","School")}
}
fun admissionPreview(config:JsonObject,year:Int):String=runCatching{val digits=config.setting("admissionConfig.paddingLength","4").toInt().coerceIn(1,12);val counter=config.setting("admissionConfig.currentSequenceCounter","0").toLong().coerceAtLeast(0);val lastYear=config.setting("admissionConfig.lastSequenceYear").toIntOrNull();val reset=config.setting("admissionConfig.sequenceReset")=="YEARLY"&&lastYear!=year;config.setting("admissionConfig.format","{PREFIX}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}").replace("{PREFIX}",config.setting("admissionConfig.prefix","SCH")).replace("{SEPARATOR}",config.setting("admissionConfig.separator","-")).replace("{YEAR}",year.toString()).replace("{SEQ}",(if(reset)1 else Mathless.increment(counter)).toString().padStart(digits,'0'))}.getOrDefault("Preview unavailable")
private object Mathless{fun increment(n:Long):Long{require(n<Long.MAX_VALUE);return n+1}}
/** Preview only. Allocation and uniqueness always belong to the backend. */
fun admissionForEnrollment(config:JsonObject,manual:String):String?=if((config.at("admissionConfig.enabled")as? JsonPrimitive)?.booleanOrNull==true)null else manual.trim().also{require(it.isNotEmpty()){"Enter an admission number for manual mode"}}
