package com.empuci.schoolmgt.core.ui.components

import androidx.compose.runtime.Composable

@Composable
expect fun rememberPhotoPicker(onPicked: (fileName: String, bytes: ByteArray) -> Unit): () -> Unit
