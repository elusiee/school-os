@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package com.empuci.schoolmgt.feature.reportcards

import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.interop.UIKitView
import kotlinx.cinterop.*
import platform.CoreGraphics.*
import platform.Foundation.*
import platform.UIKit.*
import platform.WebKit.*
import platform.darwin.NSObject

private class ReportNavigation(val completed: () -> Unit) : NSObject(), WKNavigationDelegateProtocol {
    override fun webView(webView: WKWebView, didFinishNavigation: WKNavigation?) { completed() }
}
private class ReportA4Renderer : UIPrintPageRenderer() {
    override fun paperRect(): CValue<CGRect> = CGRectMake(0.0, 0.0, 595.28, 841.89)
    override fun printableRect(): CValue<CGRect> = CGRectMake(34.0, 34.0, 527.28, 773.89)
}
private fun reportPresenter(): UIViewController? {
    var view = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (view?.presentedViewController != null) view = view.presentedViewController
    return view
}

@Composable
internal actual fun ReportCardPdfDocument(html: String, fileName: String, exportEnabled: Boolean, modifier: Modifier,
    onError: (String) -> Unit) {
    var ready by remember(html) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val delegate = remember(html) { ReportNavigation { ready = true } }
    val web = remember(html) {
        val config = WKWebViewConfiguration()
        config.preferences.javaScriptEnabled = false
        WKWebView(CGRectMake(0.0, 0.0, 595.28, 841.89), config).apply {
            navigationDelegate = delegate
            loadHTMLString(html, null)
        }
    }
    DisposableEffect(web) { onDispose { web.stopLoading(); web.navigationDelegate = null } }
    Column(modifier) {
        Text("Save the PDF to Files or share it using the native share sheet.",
            modifier = Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall)
        SchoolOSButton(enabled = ready && !busy && exportEnabled, modifier = Modifier.padding(12.dp), onClick = {
            busy = true
            try {
                val presenter = reportPresenter() ?: error("Cannot open the PDF share sheet.")
                val renderer = ReportA4Renderer()
                renderer.addPrintFormatter(web.viewPrintFormatter(), startingAtPageAtIndex = 0)
                val data = NSMutableData()
                UIGraphicsBeginPDFContextToData(data, CGRectMake(0.0, 0.0, 595.28, 841.89), null)
                try {
                    val count = renderer.numberOfPages
                    check(count > 0) { "No printable report pages were produced." }
                    renderer.prepareForDrawingPages(NSMakeRange(0u, count.toULong()))
                    for (page in 0 until count) {
                        UIGraphicsBeginPDFPage()
                        renderer.drawPageAtIndex(page, CGRectMake(0.0, 0.0, 595.28, 841.89))
                    }
                } finally { UIGraphicsEndPDFContext() }
                val folder = NSTemporaryDirectory() + "report-card-" + NSUUID().UUIDString
                check(NSFileManager.defaultManager.createDirectoryAtPath(folder, true, null, null)) { "Cannot create PDF folder." }
                val path = folder + "/" + fileName
                check(data.writeToFile(path, true)) { "Cannot save the report PDF." }
                val share = UIActivityViewController(listOf(NSURL.fileURLWithPath(path)), null)
                share.popoverPresentationController?.let {
                    it.sourceView = presenter.view
                    it.sourceRect = presenter.view.bounds
                }
                share.completionWithItemsHandler = { _, _, _, _ -> NSFileManager.defaultManager.removeItemAtPath(folder, null) }
                presenter.presentViewController(share, true, null)
            } catch (e: Exception) { onError(e.message ?: "Could not create report PDF.") }
            finally { busy = false }
        }) { Text(if (ready) "Download / share PDF" else "Preparing preview…") }
        UIKitView(factory = { web }, modifier = Modifier.fillMaxWidth().weight(1f))
    }
}
