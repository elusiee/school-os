package com.empuci.schoolmgt.core.platform

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope
import java.io.ByteArrayOutputStream

@Composable
actual fun ReceiptPicker(enabled: Boolean, onPicked: (String, ByteArray) -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    val failed by rememberUpdatedState(onError)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    var name = ""
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) name = c.getString(0).orEmpty()
                    }
                    val out = ByteArrayOutputStream()
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            if (out.size() + n > 5 * 1024 * 1024) error("Receipt must be 5 MB or smaller")
                            out.write(buffer, 0, n)
                        }
                    } ?: error("Unable to open selected receipt")
                    name.ifBlank { "receipt.pdf" } to out.toByteArray()
                }
                picked(result.first, result.second)
            } catch (e: Exception) {
                failed(e.message ?: "Could not read receipt")
            }
        }
    }
    Button(onClick = {
        launcher.launch(arrayOf("application/pdf", "image/png", "image/jpeg", "image/webp"))
    }, enabled = enabled) { Text("Choose receipt") }
}
