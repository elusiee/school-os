package com.empuci.schoolmgt.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.empuci.schoolmgt.feature.gate.data.StudentIdCardIssueDto

@Composable
actual fun rememberIdCardExporter(): IdCardExporter = remember {
    object : IdCardExporter {
        override fun save(card: StudentIdCardIssueDto, photoBytes: ByteArray?, assetBytes: Map<String, ByteArray>): String =
            "Download is not available on this platform yet."
        override fun print(card: StudentIdCardIssueDto, photoBytes: ByteArray?, assetBytes: Map<String, ByteArray>) {}
    }
}
