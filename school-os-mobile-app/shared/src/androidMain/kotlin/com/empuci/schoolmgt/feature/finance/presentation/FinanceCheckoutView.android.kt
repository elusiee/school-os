package com.empuci.schoolmgt.feature.finance.presentation

import android.webkit.*
import android.net.http.SslError
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

@Composable
internal actual fun FinanceCheckoutView(url: String, modifier: Modifier, onError: (String) -> Unit) {
    val context = LocalContext.current
    val failed by rememberUpdatedState(onError)
    val web = remember(url) {
        require(isPaystackCheckout(url)) { "Unsupported checkout address" }
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (request.url.scheme == "https") return false
                    failed("This payment method requires an external app. Choose another method in checkout.")
                    return true
                }
                override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                    handler.cancel(); failed("The secure checkout connection could not be verified.")
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) failed("Checkout could not load. Check connectivity, then reopen checkout.")
                }
            }
            loadUrl(url)
        }
    }
    DisposableEffect(web) { onDispose { web.stopLoading(); web.destroy() } }
    AndroidView(factory = { web }, modifier = modifier)
}
