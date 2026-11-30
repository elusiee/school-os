@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package com.empuci.schoolmgt

import androidx.compose.ui.window.ComposeUIViewController
import com.empuci.schoolmgt.core.network.SchoolApiConfig
import com.empuci.schoolmgt.core.security.IosSessionStore
import com.empuci.schoolmgt.di.initKoin
import platform.Foundation.NSBundle

/** iOS host: configure the API origin, start Koin with the iOS session store, then render the app. */
fun MainViewController() = ComposeUIViewController {
    val configured = NSBundle.mainBundle.objectForInfoDictionaryKey("API_BASE_URL") as? String
    if (!configured.isNullOrBlank()) SchoolApiConfig.configure(configured)
    initKoin(IosSessionStore())
    App()
}
