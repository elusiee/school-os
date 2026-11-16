package com.empuci.schoolmgt.core.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.os.Build

private var appContext: Context? = null

/** Call once from the activity. Applies the saved in-app mode so the system splash screen matches it. */
fun initAppNightMode(context: Context) {
    appContext = context.applicationContext
    applyPlatformNightMode(ThemePreferences().read())
}

internal actual fun applyPlatformNightMode(mode: ThemeMode) {
    // Per-app night mode exists from Android 12 (API 31). Before that the splash follows the system setting.
    if (Build.VERSION.SDK_INT < 31) return
    val manager = appContext?.getSystemService(UiModeManager::class.java) ?: return
    runCatching {
        manager.setApplicationNightMode(
            when (mode) {
                ThemeMode.Dark -> UiModeManager.MODE_NIGHT_YES
                ThemeMode.Light -> UiModeManager.MODE_NIGHT_NO
                ThemeMode.System -> UiModeManager.MODE_NIGHT_AUTO // no override: follow the device setting
            }
        )
    }
}
