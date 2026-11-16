package com.empuci.schoolmgt.feature.settings
import kotlinx.serialization.json.JsonObject
internal expect fun formatSchoolTimestamp(iso:String,timezone:String,locale:String,dateFormat:String,timeFormat:String):String
internal fun JsonObject.schoolTimestamp(iso:String)=formatSchoolTimestamp(iso,setting("localization.timezone","UTC"),setting("localization.locale","en-NG"),setting("localization.dateFormat","DD/MM/YYYY"),setting("localization.timeFormat","12-hour"))
internal fun schoolDatePattern(format:String)=when(format){"MM/DD/YYYY"->"MM/dd/yyyy";"YYYY-MM-DD"->"yyyy-MM-dd";else->"dd/MM/yyyy"}
