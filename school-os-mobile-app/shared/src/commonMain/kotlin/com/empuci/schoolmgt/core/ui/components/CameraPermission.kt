package com.empuci.schoolmgt.core.ui.components

import androidx.compose.runtime.Composable

class CameraPermissionState(
    val granted: Boolean,
    val request: () -> Unit,
)

@Composable
expect fun rememberCameraPermissionState(): CameraPermissionState
