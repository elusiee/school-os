@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package com.empuci.schoolmgt.core.ui.theme

import platform.UIKit.UIApplication
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIWindow

/**
 * The iOS launch screen is chosen by the OS before app code runs, but once the app
 * is open we can apply the in-app mode to every window so system surfaces match.
 */
internal actual fun applyPlatformNightMode(mode: ThemeMode) {
    val styles = UIUserInterfaceStyle.values()
    val style = when (mode) {
        ThemeMode.Light -> styles.getOrElse(1) { styles[0] }
        ThemeMode.Dark -> styles.getOrElse(2) { styles[0] }
        ThemeMode.System -> styles[0]
    }
    UIApplication.sharedApplication.windows?.forEach { window ->
        (window as? UIWindow)?.overrideUserInterfaceStyle = style
    }
}
