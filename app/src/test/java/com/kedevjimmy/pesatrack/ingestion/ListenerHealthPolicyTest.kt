package com.kedevjimmy.pesatrack.ingestion

import org.junit.Assert.*
import org.junit.Test

class ListenerHealthPolicyTest {
    private val day = 86_400_000L
    private val hour = 3_600_000L
    private val minute = 60_000L
    private val now = 200L * day

    // --- catchUpSinceEpochMs -----------------------------------------------

    @Test fun freshInstallUsesTwoDayDefault() {
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = null,
            lastListenerDisconnectedAtEpochMs = null
        )
        assertEquals(now - ListenerHealthPolicy.FRESH_INSTALL_WINDOW_MS, since)
    }

    @Test fun normalShortOutageKeepsTheNarrowRollingWindow() {
        // A short, already-covered blip: catch-up succeeded after the disconnect.
        val lastSuccess = now - 10L * minute
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = lastSuccess,
            lastListenerDisconnectedAtEpochMs = now - 2L * hour
        )
        // 5-minute overlap behind the last success, same as the original behaviour.
        assertEquals(lastSuccess - 5L * minute, since)
    }

    @Test fun longOutageWidensPastTwoDays() {
        val disconnectedAt = now - 6L * day
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = now - 20L * day, // stale, from before the outage
            lastListenerDisconnectedAtEpochMs = disconnectedAt
        )
        assertEquals(disconnectedAt, since)
    }

    @Test fun outageBeyondTheCapIsBoundedNotUnlimited() {
        val disconnectedAt = now - 40L * day // far beyond MAX_LOOKBACK_MS (14 days)
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = null,
            lastListenerDisconnectedAtEpochMs = disconnectedAt
        )
        assertEquals(now - ListenerHealthPolicy.MAX_LOOKBACK_MS, since)
    }

    @Test fun clockGoingBackwardsIsIgnoredNotTrusted() {
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = now + hour,
            lastListenerDisconnectedAtEpochMs = now + day
        )
        assertEquals(now - ListenerHealthPolicy.FRESH_INSTALL_WINDOW_MS, since)
    }

    @Test fun noConsentHistoryIsStillSafeToCompute() {
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = 0L,
            lastListenerDisconnectedAtEpochMs = 0L
        )
        assertEquals(now - ListenerHealthPolicy.FRESH_INSTALL_WINDOW_MS, since)
        assertTrue(since in (now - ListenerHealthPolicy.MAX_LOOKBACK_MS)..now)
    }

    @Test fun successfulCatchUpAfterOutageNarrowsTheWindowBackDown() {
        // A catch-up has already run and succeeded at/after the disconnect: covered.
        val lastSuccess = now - hour
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = lastSuccess,
            lastListenerDisconnectedAtEpochMs = now - 6L * day
        )
        assertEquals(lastSuccess - 5L * minute, since)
    }

    // Regression test for a reviewer finding: reconnecting alone must not be treated
    // as recovery. Before the fix this incorrectly used the *connect* timestamp and
    // cleared the outage the moment the listener reconnected, even though no catch-up
    // had scanned the missed window yet.
    @Test fun reconnectBeforeAnyCatchUpDoesNotDropTheOutage() {
        val disconnectedAt = now - 6L * day
        // Listener reconnected 1 hour ago, but no catch-up has run since the outage
        // started (last success is stale, from well before the disconnect).
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = now - 20L * day,
            lastListenerDisconnectedAtEpochMs = disconnectedAt
        )
        assertEquals(
            "Reconnecting must not discard an outage that has not actually been scanned",
            disconnectedAt,
            since
        )

        // The outage is still "pending" for the warning check too (reconnecting alone
        // doesn't clear it) - it just doesn't cross the warning threshold at 6 days.
        assertEquals(
            ListenerHealthPolicy.GapWarning.NONE,
            ListenerHealthPolicy.gapWarning(
                now = now,
                lastCatchUpSuccessAtEpochMs = now - 20L * day,
                lastListenerDisconnectedAtEpochMs = disconnectedAt,
                hasSmsCatchUpAccess = true
            )
        )
    }

    // Regression test for a second reviewer finding: once a catch-up actually covers
    // the outage, later runs must advance past the old disconnect timestamp instead
    // of re-requesting the full outage range (and re-ingesting up to 14 days) forever.
    @Test fun coveredOutageStopsBeingRescannedOnLaterRuns() {
        val disconnectedAt = now - 6L * day
        val coveringSuccess = now - 10L * minute // a catch-up ran and covered past the outage
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = coveringSuccess,
            lastListenerDisconnectedAtEpochMs = disconnectedAt
        )
        assertEquals(coveringSuccess - 5L * minute, since)
    }

    // --- gapWarning ----------------------------------------------------------

    @Test fun noWarningWhenListenerHasNeverDisconnected() {
        assertEquals(
            ListenerHealthPolicy.GapWarning.NONE,
            ListenerHealthPolicy.gapWarning(
                now = now,
                lastCatchUpSuccessAtEpochMs = now - hour,
                lastListenerDisconnectedAtEpochMs = null,
                hasSmsCatchUpAccess = true
            )
        )
    }

    @Test fun noWarningForAShortOutageWithinTheLookback() {
        assertEquals(
            ListenerHealthPolicy.GapWarning.NONE,
            ListenerHealthPolicy.gapWarning(
                now = now,
                lastCatchUpSuccessAtEpochMs = now - 10L * day,
                lastListenerDisconnectedAtEpochMs = now - 3L * day,
                hasSmsCatchUpAccess = true
            )
        )
    }

    @Test fun warnsWhenOutageExceedsTheLookbackCap() {
        assertEquals(
            ListenerHealthPolicy.GapWarning.OUTAGE_BEYOND_LOOKBACK,
            ListenerHealthPolicy.gapWarning(
                now = now,
                lastCatchUpSuccessAtEpochMs = now - 40L * day,
                lastListenerDisconnectedAtEpochMs = now - 20L * day,
                hasSmsCatchUpAccess = true
            )
        )
    }

    @Test fun warnsDifferentlyWhenAccessIsMissingDuringAnOutage() {
        assertEquals(
            ListenerHealthPolicy.GapWarning.ACCESS_MISSING_DURING_OUTAGE,
            ListenerHealthPolicy.gapWarning(
                now = now,
                lastCatchUpSuccessAtEpochMs = now - 10L * day,
                lastListenerDisconnectedAtEpochMs = now - 3L * day,
                hasSmsCatchUpAccess = false
            )
        )
    }

    @Test fun noConsentHistoryMeansNoFalseWarning() {
        assertEquals(
            ListenerHealthPolicy.GapWarning.NONE,
            ListenerHealthPolicy.gapWarning(
                now = now,
                lastCatchUpSuccessAtEpochMs = null,
                lastListenerDisconnectedAtEpochMs = null,
                hasSmsCatchUpAccess = false
            )
        )
    }

    @Test fun warningClearsOnceACatchUpCoversTheOutage() {
        assertEquals(
            ListenerHealthPolicy.GapWarning.NONE,
            ListenerHealthPolicy.gapWarning(
                now = now,
                lastCatchUpSuccessAtEpochMs = now - 10L * minute,
                lastListenerDisconnectedAtEpochMs = now - 20L * day,
                hasSmsCatchUpAccess = true
            )
        )
    }
}
