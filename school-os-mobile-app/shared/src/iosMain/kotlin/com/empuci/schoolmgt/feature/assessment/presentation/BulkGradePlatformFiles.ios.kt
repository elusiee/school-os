package com.empuci.schoolmgt.feature.assessment.presentation

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.empuci.schoolmgt.core.platform.IosDocumentPicker
import com.empuci.schoolmgt.feature.assessment.data.GradingTemplate

@Composable
internal actual fun BulkGradePlatformFiles(
    enabled: Boolean,
    template: GradingTemplate?,
    onFilePicked: (String, ByteArray) -> Unit,
    onError: (String) -> Unit,
    onSaved: () -> Unit
) {
    Row {
        Button(
            onClick = { IosDocumentPicker.pick(onFilePicked, onError) },
            enabled = enabled
        ) { Text("Choose file") }
        if (template != null) {
            Text("Template export is available on Android; iOS file saving is pending.")
        }
    }
}
