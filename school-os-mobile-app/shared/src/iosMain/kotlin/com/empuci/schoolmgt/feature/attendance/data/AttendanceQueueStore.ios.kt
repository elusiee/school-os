package com.empuci.schoolmgt.feature.attendance.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.Foundation.NSDate
import platform.Foundation.NSUserDefaults

actual fun nowAttendanceMillis(): Long =
    ((NSDate().timeIntervalSinceReferenceDate + 978_307_200.0) * 1000.0).toLong()

@Composable
actual fun rememberAttendanceQueueStore(): AttendanceQueueStore = remember { IosAttendanceStore() }

/** Durable and sandboxed; production iOS release requires Keychain-backed encryption. */
private class IosAttendanceStore : AttendanceQueueStore {
    private val prefs = NSUserDefaults.standardUserDefaults
    private val key = "schoolos_attendance_queue_v1"
    override suspend fun read(): String? = prefs.stringForKey(key)
    override suspend fun write(contents: String) {
        prefs.setObject(contents, forKey = key)
        if (!prefs.synchronize()) error("Could not persist attendance on this iOS device")
    }
}
