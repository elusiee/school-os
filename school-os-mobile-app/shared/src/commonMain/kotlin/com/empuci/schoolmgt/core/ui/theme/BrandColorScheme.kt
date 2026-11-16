package com.empuci.schoolmgt.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * Builds every Material color slot from the school's branding colors, so nothing in the app depends on a
 * hard-coded palette once a school has configured its theme. Text and icon colors are always adjusted until
 * they reach WCAG AA contrast against the surface they sit on, whatever colors the school picks.
 */
fun schoolOSColorScheme(brand:SchoolBrandInputs,dark:Boolean):ColorScheme{
    val white=Color.White;val black=Color.Black
    return if(!dark){
        // A dark "background" colour cannot be used in light mode; keep its hue but lift it.
        val bg=if(brand.background.luminance()>0.55f)brand.background else lerp(brand.background,white,0.9f)
        val surface=lerp(bg,white,0.72f)
        val onSurface=ensureContrast(ensureContrast(lerp(brand.primary,black,0.82f),surface,9f),bg,7f)
        val onVariant=ensureContrast(ensureContrast(lerp(onSurface,surface,0.40f),surface,4.6f),bg,4.6f)
        // Primary doubles as text/icon colour on surfaces, so very pale brand colours are deepened just enough to stay visible.
        val primary=ensureContrast(brand.primary,surface,3f)
        val primaryContainer=lerp(surface,primary,0.14f)
        val secondaryContainer=lerp(surface,brand.secondary,0.16f)
        val tertiaryContainer=lerp(surface,brand.accent,0.18f)
        lightColorScheme(
            primary=primary,onPrimary=schoolBrandInk(primary),
            primaryContainer=primaryContainer,onPrimaryContainer=ensureContrast(lerp(primary,black,0.6f),primaryContainer,4.6f),
            secondary=brand.secondary,onSecondary=schoolBrandInk(brand.secondary),
            secondaryContainer=secondaryContainer,onSecondaryContainer=ensureContrast(lerp(brand.secondary,black,0.6f),secondaryContainer,4.6f),
            tertiary=brand.accent,onTertiary=schoolBrandInk(brand.accent),
            tertiaryContainer=tertiaryContainer,onTertiaryContainer=ensureContrast(lerp(brand.accent,black,0.65f),tertiaryContainer,4.6f),
            background=bg,onBackground=onSurface,surface=surface,onSurface=onSurface,
            surfaceVariant=lerp(bg,onSurface,0.06f),onSurfaceVariant=onVariant,
            surfaceContainerLowest=surface,surfaceContainerLow=lerp(bg,white,0.35f),surfaceContainer=lerp(bg,onSurface,0.04f),
            surfaceContainerHigh=lerp(bg,onSurface,0.08f),surfaceContainerHighest=lerp(bg,onSurface,0.12f),
            surfaceBright=surface,surfaceDim=lerp(bg,onSurface,0.08f),
            outline=lerp(bg,onSurface,0.20f),outlineVariant=lerp(bg,onSurface,0.11f),
            error=SchoolOSLightColors.error,onError=SchoolOSLightColors.onError,
            errorContainer=SchoolOSLightColors.errorContainer,onErrorContainer=SchoolOSLightColors.onErrorContainer,
            inverseSurface=lerp(primary,black,0.86f),inverseOnSurface=white,inversePrimary=lerp(primary,white,0.55f),
            scrim=black,surfaceTint=primary
        )
    }else{
        val bg=lerp(brand.primary,black,0.92f)
        val surface=lerp(bg,white,0.07f)
        fun lift(color:Color)=ensureContrast(if(color.luminance()<0.25f)lerp(color,white,0.35f)else color,surface,4.6f)
        val primary=lift(brand.primary);val secondary=lift(brand.secondary);val tertiary=lift(brand.accent)
        val onSurface=ensureContrast(lerp(white,brand.primary,0.08f),surface,9f)
        val onVariant=ensureContrast(ensureContrast(lerp(onSurface,surface,0.35f),surface,4.6f),bg,4.6f)
        val primaryContainer=lerp(surface,primary,0.30f)
        val secondaryContainer=lerp(surface,secondary,0.30f)
        val tertiaryContainer=lerp(surface,tertiary,0.30f)
        darkColorScheme(
            primary=primary,onPrimary=schoolBrandInk(primary),
            primaryContainer=primaryContainer,onPrimaryContainer=ensureContrast(lerp(primary,white,0.8f),primaryContainer,4.6f),
            secondary=secondary,onSecondary=schoolBrandInk(secondary),
            secondaryContainer=secondaryContainer,onSecondaryContainer=ensureContrast(lerp(secondary,white,0.8f),secondaryContainer,4.6f),
            tertiary=tertiary,onTertiary=schoolBrandInk(tertiary),
            tertiaryContainer=tertiaryContainer,onTertiaryContainer=ensureContrast(lerp(tertiary,white,0.8f),tertiaryContainer,4.6f),
            background=bg,onBackground=onSurface,surface=surface,onSurface=onSurface,
            surfaceVariant=lerp(surface,white,0.06f),onSurfaceVariant=onVariant,
            surfaceContainerLowest=bg,surfaceContainerLow=lerp(bg,white,0.05f),surfaceContainer=lerp(bg,white,0.09f),
            surfaceContainerHigh=lerp(bg,white,0.13f),surfaceContainerHighest=lerp(bg,white,0.17f),
            surfaceBright=lerp(bg,white,0.13f),surfaceDim=bg,
            outline=lerp(surface,white,0.22f),outlineVariant=lerp(surface,white,0.12f),
            error=SchoolOSDarkColors.error,onError=SchoolOSDarkColors.onError,
            errorContainer=SchoolOSDarkColors.errorContainer,onErrorContainer=SchoolOSDarkColors.onErrorContainer,
            inverseSurface=lerp(white,brand.primary,0.1f),inverseOnSurface=surface,inversePrimary=lerp(brand.primary,black,0.1f),
            scrim=black,surfaceTint=primary
        )
    }
}
