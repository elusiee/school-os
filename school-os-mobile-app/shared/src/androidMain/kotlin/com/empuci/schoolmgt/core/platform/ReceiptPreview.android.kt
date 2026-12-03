package com.empuci.schoolmgt.core.platform

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
actual fun ReceiptPreview(bytes: ByteArray) {
    val isPdf = bytes.size >= 4 && String(bytes.copyOfRange(0, 4), Charsets.US_ASCII) == "%PDF"
    if (isPdf) {
        PdfReceipt(bytes)
    } else {
        val bitmap = remember(bytes) {
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
            if (bitmap != null) {
                Image(bitmap.asImageBitmap(), contentDescription = "Uploaded payment receipt",
                    modifier = Modifier.fillMaxWidth())
            } else {
                Text("This receipt format cannot be previewed on this device (${bytes.size} bytes).")
            }
        }
    }
}

/** Renders PDF pages in-app with the platform PdfRenderer; no external app is opened. */
@Composable
private fun PdfReceipt(bytes: ByteArray) {
    val context = LocalContext.current
    var pages by remember(bytes) { mutableStateOf<List<androidx.compose.ui.graphics.ImageBitmap>>(emptyList()) }
    var error by remember(bytes) { mutableStateOf<String?>(null) }
    var loading by remember(bytes) { mutableStateOf(true) }

    LaunchedEffect(bytes) {
        withContext(Dispatchers.IO) {
            var fd: ParcelFileDescriptor? = null
            var renderer: PdfRenderer? = null
            val file = File(context.cacheDir, "schoolos-receipt-${System.currentTimeMillis()}.pdf")
            try {
                file.writeBytes(bytes)
                fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                renderer = PdfRenderer(fd)
                val rendered = (0 until renderer.pageCount).map { index ->
                    val page = renderer.openPage(index)
                    // Points -> pixels at 2x so text stays legible.
                    val width = (page.width * 2f).toInt().coerceIn(1, 4096)
                    val height = (page.height * 2f).toInt().coerceIn(1, 8192)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    page.close()
                    bitmap.asImageBitmap()
                }
                withContext(Dispatchers.Main) { pages = rendered }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { error = e.message ?: "Could not open this PDF" }
            } finally {
                try { renderer?.close() } catch (_: Exception) {}
                try { fd?.close() } catch (_: Exception) {}
                file.delete()
                withContext(Dispatchers.Main) { loading = false }
            }
        }
    }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
        if (loading) CircularProgressIndicator()
        error?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error) }
        pages.forEachIndexed { index, page ->
            Text("Page ${index + 1} of ${pages.size}",
                style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
            Image(BitmapPainter(page), contentDescription = "Receipt page ${index + 1}",
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp))
        }
    }
}
