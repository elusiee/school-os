package com.empuci.schoolmgt.core.platform

import androidx.compose.runtime.Composable

/** Platform file picker for a payment proof (PDF or image). */
@Composable
expect fun ReceiptPicker(enabled: Boolean, onPicked: (String, ByteArray) -> Unit, onError: (String) -> Unit)
