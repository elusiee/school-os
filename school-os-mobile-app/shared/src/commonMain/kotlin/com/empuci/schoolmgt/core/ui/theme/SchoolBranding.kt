package com.empuci.schoolmgt.core.ui.theme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.empuci.schoolmgt.feature.settings.SchoolProfile
import com.empuci.schoolmgt.feature.settings.brandingSections
import com.empuci.schoolmgt.feature.settings.setting
val LocalSchoolProfile=staticCompositionLocalOf<SchoolProfile?>{null}
val LocalSchoolSettingsError=staticCompositionLocalOf<String?>{null}
val LocalReloadSchoolSettings=staticCompositionLocalOf<()->Unit>{{}}

/**
 * Reads the colors the school (or its website) stored in brandingConfig. Accepts #RGB, #RRGGBB, #RRGGBBAA,
 * the same without the leading "#", and rgb(r, g, b), so a value saved by the website always applies.
 */
fun parseBrandColor(value:String):Color?{
    val text=value.trim()
    Regex("(?i)rgba?\\(\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*(?:,[^)]*)?\\)").matchEntire(text)?.let{m->
        val (r,g,b)=m.destructured
        return if(r.toInt()<=255&&g.toInt()<=255&&b.toInt()<=255)Color(r.toInt(),g.toInt(),b.toInt()) else null
    }
    var hex=text.removePrefix("#")
    if(!Regex("[0-9a-fA-F]+").matches(hex))return null
    if(hex.length==3||hex.length==4)hex=hex.take(3).map{"$it$it"}.joinToString("")
    if(hex.length==8)hex=hex.take(6)
    if(hex.length!=6)return null
    return Color(0xFF000000L+hex.toLong(16))
}
fun schoolBrandColor(value:String,fallback:Color):Color=parseBrandColor(value)?:fallback
fun schoolBrandInk(color:Color)=if(color.luminance()>0.179)Color.Black else Color.White

fun contrastRatio(a:Color,b:Color):Float{val x=a.luminance();val y=b.luminance();return (maxOf(x,y)+.05f)/(minOf(x,y)+.05f)}

/** Nudges [foreground] toward black or white until it reaches [minimum] contrast against [background]. */
fun ensureContrast(foreground:Color,background:Color,minimum:Float=4.5f):Color{
    if(contrastRatio(foreground,background)>=minimum)return foreground
    val target=if(background.luminance()>0.5f)Color.Black else Color.White
    var color=foreground;var steps=0
    while(contrastRatio(color,background)<minimum&&steps<24){color=lerp(color,target,0.12f);steps++}
    return if(contrastRatio(color,background)>=minimum)color else target
}

/** The five colors a school can set, resolved with the same defaults the settings screen and website show. */
data class SchoolBrandInputs(val primary:Color,val secondary:Color,val accent:Color,val background:Color,val sidebar:Color)

fun schoolBrandInputs(config:kotlinx.serialization.json.JsonObject):SchoolBrandInputs{
    val defaults=brandingSections.first{it.title=="Theme"}.fields.associate{it.path to it.fallback}
    fun pick(path:String):Color{
        val stored=config.setting(path)
        return parseBrandColor(stored)?:parseBrandColor(defaults[path].orEmpty())?:Color(0xFF039C88)
    }
    return SchoolBrandInputs(pick("theme.primaryColor"),pick("theme.secondaryColor"),pick("theme.accentColor"),pick("theme.backgroundColor"),pick("theme.sidebarColor"))
}
