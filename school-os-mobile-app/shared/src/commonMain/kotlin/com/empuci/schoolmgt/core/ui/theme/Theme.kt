package com.empuci.schoolmgt.core.ui.theme

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.material3.Surface
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.empuci.schoolmgt.feature.settings.*
import org.koin.compose.koinInject
import kotlinx.coroutines.launch

@Composable
fun SchoolMgtTheme(content: @Composable () -> Unit) {
    val preferences = remember { ThemePreferences() }
    val controller = remember { ThemeController(preferences.read(), preferences::write) }
    val store=koinInject<SchoolSettingsStore>()
    val profile by store.profile.collectAsState()
    val error by store.error.collectAsState()
    val scope=rememberCoroutineScope()
    // Keep the theme in sync with the website: re-read the school's branding when the app returns to the
    // foreground and every few minutes while it stays open.
    val signedInSchool by rememberUpdatedState(profile?.id)
    val lifecycleOwner=androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner,store) {
        val observer=androidx.lifecycle.LifecycleEventObserver { _,event ->
            if(event==androidx.lifecycle.Lifecycle.Event.ON_RESUME&&signedInSchool!=null)scope.launch{runCatching{store.refresh()}}
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(profile?.id) {
        if(profile!=null)while(true){kotlinx.coroutines.delay(120_000);runCatching{store.refresh()}}
    }
    CompositionLocalProvider(LocalSchoolProfile provides profile,LocalSchoolSettingsError provides error,LocalReloadSchoolSettings provides {scope.launch{runCatching{store.refresh()}}}) {
        SchoolOSTheme(controller.mode, controller, content)
    }
}

/** Mode can be supplied to previews without changing the saved preference. */
@Composable
fun SchoolOSTheme(mode: ThemeMode, controller: ThemeController? = null, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.System -> isSystemInDarkTheme(); ThemeMode.Dark -> true; ThemeMode.Light -> false }
    val fallback = remember(mode) { ThemeController(mode) {} }
    CompositionLocalProvider(LocalThemeController provides (controller ?: fallback),
        LocalSchoolOSStatus provides if (dark) DarkStatus else LightStatus) {
        // Signed in: every colour comes from the school's branding settings (the same ones the website uses).
        // Before sign-in there is no school yet, so the neutral SchoolOS palette is used.
        val config=LocalSchoolProfile.current?.branding
        val scheme=remember(config,dark){if(config==null)null else schoolOSColorScheme(schoolBrandInputs(config),dark)}
            ?:if(dark)SchoolOSDarkColors else SchoolOSLightColors
        MaterialTheme(colorScheme = scheme, typography = SchoolOSTypography, shapes = SchoolOSShapes) {
            SchoolOSSystemBars(dark, mode == ThemeMode.System, MaterialTheme.colorScheme.background)
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground) {
                ProvideTextStyle(SchoolOSTypography.bodyMedium, content = content)
            }
        }
    }
}

@Composable
internal expect fun SchoolOSSystemBars(dark: Boolean, followSystem: Boolean, background: Color)
