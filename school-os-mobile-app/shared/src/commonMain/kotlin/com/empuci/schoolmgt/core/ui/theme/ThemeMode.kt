package com.empuci.schoolmgt.core.ui.theme

import androidx.compose.runtime.*
import com.russhwolf.settings.Settings

// Presentation preference only; uses the same local Settings mechanism as the existing app.
enum class ThemeMode { System, Light, Dark }
class ThemePreferences(private val settings: Settings = Settings()) {
    private val key = "schoolos.ui.theme-mode"
    fun read(): ThemeMode = ThemeMode.entries.firstOrNull { it.name == settings.getStringOrNull(key) } ?: ThemeMode.System
    fun write(mode: ThemeMode) { settings.putString(key, mode.name); applyPlatformNightMode(mode) }
}
/** Tells the operating system which mode the app uses so its launch screen matches the in-app choice. */
internal expect fun applyPlatformNightMode(mode: ThemeMode)

class ThemeController(initial: ThemeMode, private val persist: (ThemeMode) -> Unit) {
    var mode by mutableStateOf(initial)
        private set
    fun select(value: ThemeMode) { persist(value); mode = value }
}
val LocalThemeController = staticCompositionLocalOf<ThemeController> { error("SchoolMgtTheme is required") }
