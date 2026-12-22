package com.empuci.schoolmgt.feature.attendance.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.Foundation.NSDate
import platform.Foundation.NSUserDefaults

import com.empuci.schoolmgt.core.security.IosKeychainStore

actual fun nowAttendanceMillis(): Long =
    ((NSDate().timeIntervalSinceReferenceDate + 978_307_200.0) * 1000.0).toLong()

@Composable
actual fun rememberAttendanceQueueStore(): AttendanceQueueStore = remember { IosAttendanceStore() }

/** Backed by iOS Keychain (device-only, encrypted at rest). Migrates legacy NSUserDefaults once. */
private class IosAttendanceStore : AttendanceQueueStore {
    private val prefs = NSUserDefaults.standardUserDefaults
    private val key = "schoolos_attendance_queue_v1"
    override suspend fun read(): String? =
        IosKeychainStore.read(key) ?: prefs.stringForKey(key)?.also { legacy ->
            if (IosKeychainStore.write(key, legacy)) {
                prefs.removeObjectForKey(key)
                prefs.synchronize()
            }
        }
    override suspend fun write(contents: String) {
        if (!IosKeychainStore.write(key, contents)) {
            error("Could not securely persist attendance on this iOS device")
        }
        prefs.removeObjectForKey(key)
    }
}
