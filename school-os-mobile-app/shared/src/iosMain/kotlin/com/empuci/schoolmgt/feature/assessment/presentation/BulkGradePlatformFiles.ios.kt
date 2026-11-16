package com.empuci.schoolmgt.feature.assessment.presentation

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.empuci.schoolmgt.feature.assessment.data.GradingTemplate

@Composable
internal actual fun BulkGradePlatformFiles(
    enabled: Boolean,
    template: GradingTemplate?,
    onFilePicked: (String, ByteArray) -> Unit,
    onError: (String) -> Unit,
    onSaved: () -> Unit
) {
    Text("Excel document picking and saving is supported on Android for now. iOS support is pending.")
}
