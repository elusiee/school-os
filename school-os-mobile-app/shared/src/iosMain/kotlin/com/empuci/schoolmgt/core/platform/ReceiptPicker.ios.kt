package com.empuci.schoolmgt.core.platform

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

@Composable
actual fun ReceiptPicker(enabled: Boolean, onPicked: (String, ByteArray) -> Unit, onError: (String) -> Unit) {
    Button(onClick = { IosDocumentPicker.pick(onPicked, onError) }, enabled = enabled) {
        Text("Choose receipt")
    }
}
