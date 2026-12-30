package com.empuci.schoolmgt.core.scanning

import kotlinx.coroutines.sync.Mutex

/** Adapter-supplied diagnostic metadata, never proof of hardware or authorization. */
enum class ScanInputSource {
    CAMERA,
    USB_HID,
    BLUETOOTH_HID,
    UNKNOWN,
}

enum class ScanSuffix {
    ENTER,
    TAB,
    NONE,
}

enum class ScanError {
    EMPTY,
    TOO_LONG,
    INVALID_CHARACTER,
    INCOMPLETE,
    SOURCE_CHANGED,
    BACKPRESSURE,
    DISPOSED,
}

class ScanResult(
    val payload: String,
    val source: ScanInputSource,
    val capturedAtMs: Long,
) {
    override fun toString(): String =
        "ScanResult(source=$source, capturedAtMs=$capturedAtMs, payload=<redacted>)"
}

sealed class ScanEvent {
    class Accepted(val submissionId: Long, val result: ScanResult) : ScanEvent()
    object Duplicate : ScanEvent()
    class Rejected(val reason: ScanError) : ScanEvent()
    object Backpressure : ScanEvent()
}

/**
 * Synchronous, thread-confined scan state. Calls must be serialized on one
 * dispatcher; concurrent or reentrant calls fail before mutating state.
 * The mutex detects violations but does not schedule callers. Any asynchronous
 * validation or cancellation started by a consumer remains consumer-owned.
 */
class ScanCoordinator(
    val suffix: ScanSuffix = ScanSuffix.ENTER,
    val idleTimeoutMs: Long = DEFAULT_IDLE_TIMEOUT_MS,
    private val duplicateWindowMs: Long = DEFAULT_DUPLICATE_WINDOW_MS,
    private val maximumPayloadLength: Int = DEFAULT_MAXIMUM_PAYLOAD_LENGTH,
    private val maximumInputLength: Int = DEFAULT_MAXIMUM_INPUT_LENGTH,
    private val maximumEventsPerFeed: Int = DEFAULT_MAXIMUM_EVENTS_PER_FEED,
    private val maximumInFlightSubmissions: Int = DEFAULT_MAXIMUM_IN_FLIGHT_SUBMISSIONS,
    private val maximumTrackedSubmissions: Int = DEFAULT_MAXIMUM_TRACKED_SUBMISSIONS,
) {
    private val accessMutex = Mutex()
    private val buffer = StringBuilder()
    private var bufferSource: ScanInputSource? = null
    private var lastInputAtMs: Long? = null
    private var rearmRequired = false
    private var nextSubmissionId = 1L
    private val inFlight = mutableMapOf<Long, String>()
    private val inFlightPayloads = mutableSetOf<String>()
    private val recentlyCompleted = mutableMapOf<String, Long>()
    private var disposed = false
    private var currentError: ScanError? = null

    val error: ScanError?
        get() = withSerialAccess { currentError }

    val isBuffering: Boolean
        get() = withSerialAccess { buffer.isNotEmpty() }

    val requiresRearm: Boolean
        get() = withSerialAccess { rearmRequired }

    init {
        require(idleTimeoutMs > 0) { "idleTimeoutMs must be positive" }
        require(duplicateWindowMs >= 0) { "duplicateWindowMs must not be negative" }
        require(maximumPayloadLength > 0) { "maximumPayloadLength must be positive" }
        require(maximumInputLength > 0) { "maximumInputLength must be positive" }
        require(maximumEventsPerFeed >= 2) { "maximumEventsPerFeed must be at least 2" }
        require(maximumInFlightSubmissions > 0) { "maximumInFlightSubmissions must be positive" }
        require(maximumTrackedSubmissions >= maximumInFlightSubmissions) {
            "maximumTrackedSubmissions must be at least maximumInFlightSubmissions"
        }
    }

    /**
     * Accept text explicitly supplied by an input adapter. This does not
     * attach listeners, infer hardware, or validate student identity.
     */
    fun feedText(text: String, source: ScanInputSource, nowMs: Long): List<ScanEvent> =
        withSerialAccess { feedTextLocked(text, source, nowMs) }

    /**
     * Camera adapters can submit a complete decoded payload without passing
     * through keyboard suffix framing.
     */
    fun offerPayload(payload: String, source: ScanInputSource, capturedAtMs: Long): ScanEvent =
        withSerialAccess { offerPayloadLocked(payload, source, capturedAtMs) }

    /**
     * No-suffix input completes after idle timeout. In suffix mode, an
     * incomplete timeout requires an explicit rearm; delayed tails are ignored.
     */
    fun expire(nowMs: Long): ScanEvent? = withSerialAccess {
        if (disposed || rearmRequired) return@withSerialAccess null
        pruneCompleted(nowMs)
        val lastInput = lastInputAtMs ?: return@withSerialAccess null
        if (nowMs - lastInput < idleTimeoutMs) return@withSerialAccess null

        if (buffer.isEmpty()) return@withSerialAccess null

        val payload = buffer.toString()
        val source = bufferSource ?: ScanInputSource.UNKNOWN
        clearBuffer()
        if (suffix != ScanSuffix.NONE) {
            rearmRequired = true
            return@withSerialAccess reject(ScanError.INCOMPLETE)
        }
        offerPayloadLocked(payload, source, nowMs)
    }

    /** Clear and quarantine a partial frame after focus loss or user cancellation. */
    fun cancelPartial(): ScanEvent? = withSerialAccess {
        if (disposed) return@withSerialAccess reject(ScanError.DISPOSED)
        if (buffer.isEmpty()) return@withSerialAccess null
        requireRearm()
        reject(ScanError.INCOMPLETE)
    }

    /** Release a successfully processed scan while retaining exact duplicate protection. */
    fun complete(submissionId: Long, completedAtMs: Long): Boolean = withSerialAccess {
        val payload = release(submissionId) ?: return@withSerialAccess false
        if (duplicateWindowMs > 0) {
            pruneCompleted(completedAtMs)
            recentlyCompleted[payload] = completedAtMs + duplicateWindowMs
        }
        true
    }

    /** Release a failed operation without suppressing a safe retry. */
    fun fail(submissionId: Long): Boolean = withSerialAccess { release(submissionId) != null }

    fun clearError() = withSerialAccess { currentError = null }

    /** Deliberately re-arm framing without restoring invalidated submission IDs. */
    fun rearm(): Boolean = withSerialAccess {
        if (disposed) return@withSerialAccess false
        resetFrame()
        rearmRequired = false
        currentError = null
        true
    }

    /** Reset the active workflow; old in-flight completions become invalid. */
    fun reset() = withSerialAccess {
        if (disposed) return@withSerialAccess
        resetFrame()
        rearmRequired = false
        inFlight.clear()
        inFlightPayloads.clear()
        recentlyCompleted.clear()
        currentError = null
    }

    /** Dispose clears all transient scan data and permanently disables this coordinator. */
    fun dispose() = withSerialAccess {
        if (disposed) return@withSerialAccess
        resetFrame()
        rearmRequired = true
        inFlight.clear()
        inFlightPayloads.clear()
        recentlyCompleted.clear()
        currentError = null
        disposed = true
    }

    private fun feedTextLocked(text: String, source: ScanInputSource, nowMs: Long): List<ScanEvent> {
        if (disposed) return listOf(reject(ScanError.DISPOSED))
        if (text.length > maximumInputLength) {
            requireRearm()
            return listOf(reject(ScanError.TOO_LONG))
        }
        if (rearmRequired) return emptyList()

        val events = mutableListOf<ScanEvent>()
        if (buffer.isNotEmpty() && bufferSource != source) {
            requireRearm()
            appendFeedEvent(events) { reject(ScanError.SOURCE_CHANGED) }
            return events
        }

        for (character in text) {
            if (isSuffix(character)) {
                if (buffer.isEmpty()) continue
                if (!hasFeedEventCapacity(events)) break
                val payload = buffer.toString()
                clearBuffer()
                appendFeedEvent(events) { offerPayloadLocked(payload, source, nowMs) }
                if (rearmRequired) break
                continue
            }

            if (isFrameBoundary(character)) {
                if (buffer.isNotEmpty()) {
                    requireRearm()
                    if (!appendFeedEvent(events) { reject(ScanError.INVALID_CHARACTER) }) break
                    break
                }
                continue
            }

            if (isControlCharacter(character)) {
                requireRearm()
                if (!appendFeedEvent(events) { reject(ScanError.INVALID_CHARACTER) }) break
                break
            }

            if (bufferSource == null) bufferSource = source
            buffer.append(character)
            lastInputAtMs = nowMs
            if (buffer.length > maximumPayloadLength) {
                requireRearm()
                if (!appendFeedEvent(events) { reject(ScanError.TOO_LONG) }) break
                break
            }
        }
        return events
    }

    private fun offerPayloadLocked(
        payload: String,
        source: ScanInputSource,
        capturedAtMs: Long,
    ): ScanEvent {
        if (disposed) return reject(ScanError.DISPOSED)
        if (payload.length > maximumPayloadLength) return reject(ScanError.TOO_LONG)
        if (payload.isBlank()) return reject(ScanError.EMPTY)
        if (payload.any(::isControlCharacter)) return reject(ScanError.INVALID_CHARACTER)

        pruneCompleted(capturedAtMs)
        if (payload in inFlightPayloads || payload in recentlyCompleted) return ScanEvent.Duplicate
        if (inFlight.size >= maximumInFlightSubmissions
            || inFlight.size + recentlyCompleted.size >= maximumTrackedSubmissions) {
            currentError = ScanError.BACKPRESSURE
            return ScanEvent.Backpressure
        }

        currentError = null
        val submissionId = nextSubmissionId++
        inFlight[submissionId] = payload
        inFlightPayloads += payload
        return ScanEvent.Accepted(
            submissionId = submissionId,
            result = ScanResult(payload, source, capturedAtMs),
        )
    }

    private fun <T> withSerialAccess(block: () -> T): T {
        check(accessMutex.tryLock()) { "ScanCoordinator calls must be serialized on one dispatcher" }
        try {
            return block()
        } finally {
            accessMutex.unlock()
        }
    }

    private fun release(submissionId: Long): String? {
        val payload = inFlight.remove(submissionId) ?: return null
        inFlightPayloads.remove(payload)
        return payload
    }

    private fun pruneCompleted(nowMs: Long) {
        recentlyCompleted.entries.removeAll { it.value <= nowMs }
    }

    private fun clearBuffer() {
        buffer.clear()
        bufferSource = null
        lastInputAtMs = null
    }

    private fun resetFrame() {
        clearBuffer()
    }

    private fun requireRearm() {
        resetFrame()
        rearmRequired = true
    }

    private fun reject(reason: ScanError): ScanEvent.Rejected {
        currentError = reason
        return ScanEvent.Rejected(reason)
    }

    private fun hasFeedEventCapacity(events: MutableList<ScanEvent>): Boolean {
        if (events.size < maximumEventsPerFeed - 1) return true
        events += ScanEvent.Backpressure
        currentError = ScanError.BACKPRESSURE
        requireRearm()
        return false
    }

    private fun appendFeedEvent(events: MutableList<ScanEvent>, createEvent: () -> ScanEvent): Boolean {
        if (!hasFeedEventCapacity(events)) return false
        events += createEvent()
        return true
    }

    private fun isSuffix(character: Char): Boolean = when (suffix) {
        ScanSuffix.ENTER -> character == '\r' || character == '\n'
        ScanSuffix.TAB -> character == '\t'
        ScanSuffix.NONE -> false
    }

    private fun isFrameBoundary(character: Char): Boolean =
        character == '\r' || character == '\n' || character == '\t'

    private fun isControlCharacter(character: Char): Boolean =
        character.code < 0x20 || character.code == 0x7f

    private companion object {
        const val DEFAULT_IDLE_TIMEOUT_MS = 750L
        const val DEFAULT_DUPLICATE_WINDOW_MS = 750L
        const val DEFAULT_MAXIMUM_PAYLOAD_LENGTH = 2048
        const val DEFAULT_MAXIMUM_INPUT_LENGTH = 8192
        const val DEFAULT_MAXIMUM_EVENTS_PER_FEED = 32
        const val DEFAULT_MAXIMUM_IN_FLIGHT_SUBMISSIONS = 16
        const val DEFAULT_MAXIMUM_TRACKED_SUBMISSIONS = 128
    }
}
