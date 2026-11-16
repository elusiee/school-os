package com.empuci.schoolmgt.feature.auth.presentation

import android.net.http.SslError
import android.webkit.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

@Composable internal actual fun RecaptchaV3Host(challenge: CaptchaChallenge, modifier: Modifier, onResult: (Result<String>) -> Unit) {
 val context = LocalContext.current
 val callback by rememberUpdatedState(onResult)
 val web = remember(challenge.id) {
  WebView(context).apply {
   settings.javaScriptEnabled = true
   settings.domStorageEnabled = true
   settings.allowFileAccess = false
   settings.allowContentAccess = false
   settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
   webViewClient = object: WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
     val url = request?.url?.toString().orEmpty()
     if (request?.isForMainFrame == true) {
      captchaResult(url, challenge)?.let { callback(it); return true }
      return url != captchaOrigin() && url != "about:blank"
     }
     return request?.url?.scheme != "https"
    }
    override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
     handler?.cancel(); callback(Result.failure(IllegalStateException("Security verification could not establish a secure connection.")))
    }
    override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
     if (request?.isForMainFrame == true) callback(Result.failure(IllegalStateException("Security verification could not load. Check your connection.")))
    }
   }
   loadDataWithBaseURL(captchaOrigin(), captchaHtml(challenge), "text/html", "UTF-8", null)
  }
 }
 DisposableEffect(web) { onDispose { web.stopLoading(); web.destroy() } }
 AndroidView(factory = { web }, modifier = modifier)
}
