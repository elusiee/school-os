package com.empuci.schoolmgt.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Real camera QR scanner preview.
 *
 * Platform actuals use the device camera (Android: CameraX + ML Kit, iOS: AVFoundation).
 * [active] controls whether frames are analysed; use it to pause after a detection.
 * [onDetected] is called on the main thread with the raw decoded QR payload.
 */
@Composable
expect fun SchoolOSQrScanner(
    modifier: Modifier = Modifier,
    active: Boolean = true,
    onDetected: (String) -> Unit,
)
