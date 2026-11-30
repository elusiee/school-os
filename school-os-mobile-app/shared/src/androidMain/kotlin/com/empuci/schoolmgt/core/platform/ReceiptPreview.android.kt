package com.empuci.schoolmgt.core.platform

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp

@Composable
actual fun ReceiptPreview(bytes: ByteArray) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
        val isPdf = bytes.size >= 4 && String(bytes.copyOfRange(0, 4), Charsets.US_ASCII) == "%PDF"
        if (isPdf) {
            Text("PDF receipt (${bytes.size / 1024} KB). Use a PDF viewer to read this file.")
        } else {
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            if (bitmap != null) {
                Image(bitmap.asImageBitmap(), contentDescription = "Uploaded payment receipt",
                    modifier = Modifier.fillMaxWidth())
            } else {
                Text("This receipt format cannot be previewed on this device (${bytes.size} bytes).")
            }
        }
    }
}
