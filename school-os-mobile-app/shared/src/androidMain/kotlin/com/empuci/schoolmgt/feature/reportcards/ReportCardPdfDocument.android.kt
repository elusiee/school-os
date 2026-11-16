package com.empuci.schoolmgt.feature.reportcards

import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp

@Composable
internal actual fun ReportCardPdfDocument(html: String, fileName: String, exportEnabled: Boolean, modifier: Modifier,
    onError: (String) -> Unit) {
    val context = LocalContext.current
    val failed by rememberUpdatedState(onError)
    var ready by remember(html) { mutableStateOf(false) }
    val web = remember(html) {
        WebView(context).apply {
            settings.javaScriptEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.defaultTextEncodingName = "UTF-8"
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) { ready = true }
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true
            }
            loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
        }
    }
    // Keep the WebView alive until the native print dialog finishes using its adapter.
    // Dispose the screen only after closing that dialog.
    DisposableEffect(web) { onDispose { web.stopLoading(); web.destroy() } }
    Column(modifier) {
        Text("Choose Save as PDF in the system print window, then select where to save.",
            modifier = Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall)
        SchoolOSButton(enabled = ready && exportEnabled, modifier = Modifier.padding(12.dp), onClick = {
            try {
                val manager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
                manager.print(fileName.removeSuffix(".pdf"), web.createPrintDocumentAdapter(fileName),
                    PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                        .setColorMode(PrintAttributes.COLOR_MODE_COLOR).build())
            } catch (e: Exception) { failed(e.message ?: "Could not open PDF saving.") }
        }) { Text(if (ready) "Download / print PDF" else "Preparing preview…") }
        AndroidView(factory = { web }, modifier = Modifier.fillMaxWidth().weight(1f))
    }
}
