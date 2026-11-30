@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package com.empuci.schoolmgt.feature.auth.presentation

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.interop.UIKitView
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSError
import platform.Foundation.NSURL
import platform.WebKit.*
import platform.darwin.NSObject

/**
 * The generated name of the WKNavigationActionPolicy constants changed between
 * Kotlin/Native releases. Use the enum's ordinal values: 0 = allow, 1 = cancel.
 */
private val ALLOW_NAVIGATION: WKNavigationActionPolicy get() = WKNavigationActionPolicy.values()[0]
private val CANCEL_NAVIGATION: WKNavigationActionPolicy get() = WKNavigationActionPolicy.values()[1]

private class CaptchaNavigation(val challenge: CaptchaChallenge, val result: (Result<String>) -> Unit) :
    NSObject(), WKNavigationDelegateProtocol {

    override fun webView(
        webView: WKWebView,
        decidePolicyForNavigationAction: WKNavigationAction,
        decisionHandler: (WKNavigationActionPolicy) -> Unit
    ) {
        val url = decidePolicyForNavigationAction.request.URL
        val value = url?.absoluteString.orEmpty()
        val callback = captchaResult(value, challenge)
        if (callback != null) {
            if (decidePolicyForNavigationAction.sourceFrame.mainFrame) result(callback)
            decisionHandler(CANCEL_NAVIGATION)
            return
        }
        val allowed = value == "about:blank" || value == captchaOrigin() || url?.scheme == "https"
        decisionHandler(if (allowed) ALLOW_NAVIGATION else CANCEL_NAVIGATION)
    }

    override fun webView(webView: WKWebView, didFailProvisionalNavigation: WKNavigation?, withError: NSError) {
        result(Result.failure(IllegalStateException("Security verification could not load. Check your connection.")))
    }
}

@Composable
internal actual fun RecaptchaV3Host(challenge: CaptchaChallenge, modifier: Modifier, onResult: (Result<String>) -> Unit) {
    val callback by rememberUpdatedState(onResult)
    val delegate = remember(challenge.id) { CaptchaNavigation(challenge) { callback(it) } }
    val web = remember(challenge.id) {
        WKWebView(CGRectMake(0.0, 0.0, 1.0, 1.0), WKWebViewConfiguration()).apply {
            navigationDelegate = delegate
            loadHTMLString(captchaHtml(challenge), NSURL(string = captchaOrigin()))
        }
    }
    DisposableEffect(web) { onDispose { web.stopLoading(); web.navigationDelegate = null } }
    UIKitView(factory = { web }, modifier = modifier)
}
