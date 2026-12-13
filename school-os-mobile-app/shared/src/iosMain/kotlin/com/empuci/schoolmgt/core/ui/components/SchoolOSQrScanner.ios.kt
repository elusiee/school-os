package com.empuci.schoolmgt.core.ui.components

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.interop.UIKitView
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import platform.AVFoundation.*
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSNotificationCenter
import platform.QuartzCore.CALayer
import platform.QuartzCore.CATransaction
import platform.UIKit.UIView
import platform.darwin.NSObject
import platform.darwin.dispatch_get_main_queue

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
@Composable
actual fun SchoolOSQrScanner(
    modifier: Modifier,
    active: Boolean,
    onDetected: (String) -> Unit,
) {
    val currentActive by rememberUpdatedState(active)
    val currentOnDetected by rememberUpdatedState(onDetected)
    val lastValue = remember { mutableStateOf<String?>(null) }

    val delegate = remember {
        object : NSObject(), AVCaptureMetadataOutputObjectsDelegateProtocol {
            override fun captureOutput(
                output: AVCaptureOutput,
                didOutputMetadataObjects: List<*>,
                fromConnection: AVCaptureConnection,
            ) {
                if (!currentActive) return
                val value = didOutputMetadataObjects
                    .filterIsInstance<AVMetadataMachineReadableCodeObject>()
                    .firstOrNull { it.type == AVMetadataObjectTypeQRCode }
                    ?.stringValue
                    ?.takeIf { it.isNotBlank() } ?: return
                if (value == lastValue.value) return
                lastValue.value = value
                dispatch_async_main { currentOnDetected(value) }
            }
        }
    }

    val session = remember {
        AVCaptureSession().apply {
            val device = AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo) ?: return@apply
            val input = AVCaptureDeviceInput.deviceInputWithDevice(device, null) ?: return@apply
            if (canAddInput(input)) addInput(input)
            val output = AVCaptureMetadataOutput()
            if (canAddOutput(output)) {
                addOutput(output)
                output.setMetadataObjectsDelegate(delegate, dispatch_get_main_queue())
                if (output.availableMetadataObjectTypes.contains(AVMetadataObjectTypeQRCode)) {
                    output.metadataObjectTypes = listOf(AVMetadataObjectTypeQRCode)
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { if (session.running) session.stopRunning() }
    }

    UIKitView(
        modifier = modifier,
        factory = {
            val container = object : UIView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)) {
                override fun layoutSubviews() {
                    super.layoutSubviews()
                    (layer.sublayers()?.firstOrNull() as? AVCaptureVideoPreviewLayer)?.setFrame(bounds)
                }
            }
            val preview = AVCaptureVideoPreviewLayer(session = session).apply {
                videoGravity = AVLayerVideoGravityResizeAspectFill
                frame = container.bounds
            }
            container.layer.addSublayer(preview)
            if (!session.running) session.startRunning()
            container
        },
        update = { view ->
            val preview = view.layer.sublayers()?.firstOrNull() as? AVCaptureVideoPreviewLayer
            preview?.setFrame(view.bounds)
            if (active && !session.running) session.startRunning()
        }
    )
}

private fun dispatch_async_main(block: () -> Unit) {
    platform.darwin.dispatch_async(dispatch_get_main_queue(), block)
}
