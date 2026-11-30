package com.empuci.schoolmgt.core.platform

import androidx.compose.runtime.Composable

/** Displays an uploaded payment proof. PDFs fall back to a metadata view. */
@Composable
expect fun ReceiptPreview(bytes: ByteArray)
