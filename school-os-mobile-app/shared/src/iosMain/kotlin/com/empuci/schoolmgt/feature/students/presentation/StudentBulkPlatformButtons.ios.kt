package com.empuci.schoolmgt.feature.students.presentation

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.empuci.schoolmgt.core.platform.IosDocumentPicker
import com.empuci.schoolmgt.feature.students.data.model.StudentBulkTemplate

@Composable
actual fun StudentBulkPlatformButtons(
    canChooseFile: Boolean,
    template: StudentBulkTemplate?,
    onFilePicked: (String, ByteArray) -> Unit,
    onFileError: (String) -> Unit,
    onTemplateSaved: () -> Unit
) {
    Row {
        Button(
            onClick = { IosDocumentPicker.pick(onFilePicked, onFileError) },
            enabled = canChooseFile
        ) { Text("Choose file") }
        if (template != null) {
            Text("Template export is available on Android; iOS file saving is pending.")
        }
    }
}
