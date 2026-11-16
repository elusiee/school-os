package com.empuci.schoolmgt.feature.students.presentation

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.empuci.schoolmgt.feature.students.data.model.StudentBulkTemplate

@Composable
actual fun StudentBulkPlatformButtons(
    canChooseFile: Boolean,
    template: StudentBulkTemplate?,
    onFilePicked: (String, ByteArray) -> Unit,
    onFileError: (String) -> Unit,
    onTemplateSaved: () -> Unit
) {
    Text("File import/export is available on Android in this phase. iOS document picking will follow.")
}
