package com.empuci.schoolmgt.feature.attendance.data

import androidx.compose.runtime.Composable
import kotlinx.serialization.Serializable
import kotlin.random.Random

@Serializable
data class OfflineAttendanceOperation(
    val operationId: String,
    val ownerKey: String,
    val branchId: String,
    val classSectionId: String,
    val studentId: String,
    val date: String,
    val status: String,
    val subjectId: String? = null,
    val expectedRevision: Long? = null,
    val state: String = "SAVED_LOCALLY",
    val attempts: Int = 0,
    val nextRetryAt: Long = 0,
    val error: String? = null,
    val confirmedRecordId: String? = null,
    val confirmedRevision: Long? = null,
    val createdAt: Long = nowAttendanceMillis()
)

@Serializable
data class CachedAttendanceRoster(
    val ownerKey: String,
    val sectionId: String,
    val students: List<AttendanceStudentDto>
)

@Serializable
data class CachedAttendanceSections(
    val ownerKey: String,
    val sections: List<AttendanceSectionDto>
)

@Serializable
data class CachedAttendanceSubjects(
    val ownerKey: String, val sectionId: String,
    val subjects: List<AttendanceAssignedSubject>
)

@Serializable
data class OfflineAttendanceSnapshot(
    val operations: List<OfflineAttendanceOperation> = emptyList(),
    val rosters: List<CachedAttendanceRoster> = emptyList(),
    val sections: List<CachedAttendanceSections> = emptyList(),
    val subjects: List<CachedAttendanceSubjects> = emptyList()
)

interface AttendanceQueueStore {
    suspend fun read(): String?
    /** Implementations must complete an atomic durable write or throw. */
    suspend fun write(contents: String)
}

@Composable
expect fun rememberAttendanceQueueStore(): AttendanceQueueStore

expect fun nowAttendanceMillis(): Long

/** RFC 4122 v4 UUID generated before persistence; no new dependencies. */
fun attendanceOperationUuid(): String {
    val data = Random.Default.nextBytes(16)
    data[6] = ((data[6].toInt() and 0x0f) or 0x40).toByte()
    data[8] = ((data[8].toInt() and 0x3f) or 0x80).toByte()
    val hex = data.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
    return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20)}"
}

fun attendanceOwner(schoolSlug: String, userId: String, branchId: String): String =
    "$schoolSlug|$userId|$branchId"

/** Persistent local edits may coalesce only BEFORE the first upload attempt. */
fun mergePendingAttendance(
    old: List<OfflineAttendanceOperation>, new: OfflineAttendanceOperation
): List<OfflineAttendanceOperation> {
    val matching = old.lastOrNull {
        it.ownerKey == new.ownerKey && it.studentId == new.studentId &&
            it.classSectionId == new.classSectionId && it.date == new.date &&
            it.subjectId == new.subjectId
    }
    if (matching != null && matching.state == "SAVED_LOCALLY" && matching.attempts == 0)
        return old.map { if (it.operationId == matching.operationId) it.copy(status = new.status) else it }
    if (matching != null && matching.state != "SYNCED")
        throw IllegalStateException("A previous change for this student is awaiting confirmation. Retry or resolve it first.")
    return old + new.copy(expectedRevision = matching?.confirmedRevision)
}

fun retryDelayMs(attempts: Int): Long {
    val power = (attempts - 1).coerceIn(0, 6)
    return (4_000L * (1L shl power)).coerceAtMost(180_000L)
}
