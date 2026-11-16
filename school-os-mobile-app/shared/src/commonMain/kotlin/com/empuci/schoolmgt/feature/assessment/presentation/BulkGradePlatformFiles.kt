package com.empuci.schoolmgt.feature.assessment.presentation

import androidx.compose.runtime.Composable
import com.empuci.schoolmgt.feature.assessment.data.GradingTemplate

/** Platform-specific document picker/saver; Android operational, iOS stub documented. */
@Composable
internal expect fun BulkGradePlatformFiles(
    enabled: Boolean,
    template: GradingTemplate?,
    onFilePicked: (String, ByteArray) -> Unit,
    onError: (String) -> Unit,
    onSaved: () -> Unit
)
