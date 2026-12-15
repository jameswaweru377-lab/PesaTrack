package com.kedevjimmy.pesatrack.ingestion

import org.junit.Assert.*
import org.junit.Test

class CaptureContinuityTest {
    private val day = 86_400_000L
    private val now = 100L * day

    @Test fun silentStopWithoutDisconnectRecoversPastTwoDays() {
        val last = now - 7 * day
        assertEquals(last - 300_000L, ListenerHealthPolicy.catchUpSinceEpochMs(now, last, now, null))
        assertEquals(now - 14 * day, ListenerHealthPolicy.catchUpSinceEpochMs(now, now - 30 * day, null, null))
        assertEquals(now - 2 * day, ListenerHealthPolicy.catchUpSinceEpochMs(now, null, now, null))
    }

    @Test fun futureAttemptDoesNotDisableScanningAfterClockRollback() {
        assertTrue(ListenerHealthPolicy.canAttempt(now, now + day))
        assertFalse(ListenerHealthPolicy.canAttempt(now, now - 59_999L))
        assertTrue(ListenerHealthPolicy.canAttempt(now, now - 60_000L))
    }

    @Test fun failedDeliveryCanRetryButSuccessfulUpdateIsSuppressed() {
        val deduper = RecentFinancialNotificationDeduper()
        var attempts = 0
        fun deliver(time: Long) = deduper.shouldProcess("key", "sample", "Bank", "invented", time) {
            attempts++
            if (attempts == 1) error("Synthetic failure")
        }
        assertTrue(runCatching { deliver(now) }.isFailure)
        assertTrue(deliver(now + 1))
        assertFalse(deliver(now + 2))
        assertEquals(2, attempts)
    }

    @Test fun incompleteApprovedBatchMustNotAdvanceTheCheckpoint() {
        val wanted = listOf(1L, 2L)
        assertFalse(completeApprovedBatch(wanted, setOf(1L)))
        assertFalse(completeApprovedBatch(wanted, setOf(2L, 3L)))
        assertTrue(completeApprovedBatch(wanted, setOf(2L, 1L)))
        assertTrue(completeApprovedBatch(emptyList(), emptySet()))
    }
}
