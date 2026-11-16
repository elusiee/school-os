package com.empuci.schoolmgt.feature.reportcards

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal expect fun ReportCardPdfDocument(html: String, fileName: String, exportEnabled: Boolean, modifier: Modifier,
    onError: (String) -> Unit)
