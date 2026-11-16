package com.empuci.schoolmgt.feature.settings
import java.text.SimpleDateFormat
import java.text.ParsePosition
import java.util.Locale
import java.util.TimeZone
import com.empuci.schoolmgt.feature.reportcards.normalizedReportInstant
internal actual fun formatSchoolTimestamp(iso:String,timezone:String,locale:String,dateFormat:String,timeFormat:String):String{
 val normalized=normalizedReportInstant(iso)?:return "Date unavailable"
 return try{val parser=SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ",Locale.US).apply{isLenient=false;timeZone=TimeZone.getTimeZone("UTC")};val pos=ParsePosition(0);val date=parser.parse(normalized,pos)?:return "Date unavailable";if(pos.index!=normalized.length)return "Date unavailable"
 val zone=timezone.takeIf{it in TimeZone.getAvailableIDs()}?:"UTC"
 SimpleDateFormat(schoolDatePattern(dateFormat)+if(timeFormat=="24-hour")", HH:mm" else ", hh:mm a",Locale.forLanguageTag(locale)).apply{timeZone=TimeZone.getTimeZone(zone)}.format(date)
 }catch(_:Exception){"Date unavailable"}
}
