package com.empuci.schoolmgt.feature.students.presentation

import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.empuci.schoolmgt.feature.students.data.model.StudentBulkTemplate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Composable
actual fun StudentBulkPlatformButtons(
    canChooseFile: Boolean,
    template: StudentBulkTemplate?,
    onFilePicked: (String, ByteArray) -> Unit,
    onFileError: (String) -> Unit,
    onTemplateSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentPick by rememberUpdatedState(onFilePicked)
    val currentError by rememberUpdatedState(onFileError)
    val currentSaved by rememberUpdatedState(onTemplateSaved)
    val latestTemplate by rememberUpdatedState(template)

    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val pair = withContext(Dispatchers.IO) {
                    var fileName = ""
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) fileName = cursor.getString(0).orEmpty()
                    }
                    val data = ByteArrayOutputStream()
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            if (data.size() + n > 8 * 1024 * 1024) error("File exceeds 8 MB limit")
                            data.write(buffer, 0, n)
                        }
                    } ?: error("Unable to open selected file")
                    fileName to data.toByteArray()
                }
                currentPick(pair.first, pair.second)
            } catch (e: Exception) {
                currentError(e.message ?: "Could not read file")
            }
        }
    }

    val savePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val content = latestTemplate
        if (uri != null && content != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(content.bytes) }
                        ?: error("Cannot save template")
                }
                currentSaved()
            } catch (e: Exception) { currentError(e.message ?: "Failed to save template") }
        }
    }
    if (template != null) {
        SchoolOSOutlinedButton(onClick = { savePicker.launch(template.fileName) }, modifier = Modifier, enabled = canChooseFile) { Text("Save template to device") }
    }
    SchoolOSOutlinedButton(onClick = { importPicker.launch(arrayOf("*/*")) }, modifier = Modifier, enabled = canChooseFile) { Text("Choose completed Excel / CSV file") }
}
