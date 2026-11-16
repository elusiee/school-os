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
internal actual fun SubjectExcelPlatformFiles(
    enabled: Boolean,
    template: GradingTemplate?,
    onFilePicked: (String, ByteArray) -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onFilePicked)
    val failed by rememberUpdatedState(onError)
    val currentTemplate by rememberUpdatedState(template)

    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) coroutineScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    var name = ""
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) name = c.getString(0).orEmpty()
                    }
                    require(name.endsWith(".xlsx", true)) { "Choose an .xlsx file. Older .xls files are not supported." }
                    val output = ByteArrayOutputStream()
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = stream.read(buffer)
                            if (count < 0) break
                            if (output.size() + count > 10 * 1024 * 1024) error("That file is too large. Maximum size is 10 MB.")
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
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                    putExtra(android.content.Intent.EXTRA_STREAM, uri)
                    clipData = android.content.ClipData.newRawUri("Subject grading template", uri)
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                try {
                    context.startActivity(android.content.Intent.createChooser(send, "Open subject template").apply {
                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                } catch (_: android.content.ActivityNotFoundException) {
                    failed("Template saved. Install a spreadsheet app to open it.")
                }
            } catch (e: Exception) {
                failed(e.message ?: "Could not save the template")
            }
        }
    }

    if (template != null) SchoolOSOutlinedButton(onClick = { saveFile.launch(template.name) }, enabled = enabled, modifier = Modifier) { Text("Save and share subject template") }
    SchoolOSOutlinedButton(onClick = {
        openFile.launch(arrayOf(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/octet-stream"
        ))
    }, enabled = enabled, modifier = Modifier) { Text("Choose completed spreadsheet") }
}
