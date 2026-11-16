package com.empuci.schoolmgt.core.ui.theme

import kotlin.test.Test
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance

class SchoolOSThemeTest {
@Test fun accessibleTextPairsAndThemeSelection() {
    var checks = 0
    fun expect(ok: Boolean) { check(ok); checks++ }
    fun ratio(a: Color, b: Color): Float {
        val x = a.luminance(); val y = b.luminance()
        return (maxOf(x,y)+.05f)/(minOf(x,y)+.05f)
    }
    for (scheme in listOf(SchoolOSLightColors, SchoolOSDarkColors)) {
        for ((text,bg) in listOf(scheme.onSurface to scheme.surface,scheme.onBackground to scheme.background,
            scheme.onSurfaceVariant to scheme.surface, scheme.onSurfaceVariant to scheme.background,
            scheme.onPrimary to scheme.primary, scheme.onPrimaryContainer to scheme.primaryContainer,
            scheme.onErrorContainer to scheme.errorContainer)) expect(ratio(text,bg.compositeOver(scheme.surface))>=4.5f)
    }
    for ((c,scheme) in listOf(LightStatus to SchoolOSLightColors, DarkStatus to SchoolOSDarkColors)) {
        for (bg in listOf(scheme.surface, scheme.background)) {
            expect(ratio(c.onSuccess,c.success.compositeOver(bg)) >= 4.5f)
            expect(ratio(c.onWarning,c.warning.compositeOver(bg)) >= 4.5f)
            expect(ratio(c.onError,c.error.compositeOver(bg)) >= 4.5f)
        }
    }
    val saved = mutableListOf<ThemeMode>()
    val controller = ThemeController(ThemeMode.System) { saved += it }
    expect(controller.mode == ThemeMode.System)
    controller.select(ThemeMode.Dark); expect(controller.mode == ThemeMode.Dark && saved.last() == ThemeMode.Dark)
    controller.select(ThemeMode.Light); expect(controller.mode == ThemeMode.Light && saved.last() == ThemeMode.Light)
    controller.select(ThemeMode.System); expect(saved == listOf(ThemeMode.Dark, ThemeMode.Light, ThemeMode.System))
    expect(SchoolOSTypography.bodyMedium.fontSize.value == 14f)
    expect(SchoolOSTypography.headlineSmall.lineHeight.value == 26f)
    expect(SchoolOSSize.touch.value == 48f)
    println("$checks theme contrast, state and token checks passed")
}

}
