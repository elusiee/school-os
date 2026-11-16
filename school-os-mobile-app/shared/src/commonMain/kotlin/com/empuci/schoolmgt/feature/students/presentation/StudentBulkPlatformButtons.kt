package com.empuci.schoolmgt.feature.students.presentation

import androidx.compose.runtime.Composable
import com.empuci.schoolmgt.feature.students.data.model.StudentBulkTemplate

/** Platform file UI: Android document picker and save dialog; iOS placeholder for now. */
@Composable
expect fun StudentBulkPlatformButtons(
    canChooseFile: Boolean,
    template: StudentBulkTemplate?,
    onFilePicked: (String, ByteArray) -> Unit,
    onFileError: (String) -> Unit,
    onTemplateSaved: () -> Unit
)
