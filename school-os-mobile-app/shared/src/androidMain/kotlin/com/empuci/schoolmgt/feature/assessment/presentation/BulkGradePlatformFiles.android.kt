package com.empuci.schoolmgt.feature.assessment.presentation

import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.empuci.schoolmgt.feature.assessment.data.GradingTemplate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Composable
internal actual fun BulkGradePlatformFiles(
    enabled: Boolean,
    template: GradingTemplate?,
    onFilePicked: (String, ByteArray) -> Unit,
    onError: (String) -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onFilePicked)
    val failed by rememberUpdatedState(onError)
    val saved by rememberUpdatedState(onSaved)
    val currentTemplate by rememberUpdatedState(template)

    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) coroutineScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    var name = ""
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) name = c.getString(0).orEmpty()
                    }
                    val output = ByteArrayOutputStream()
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = stream.read(buffer)
                            if (count < 0) break
                            if (output.size() + count > 8 * 1024 * 1024) error("Maximum spreadsheet size is 8 MB")
                            output.write(buffer, 0, count)
                        }
                    } ?: error("Unable to open the spreadsheet")
                    name to output.toByteArray()
                }
                picked(result.first, result.second)
            } catch (e: Exception) {
                failed(e.message ?: "Cannot read the selected spreadsheet")
            }
        }
    }

    val saveFile = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        val data = currentTemplate
        if (uri != null && data != null) coroutineScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out -> out.write(data.bytes) }
                        ?: error("Unable to save the template")
                }
                saved()
            } catch (e: Exception) {
                failed(e.message ?: "Could not save the template")
            }
        }
    }

    if (template != null) SchoolOSOutlinedButton(onClick = { saveFile.launch(template.name) }, enabled = enabled, modifier = Modifier) { Text("Save Excel template to device") }
    SchoolOSOutlinedButton(onClick = {
        openFile.launch(arrayOf(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-excel", "application/octet-stream"
        ))
    }, enabled = enabled, modifier = Modifier) { Text("Choose completed spreadsheet") }
}
