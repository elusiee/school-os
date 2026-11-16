package com.empuci.schoolmgt.feature.attendance.data

import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

/** App-lifetime coordinator: writes BEFORE transmit; retains operation IDs across process death. */
class AttendanceSyncCoordinator(
    private val api: AttendanceApi,
    private val sessionManager: SessionManager
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val changeLock = Mutex()
    private val uploadLock = Mutex()
    private var store: AttendanceQueueStore? = null
    private var snapshot = OfflineAttendanceSnapshot()
    private val _operations = MutableStateFlow<List<OfflineAttendanceOperation>>(emptyList())
    val operations = _operations.asStateFlow()
    private val _storageError = MutableStateFlow<String?>(null)
    val storageError = _storageError.asStateFlow()

    suspend fun bind(storage: AttendanceQueueStore) = changeLock.withLock {
        if (store === storage) return@withLock
        val loaded = try {
            storage.read()?.let { json.decodeFromString<OfflineAttendanceSnapshot>(it) }
                ?: OfflineAttendanceSnapshot()
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            _storageError.value = "Cannot read your saved offline attendance. Do not enter new marks until storage is repaired: ${e.message}"
            return@withLock
        }
        snapshot = loaded.copy(operations = loaded.operations.map {
            if (it.state == "SYNCING") it.copy(state = "SAVED_LOCALLY", nextRetryAt = 0)
            else it
        })
        store = storage
        _storageError.value = null
        _operations.value = snapshot.operations
    }

    private suspend fun update(change: (OfflineAttendanceSnapshot) -> OfflineAttendanceSnapshot) = changeLock.withLock {
        val storage = store ?: error("Offline attendance storage is not ready. Reopen Attendance.")
        if (_storageError.value != null) error(_storageError.value!!)
        val newState = change(snapshot)
        // Do not report locally saved until the encrypted atomic write succeeds.
        storage.write(json.encodeToString(newState))
        snapshot = newState
        _operations.value = newState.operations
    }

    suspend fun saveBatch(
        owner: String, branchId: String, sectionId: String, date: String,
        marks: Map<String, String>, subjectId: String? = null
    ) {
        require(marks.isNotEmpty())
        update { old ->
            var items = old.operations
            for ((student, status) in marks) {
                val op = OfflineAttendanceOperation(
                    operationId = attendanceOperationUuid(), ownerKey = owner,
                    branchId = branchId, classSectionId = sectionId, studentId = student,
                    date = date, status = status, subjectId = subjectId
                )
                items = mergePendingAttendance(items, op)
            }
            old.copy(operations = items)
        }
    }

    suspend fun cacheSections(owner: String, sections: List<AttendanceSectionDto>) = update { old ->
        old.copy(sections = (old.sections.filterNot { it.ownerKey == owner } +
            CachedAttendanceSections(owner, sections)).takeLast(20))
    }

    suspend fun cacheRoster(owner: String, sectionId: String, students: List<AttendanceStudentDto>) = update { old ->
        old.copy(rosters = (old.rosters.filterNot { it.ownerKey == owner && it.sectionId == sectionId } +
            CachedAttendanceRoster(owner, sectionId, students)).takeLast(40))
    }

    suspend fun cacheSubjects(owner: String, sectionId: String, subjects: List<AttendanceAssignedSubject>) = update { old ->
        old.copy(subjects = (old.subjects.filterNot { it.ownerKey == owner && it.sectionId == sectionId } +
            CachedAttendanceSubjects(owner, sectionId, subjects)).takeLast(40))
    }

    suspend fun cachedSubjects(owner: String, sectionId: String): List<AttendanceAssignedSubject>? = changeLock.withLock {
        snapshot.subjects.lastOrNull { it.ownerKey == owner && it.sectionId == sectionId }?.subjects
    }

    suspend fun cachedSections(owner: String): List<AttendanceSectionDto>? = changeLock.withLock {
        snapshot.sections.lastOrNull { it.ownerKey == owner }?.sections
    }

    suspend fun cachedRoster(owner: String, sectionId: String): List<AttendanceStudentDto>? = changeLock.withLock {
        snapshot.rosters.lastOrNull { it.ownerKey == owner && it.sectionId == sectionId }?.students
    }

    /** One manual action schedules every unsynced operation in this user's campus.
     *  Does not change the stable operation ID, attendance payload or expected revision.
     *  Failed conflicts/permission errors may be rechecked but are never forced through.
     */
    suspend fun retryAll(owner: String) = update { current ->
        current.copy(operations = current.operations.map { op ->
            if (op.ownerKey == owner && op.state != "SYNCED" && op.state != "SYNCING")
                op.copy(state = "SAVED_LOCALLY", nextRetryAt = 0)
            else op
        })
    }

    /** Drain ready operations in bounded 30-item pages for large class rosters.
     *  Failed operations with future backoff are left for the periodic app-level worker.
     */
    suspend fun syncAvailable(owner: String) {
        repeat(100) {
            val readyBefore = _operations.value.count { op ->
                op.ownerKey == owner && op.state == "SAVED_LOCALLY" && op.nextRetryAt <= nowAttendanceMillis()
            }
            if (readyBefore == 0) return
            syncOnce()
            val readyAfter = _operations.value.count { op ->
                op.ownerKey == owner && op.state == "SAVED_LOCALLY" && op.nextRetryAt <= nowAttendanceMillis()
            }
            if (readyAfter >= readyBefore) return
        }
    }

    suspend fun discard(operationId: String) = update { current ->
        current.copy(operations = current.operations.filterNot { it.operationId == operationId })
    }

    suspend fun syncOnce() = uploadLock.withLock {
        if (_storageError.value != null || store == null) return@withLock
        val session = (sessionManager.state.value as? SessionState.SignedIn)?.session ?: return@withLock
        val branch = sessionManager.activeBranchId.value ?: return@withLock
        val owner = attendanceOwner(session.schoolSlug, session.user.id, branch)
        // Process a bounded batch; old confirmed entries are retained for display and revisions.
        val ready = _operations.value.filter {
            it.ownerKey == owner && it.state == "SAVED_LOCALLY" && it.nextRetryAt <= nowAttendanceMillis()
        }.take(30)
        for (op in ready) {
            try {
                update { state -> state.copy(operations = state.operations.map {
                    if (it.operationId == op.operationId) it.copy(state = "SYNCING", attempts = it.attempts + 1)
                    else it
                }) }
                val receipt = api.submitSync(AttendanceSyncRequest(
                    operationId = op.operationId, classSectionId = op.classSectionId,
                    studentProfileId = op.studentId, date = op.date, subjectId = op.subjectId,
                    status = op.status, expectedRevision = op.expectedRevision
                ))
                if (receipt.operationId != op.operationId || receipt.status != op.status ||
                    receipt.recordId.isBlank() || receipt.revision < 0 ||
                    receipt.outcome !in setOf("CREATED", "UPDATED", "REPLAYED"))
                    error("The server's synchronization receipt did not match this operation.")
                update { state -> state.copy(operations = state.operations.map {
                    if (it.operationId == op.operationId) it.copy(
                        state = "SYNCED", nextRetryAt = 0, error = null,
                        confirmedRecordId = receipt.recordId, confirmedRevision = receipt.revision
                    ) else it
                }) }
            } catch (e: CancellationException) {
                // A timed out/cancelled request may have committed: same ID will be replayed next time.
                runCatching { update { state -> state.copy(operations = state.operations.map {
                    if (it.operationId == op.operationId && it.state == "SYNCING")
                        it.copy(state = "SAVED_LOCALLY", nextRetryAt = 0)
                    else it
                }) } }
                throw e
            } catch (e: Exception) {
                val http = e as? SchoolApiHttpException
                val permanent = http?.statusCode in listOf(400, 403, 404, 409, 422)
                val backoff = retryDelayMs(op.attempts + 1)
                try {
                    update { state -> state.copy(operations = state.operations.map {
                        if (it.operationId == op.operationId) it.copy(
                            state = if (permanent) "FAILED" else "SAVED_LOCALLY",
                            error = if (permanent) "${e.message} Review this mark with a school administrator."
                                else "${e.message ?: "Network unavailable"}. Will retry automatically.",
                            nextRetryAt = if (permanent) 0 else nowAttendanceMillis() + backoff
                        ) else it
                    }) }
                } catch (_: Exception) { break }
            }
        }
    }
}
