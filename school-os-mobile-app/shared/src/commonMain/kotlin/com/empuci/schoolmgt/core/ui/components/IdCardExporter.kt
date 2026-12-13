package com.empuci.schoolmgt.core.ui.components

import androidx.compose.runtime.Composable
import com.empuci.schoolmgt.feature.gate.data.StudentIdCardIssueDto

interface IdCardExporter {
    fun save(card: StudentIdCardIssueDto, photoBytes: ByteArray?, assetBytes: Map<String, ByteArray>): String
    fun print(card: StudentIdCardIssueDto, photoBytes: ByteArray?, assetBytes: Map<String, ByteArray>)
}

@Composable
expect fun rememberIdCardExporter(): IdCardExporter
