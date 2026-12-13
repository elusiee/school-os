package com.empuci.schoolmgt.core.ui.components

import androidx.compose.runtime.*
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.requestAccessForMediaType

@Composable
actual fun rememberCameraPermissionState(): CameraPermissionState {
    var granted by remember {
        mutableStateOf(AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo) == AVAuthorizationStatusAuthorized)
    }
    return remember(granted) {
        CameraPermissionState(
            granted = granted,
            request = {
                val status = AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)
                if (status == AVAuthorizationStatusNotDetermined) {
                    AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { ok ->
                        granted = ok
                    }
                } else {
                    granted = status == AVAuthorizationStatusAuthorized
                }
            }
        )
    }
}
