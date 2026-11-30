@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package com.empuci.schoolmgt.feature.finance.presentation

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.interop.UIKitView
import platform.CoreGraphics.CGRectMake
import platform.Foundation.*
import platform.WebKit.*
import platform.darwin.NSObject

/** Reports navigation failures; the policy callback is intentionally omitted because its
 * generated enum constant name changed between Kotlin/Native releases. */
private class CheckoutNavigation(val failed: (String) -> Unit) : NSObject(), WKNavigationDelegateProtocol {
    override fun webView(webView: WKWebView, didFailProvisionalNavigation: WKNavigation?, withError: NSError) {
        if (withError.code != -999L) {
            failed("Checkout could not load. Check connectivity, then reopen checkout.")
        }
    }
}

private class CheckoutWindows : NSObject(), WKUIDelegateProtocol {
    override fun webView(webView: WKWebView, createWebViewWithConfiguration: WKWebViewConfiguration,
        forNavigationAction: WKNavigationAction, windowFeatures: WKWindowFeatures): WKWebView? {
        // Keep bank authentication popups in this checkout instead of launching Safari.
        if (forNavigationAction.targetFrame == null && forNavigationAction.request.URL?.scheme == "https") {
            webView.loadRequest(forNavigationAction.request)
        }
        return null
    }
}

@Composable
internal actual fun FinanceCheckoutView(url: String, modifier: Modifier, onError: (String) -> Unit) {
    val failed by rememberUpdatedState(onError)
    val delegate = remember(url) { CheckoutNavigation { failed(it) } }
    val windows = remember(url) { CheckoutWindows() }
    val web = remember(url) {
        require(isPaystackCheckout(url)) { "Unsupported checkout address" }
        WKWebView(CGRectMake(0.0, 0.0, 0.0, 0.0), WKWebViewConfiguration()).apply {
            navigationDelegate = delegate
            UIDelegate = windows
            allowsBackForwardNavigationGestures = true
            loadRequest(NSURLRequest(NSURL(string = url)))
        }
    }
    DisposableEffect(web) { onDispose { web.stopLoading(); web.navigationDelegate = null; web.UIDelegate = null } }
    UIKitView(factory = { web }, modifier = modifier)
}
