package com.empuci.schoolmgt.feature.attendance.data

import kotlin.test.Test
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class OfflineAttendanceQueueTest {
    private fun op(status: String = "PRESENT") = OfflineAttendanceOperation(
        attendanceOperationUuid(), "school|user|branch", "branch", "section", "student",
        "2026-10-17", status
    )

    @Test fun queueMergeReusesIdBeforeFirstUpload() {
        val a = op()
        val merged = mergePendingAttendance(listOf(a), op("LATE"))
        assertEquals(1, merged.size)
        assertEquals(a.operationId, merged.single().operationId)
        assertEquals("LATE", merged.single().status)
    }

    @Test fun cannotAlterUncertainRequestAfterAnAttempt() {
        assertFailsWith<IllegalStateException> {
            mergePendingAttendance(listOf(op().copy(attempts = 1)), op("ABSENT"))
        }
    }

    @Test fun postConfirmationEditUsesLatestVersionAndNewId() {
        val a = op().copy(state = "SYNCED", confirmedRevision = 7)
        val changed = mergePendingAttendance(listOf(a), op("ABSENT"))
        assertEquals(2, changed.size)
        assertEquals(7, changed.last().expectedRevision)
        assertNotEquals(a.operationId, changed.last().operationId)
    }

    @Test fun pendingQueueRoundTripsThroughDurableSnapshotSerialization() {
        val waiting = op("ABSENT").copy(state = "SYNCING", attempts = 1)
        val beforeRestart = OfflineAttendanceSnapshot(operations = listOf(waiting))
        val persisted = Json.encodeToString(beforeRestart)
        val loaded = Json.decodeFromString<OfflineAttendanceSnapshot>(persisted)
        assertEquals(waiting.operationId, loaded.operations.single().operationId)
        assertEquals(1, loaded.operations.single().attempts)
        assertEquals("SYNCING", loaded.operations.single().state)
    }

    @Test fun uuidIsRfc4122V4AndRetryIsBounded() {
        val id = attendanceOperationUuid()
        assertTrue(Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}").matches(id))
        assertEquals('4', id[14])
        assertEquals(180000L, retryDelayMs(200))
    }
}
