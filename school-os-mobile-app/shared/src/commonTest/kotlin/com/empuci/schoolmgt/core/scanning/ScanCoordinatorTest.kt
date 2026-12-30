package com.empuci.schoolmgt.core.scanning

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking

class ScanCoordinatorTest {
    @Test
    fun enterAndTabSuffixesFrameRapidDistinctScans() {
        val enter = ScanCoordinator(suffix = ScanSuffix.ENTER)
        val enterEvents = enter.feedText("STUDENT-A\r\nSTUDENT-B\n", ScanInputSource.USB_HID, 10)
        assertEquals(
            listOf("STUDENT-A", "STUDENT-B"),
            enterEvents.filterIsInstance<ScanEvent.Accepted>().map { it.result.payload },
        )

        val tab = ScanCoordinator(suffix = ScanSuffix.TAB)
        val tabEvents = tab.feedText("STUDENT-C\tSTUDENT-D\t", ScanInputSource.BLUETOOTH_HID, 20)
        assertEquals(
            listOf("STUDENT-C", "STUDENT-D"),
            tabEvents.filterIsInstance<ScanEvent.Accepted>().map { it.result.payload },
        )
    }

    @Test
    fun noSuffixCompletesAfterIdle() {
        val coordinator = ScanCoordinator(suffix = ScanSuffix.NONE, idleTimeoutMs = 100)
        assertTrue(coordinator.feedText("STUDENT-A", ScanInputSource.USB_HID, 100).isEmpty())
        assertNull(coordinator.expire(199))
        val accepted = assertIs<ScanEvent.Accepted>(coordinator.expire(200))
        assertEquals("STUDENT-A", accepted.result.payload)
    }

    @Test
    fun malformedTailsRequireExplicitRearm() {
        val enter = ScanCoordinator(suffix = ScanSuffix.ENTER)
        assertEquals(
            listOf(ScanError.INVALID_CHARACTER),
            enter.feedText("BAD\tGATE:TAIL\n", ScanInputSource.USB_HID, 10)
                .filterIsInstance<ScanEvent.Rejected>().map { it.reason },
        )
        assertTrue(enter.requiresRearm)
        assertTrue(enter.feedText("LATE-TAIL\n", ScanInputSource.USB_HID, 10).isEmpty())
        assertTrue(enter.rearm())
        assertEquals(
            listOf("STUDENT-B"),
            enter.feedText("STUDENT-B\n", ScanInputSource.USB_HID, 11)
                .filterIsInstance<ScanEvent.Accepted>().map { it.result.payload },
        )

        val tab = ScanCoordinator(suffix = ScanSuffix.TAB)
        assertEquals(
            listOf(ScanError.INVALID_CHARACTER),
            tab.feedText("BAD\nGATE:TAIL\t", ScanInputSource.BLUETOOTH_HID, 20)
                .filterIsInstance<ScanEvent.Rejected>().map { it.reason },
        )
        assertTrue(tab.requiresRearm)
        assertTrue(tab.feedText("LATE-TAIL\t", ScanInputSource.BLUETOOTH_HID, 20).isEmpty())
        assertTrue(tab.rearm())
        assertEquals(
            listOf("STUDENT-C"),
            tab.feedText("STUDENT-C\t", ScanInputSource.BLUETOOTH_HID, 21)
                .filterIsInstance<ScanEvent.Accepted>().map { it.result.payload },
        )
    }

    @Test
    fun controlCharacterAndOverlongFramesAreQuarantinedUntilRearm() {
        val invalid = ScanCoordinator()
        assertEquals(
            listOf(ScanError.INVALID_CHARACTER),
            invalid.feedText("BAD\u0000TAIL\nSTUDENT-A\n", ScanInputSource.USB_HID, 1)
                .filterIsInstance<ScanEvent.Rejected>().map { it.reason },
        )
        assertTrue(invalid.requiresRearm)
        assertTrue(invalid.feedText("STUDENT-B\n", ScanInputSource.USB_HID, 2).isEmpty())
        assertTrue(invalid.rearm())
        assertEquals(
            listOf("STUDENT-C"),
            invalid.feedText("STUDENT-C\n", ScanInputSource.USB_HID, 3)
                .filterIsInstance<ScanEvent.Accepted>().map { it.result.payload },
        )

        val oversized = ScanCoordinator(maximumPayloadLength = 4)
        assertEquals(
            listOf(ScanError.TOO_LONG),
            oversized.feedText("TOO-LONG\nSTUDENT-D\n", ScanInputSource.USB_HID, 4)
                .filterIsInstance<ScanEvent.Rejected>().map { it.reason },
        )
        assertTrue(oversized.requiresRearm)
        assertTrue(oversized.rearm())
        assertEquals(
            listOf("OK"),
            oversized.feedText("OK\n", ScanInputSource.USB_HID, 5)
                .filterIsInstance<ScanEvent.Accepted>().map { it.result.payload },
        )
    }

    @Test
    fun noSuffixMalformedInputRequiresExplicitRearm() {
        val coordinator = ScanCoordinator(suffix = ScanSuffix.NONE, idleTimeoutMs = 50)
        assertEquals(
            listOf(ScanError.INVALID_CHARACTER),
            coordinator.feedText("BAD\nGATE:TAIL", ScanInputSource.USB_HID, 0)
                .filterIsInstance<ScanEvent.Rejected>().map { it.reason },
        )
        assertTrue(coordinator.requiresRearm)
        assertTrue(coordinator.feedText("LATE-TAIL", ScanInputSource.USB_HID, 1).isEmpty())
        assertNull(coordinator.expire(100))

        assertTrue(coordinator.rearm())
        coordinator.feedText("STUDENT-A", ScanInputSource.USB_HID, 101)
        val accepted = assertIs<ScanEvent.Accepted>(coordinator.expire(151))
        assertEquals("STUDENT-A", accepted.result.payload)
    }

    @Test
    fun suffixTimeoutRequiresExplicitRearmAndIgnoresDelayedContinuation() {
        val coordinator = ScanCoordinator(suffix = ScanSuffix.ENTER, idleTimeoutMs = 50)
        coordinator.feedText("PARTIAL", ScanInputSource.USB_HID, 0)
        assertEquals(ScanError.INCOMPLETE, assertIs<ScanEvent.Rejected>(coordinator.expire(50)).reason)
        assertTrue(coordinator.requiresRearm)
        assertTrue(coordinator.feedText("TAIL\nGATE:TAIL\n", ScanInputSource.USB_HID, 60).isEmpty())
        assertNull(coordinator.expire(200))

        assertTrue(coordinator.rearm())
        assertEquals(
            listOf("STUDENT-A"),
            coordinator.feedText("STUDENT-A\n", ScanInputSource.USB_HID, 201)
                .filterIsInstance<ScanEvent.Accepted>().map { it.result.payload },
        )
    }

    @Test
    fun rejectsMalformedAndOversizedPayloadsAndRedactsDiagnostics() {
        val coordinator = ScanCoordinator(maximumPayloadLength = 8)
        assertEquals(
            ScanError.EMPTY,
            assertIs<ScanEvent.Rejected>(coordinator.offerPayload("   ", ScanInputSource.CAMERA, 1)).reason,
        )
        assertEquals(
            ScanError.TOO_LONG,
            assertIs<ScanEvent.Rejected>(
                coordinator.offerPayload("TOO-LONG-IDENTIFIER", ScanInputSource.CAMERA, 2),
            ).reason,
        )
        assertEquals(
            ScanError.INVALID_CHARACTER,
            assertIs<ScanEvent.Rejected>(coordinator.offerPayload("BAD\u0000ID", ScanInputSource.CAMERA, 3)).reason,
        )

        val accepted = assertIs<ScanEvent.Accepted>(
            coordinator.offerPayload("CARD-1", ScanInputSource.CAMERA, 4),
        )
        assertEquals("CARD-1", accepted.result.payload)
        assertFalse(accepted.result.toString().contains("CARD-1"))
    }

    @Test
    fun rejectsOversizedFeedChunksBeforeProcessingAndRequiresRearm() {
        val coordinator = ScanCoordinator(maximumInputLength = 12)
        assertEquals(
            listOf(ScanError.TOO_LONG),
            coordinator.feedText("${"A".repeat(13)}\nSTUDENT-B\n", ScanInputSource.USB_HID, 1)
                .filterIsInstance<ScanEvent.Rejected>().map { it.reason },
        )
        assertTrue(coordinator.requiresRearm)
        assertTrue(coordinator.feedText("STUDENT-C\n", ScanInputSource.USB_HID, 2).isEmpty())
        coordinator.reset()
        assertEquals(
            listOf("STUDENT-D"),
            coordinator.feedText("STUDENT-D\n", ScanInputSource.USB_HID, 3)
                .filterIsInstance<ScanEvent.Accepted>().map { it.result.payload },
        )
    }

    @Test
    fun boundsFeedEventsAndQuarantinesUnprocessedTail() {
        val coordinator = ScanCoordinator(maximumEventsPerFeed = 3)
        val events = coordinator.feedText("A\nB\nC\nD\n", ScanInputSource.USB_HID, 1)
        assertEquals(3, events.size)
        assertEquals(2, events.filterIsInstance<ScanEvent.Accepted>().size)
        assertEquals(1, events.filterIsInstance<ScanEvent.Backpressure>().size)
        assertTrue(coordinator.requiresRearm)
        assertTrue(coordinator.feedText("TAIL\n", ScanInputSource.USB_HID, 2).isEmpty())
        assertTrue(coordinator.rearm())
        assertEquals(
            listOf("NEXT"),
            coordinator.feedText("NEXT\n", ScanInputSource.USB_HID, 3)
                .filterIsInstance<ScanEvent.Accepted>().map { it.result.payload },
        )
    }

    @Test
    fun boundsInflightSubmissionsAndReturnsBackpressureForDistinctScans() {
        val coordinator = ScanCoordinator(
            maximumInFlightSubmissions = 2,
            maximumTrackedSubmissions = 3,
        )
        val first = assertIs<ScanEvent.Accepted>(
            coordinator.offerPayload("STUDENT-A", ScanInputSource.CAMERA, 0),
        )
        coordinator.offerPayload("STUDENT-B", ScanInputSource.CAMERA, 0)
        assertIs<ScanEvent.Backpressure>(coordinator.offerPayload("STUDENT-C", ScanInputSource.CAMERA, 1))
        assertIs<ScanEvent.Duplicate>(coordinator.offerPayload("STUDENT-A", ScanInputSource.USB_HID, 1))
        assertTrue(coordinator.fail(first.submissionId))
        assertIs<ScanEvent.Accepted>(coordinator.offerPayload("STUDENT-C", ScanInputSource.CAMERA, 2))
    }

    @Test
    fun preservesExactDuplicateSuppressionWhenTrackingCapacityIsFull() {
        val coordinator = ScanCoordinator(
            duplicateWindowMs = 100,
            maximumInFlightSubmissions = 2,
            maximumTrackedSubmissions = 2,
        )
        val first = assertIs<ScanEvent.Accepted>(
            coordinator.offerPayload("STUDENT-A", ScanInputSource.CAMERA, 0),
        )
        val second = assertIs<ScanEvent.Accepted>(
            coordinator.offerPayload("STUDENT-B", ScanInputSource.CAMERA, 0),
        )
        assertTrue(coordinator.complete(first.submissionId, 1))
        assertTrue(coordinator.complete(second.submissionId, 1))
        assertIs<ScanEvent.Duplicate>(coordinator.offerPayload("STUDENT-A", ScanInputSource.CAMERA, 2))
        assertIs<ScanEvent.Backpressure>(coordinator.offerPayload("STUDENT-C", ScanInputSource.CAMERA, 2))
        assertIs<ScanEvent.Accepted>(coordinator.offerPayload("STUDENT-C", ScanInputSource.CAMERA, 101))
    }

    @Test
    fun failedSubmissionCanRetryAndResetInvalidatesOldCompletions() {
        val coordinator = ScanCoordinator()
        val failed = assertIs<ScanEvent.Accepted>(
            coordinator.offerPayload("STUDENT-A", ScanInputSource.CAMERA, 1),
        )
        assertTrue(coordinator.fail(failed.submissionId))
        assertIs<ScanEvent.Accepted>(coordinator.offerPayload("STUDENT-A", ScanInputSource.CAMERA, 2))

        val stale = assertIs<ScanEvent.Accepted>(
            coordinator.offerPayload("STUDENT-B", ScanInputSource.CAMERA, 3),
        )
        coordinator.reset()
        assertNull(coordinator.error)
        assertIs<ScanEvent.Accepted>(coordinator.offerPayload("STUDENT-A", ScanInputSource.CAMERA, 4))
        assertFalse(coordinator.complete(stale.submissionId, 5))
    }

    @Test
    fun sourceChangeRequiresDeliberateRearmAndDisposalIsPermanent() {
        val coordinator = ScanCoordinator()
        assertTrue(coordinator.feedText("PART", ScanInputSource.USB_HID, 1).isEmpty())
        assertEquals(
            listOf(ScanError.SOURCE_CHANGED),
            coordinator.feedText("NEXT\n", ScanInputSource.BLUETOOTH_HID, 2)
                .filterIsInstance<ScanEvent.Rejected>().map { it.reason },
        )
        assertTrue(coordinator.feedText("LATE\n", ScanInputSource.BLUETOOTH_HID, 3).isEmpty())
        assertTrue(coordinator.rearm())
        assertIs<ScanEvent.Accepted>(
            coordinator.feedText("READY\n", ScanInputSource.BLUETOOTH_HID, 4).single(),
        )

        val active = assertIs<ScanEvent.Accepted>(
            coordinator.offerPayload("IN-FLIGHT", ScanInputSource.CAMERA, 5),
        )
        coordinator.dispose()
        assertFalse(coordinator.complete(active.submissionId, 6))
        assertFalse(coordinator.rearm())
        assertEquals(
            ScanError.DISPOSED,
            assertIs<ScanEvent.Rejected>(
                coordinator.feedText("AFTER\n", ScanInputSource.CAMERA, 7).single(),
            ).reason,
        )
    }

    @Test
    fun cancellationQuarantinesPartialFrameUntilRearmed() {
        val coordinator = ScanCoordinator()
        coordinator.feedText("PART", ScanInputSource.USB_HID, 1)
        assertEquals(ScanError.INCOMPLETE, assertIs<ScanEvent.Rejected>(coordinator.cancelPartial()).reason)
        assertTrue(coordinator.requiresRearm)
        assertTrue(coordinator.rearm())
        assertIs<ScanEvent.Accepted>(
            coordinator.feedText("READY\n", ScanInputSource.USB_HID, 2).single(),
        )
    }

    @Test
    fun concurrentAccessFailsFastInsteadOfRacingMutableState() = runBlocking {
        val coordinator = ScanCoordinator()
        val start = CompletableDeferred<Unit>()
        val results = (0 until 8).map { index ->
            async(Dispatchers.Default) {
                start.await()
                runCatching {
                    coordinator.feedText("X".repeat(1_000), ScanInputSource.UNKNOWN, index.toLong())
                }
            }
        }
        start.complete(Unit)

        assertTrue(results.awaitAll().all {
            it.isSuccess || it.exceptionOrNull() is IllegalStateException
        })
        coordinator.reset()
        assertFalse(coordinator.isBuffering)
    }
}
