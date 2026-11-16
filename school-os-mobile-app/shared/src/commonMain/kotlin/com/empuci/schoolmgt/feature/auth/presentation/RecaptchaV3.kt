package com.empuci.schoolmgt.feature.auth.presentation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.ktor.http.Url

// Register this origin's domain in the Google console for the returned v3 site key.
object RecaptchaV3Config { val origin: String get() = com.empuci.schoolmgt.core.network.SchoolApiConfig.BASE_URL }

internal fun captchaOrigin(): String {
 val origin = Url(RecaptchaV3Config.origin)
 require(origin.protocol.name in listOf("http", "https") && origin.host.isNotBlank())
 return "${origin.protocol.name}://${origin.host}:${origin.port}/"
}
@Composable internal expect fun RecaptchaV3Host(challenge: CaptchaChallenge, modifier: Modifier, onResult: (Result<String>) -> Unit)
