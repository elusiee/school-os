@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package com.empuci.schoolmgt.feature.settings
import platform.Foundation.*
import com.empuci.schoolmgt.feature.reportcards.normalizedReportInstant
internal actual fun formatSchoolTimestamp(iso:String,timezone:String,locale:String,dateFormat:String,timeFormat:String):String{
 val normalized=normalizedReportInstant(iso)?:return "Date unavailable"
 val parser=NSDateFormatter().apply{this.locale=NSLocale(localeIdentifier="en_US_POSIX");timeZone=NSTimeZone.timeZoneForSecondsFromGMT(0);this.dateFormat="yyyy-MM-dd'T'HH:mm:ssZ";lenient=false}
 val date=parser.dateFromString(normalized)?:return "Date unavailable"
 return NSDateFormatter().apply{this.locale=NSLocale(localeIdentifier=locale.replace('-','_'));timeZone=NSTimeZone.timeZoneWithName(timezone)?:NSTimeZone.timeZoneForSecondsFromGMT(0);this.dateFormat=schoolDatePattern(dateFormat)+if(timeFormat=="24-hour")", HH:mm" else ", hh:mm a"}.stringFromDate(date)
}
