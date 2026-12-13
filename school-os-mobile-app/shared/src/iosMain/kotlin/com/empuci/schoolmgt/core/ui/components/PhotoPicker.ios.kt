package com.empuci.schoolmgt.core.ui.components

import androidx.compose.runtime.Composable

@Composable
actual fun rememberPhotoPicker(onPicked: (fileName: String, bytes: ByteArray) -> Unit): () -> Unit = {}
