package com.empuci.schoolmgt.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

@Composable
expect fun rememberQrImageBitmap(payload: String, sizePx: Int = 512): ImageBitmap?
