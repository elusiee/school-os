package com.empuci.schoolmgt.core.ui.theme

import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

// Empuci palette taken from the logo: logo black and logo green (about #039C88), on soft green-tinted neutrals.
// Compatibility names used by unmigrated screens. All literal colours live in this package.
val Navy900 = Color(0xFF070A09)
val Navy700 = Color(0xFF00443A)
val Blue500 = Color(0xFF039C88)
val Blue400 = Color(0xFF039C88)
val Background = Color(0xFFF4F7F6)
val TextDark = Color(0xFF0B0F0E)
val TextMuted = Color(0xFF4A5654)
val White = Color(0xFFFFFFFF)
val Black = Color(0xFF000000)

val SchoolOSLightColors = lightColorScheme(
    primary = Blue500, onPrimary = Black, primaryContainer = Color(0xFFD2F1EB), onPrimaryContainer = Navy700,
    secondary = Color(0xFF1B1F1E), onSecondary = White, secondaryContainer = Color(0xFFE3E8E7), onSecondaryContainer = Color(0xFF1B1F1E),
    tertiary = Color(0xFF02776A), onTertiary = White, tertiaryContainer = Color(0xFFC6E7E1), onTertiaryContainer = Color(0xFF003C34),
    background = Background, onBackground = TextDark, surface = White, onSurface = TextDark,
    surfaceVariant = Color(0xFFE8EEEC), onSurfaceVariant = TextMuted,
    surfaceContainerLowest = White, surfaceContainerLow = Background, surfaceContainer = Color(0xFFEBF0EE),
    surfaceContainerHigh = Color(0xFFE3E9E7), surfaceContainerHighest = Color(0xFFDCE3E1),
    surfaceBright = White, surfaceDim = Color(0xFFE3E9E7),
    outline = Color(0xFFCBD5D2), outlineVariant = Color(0xFFE0E7E5),
    error = Color(0xFFDC2626), onError = White, errorContainer = Color(0xFFFEE2E2), onErrorContainer = Color(0xFF991B1B),
    inverseSurface = Color(0xFF1B1F1E), inverseOnSurface = Color(0xFFE6EEEC), inversePrimary = Color(0xFF4FD1BC),
    scrim = Black, surfaceTint = Blue500
)
val SchoolOSDarkColors = darkColorScheme(
    primary = Blue400, onPrimary = Black, primaryContainer = Color(0xFF064E44), onPrimaryContainer = Color(0xFFCFF5EE),
    secondary = Color(0xFFD6DEDC), onSecondary = Color(0xFF0B0F0E), secondaryContainer = Color(0xFF2A3331), onSecondaryContainer = Color(0xFFE1E9E7),
    tertiary = Color(0xFF4FD1BC), onTertiary = Black, tertiaryContainer = Color(0xFF0B4B42), onTertiaryContainer = Color(0xFFC9F2EB),
    background = Navy900, onBackground = Color(0xFFE6EEEC), surface = Color(0xFF0E1413), onSurface = Color(0xFFE6EEEC),
    surfaceVariant = Color(0xFF1B2423), onSurfaceVariant = Color(0xFFA3B2AF),
    surfaceContainerLowest = Navy900, surfaceContainerLow = Color(0xFF0A0F0E), surfaceContainer = Color(0xFF141B1A),
    surfaceContainerHigh = Color(0xFF1B2423), surfaceContainerHighest = Color(0xFF243130),
    surfaceBright = Color(0xFF1B2423), surfaceDim = Navy900,
    outline = Color(0xFF2D3A38), outlineVariant = Color(0xFF222D2B),
    error = Color(0xFFFF8A8A), onError = Navy900, errorContainer = Color(0xFFDC2626).copy(alpha = .25f), onErrorContainer = Color(0xFFFCA5A5),
    inverseSurface = Color(0xFFE6EEEC), inverseOnSurface = Color(0xFF0E1413), inversePrimary = Blue500,
    scrim = Black, surfaceTint = Blue400
)

data class SchoolOSStatusColors(val success: Color, val onSuccess: Color, val warning: Color,
    val onWarning: Color, val error: Color, val onError: Color)
val LightStatus = SchoolOSStatusColors(Color(0xFFDCFCE7), Color(0xFF15803D), Color(0xFFFEF3C7), Color(0xFFB45309),
    Color(0xFFFEE2E2), Color(0xFFB91C1C))
val DarkStatus = SchoolOSStatusColors(Color(0xFF15803D).copy(alpha=.25f),Color(0xFF4ADE80),
    Color(0xFFB45309).copy(alpha=.25f),Color(0xFFFBBF24),Color(0xFFDC2626).copy(alpha=.25f),Color(0xFFF87171))
val LocalSchoolOSStatus = staticCompositionLocalOf { LightStatus }
