package com.empuci.schoolmgt.feature.assessment.presentation

import androidx.compose.runtime.Composable
import com.empuci.schoolmgt.feature.assessment.data.GradingTemplate

@Composable
internal expect fun SubjectExcelPlatformFiles(enabled: Boolean, template: GradingTemplate?,
    onFilePicked: (String, ByteArray) -> Unit, onError: (String) -> Unit)
