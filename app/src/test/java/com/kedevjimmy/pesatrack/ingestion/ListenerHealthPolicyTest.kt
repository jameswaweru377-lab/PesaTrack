package com.kedevjimmy.pesatrack.ingestion

import org.junit.Assert.*
import org.junit.Test

class ListenerHealthPolicyTest {
    private val day = 86_400_000L
    private val hour = 3_600_000L
    private val now = 200L * day

    // --- catchUpSinceEpochMs -----------------------------------------------

    @Test fun freshInstallUsesTwoDayDefault() {
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = null,
            lastListenerConnectedAtEpochMs = null,
            lastListenerDisconnectedAtEpochMs = null
        )
        assertEquals(now - ListenerHealthPolicy.FRESH_INSTALL_WINDOW_MS, since)
    }

    @Test fun normalShortOutageKeepsTheNarrowRollingWindow() {
        // Listener currently connected (healthy), last catch-up succeeded 10 minutes ago.
        val lastSuccess = now - 10L * 60_000L
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = lastSuccess,
            lastListenerConnectedAtEpochMs = now - hour,
            lastListenerDisconnectedAtEpochMs = now - 2L * hour
        )
        // 5-minute overlap behind the last success, same as the original behaviour.
        assertEquals(lastSuccess - 5L * 60_000L, since)
    }

    @Test fun longOutageWidensPastTwoDays() {
        val disconnectedAt = now - 6L * day
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = now - 20L * day, // stale, from before the outage
            lastListenerConnectedAtEpochMs = now - 20L * day,
            lastListenerDisconnectedAtEpochMs = disconnectedAt
        )
        assertEquals(disconnectedAt, since)
    }

    @Test fun outageBeyondTheCapIsBoundedNotUnlimited() {
        val disconnectedAt = now - 40L * day // far beyond MAX_LOOKBACK_MS (14 days)
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = null,
            lastListenerConnectedAtEpochMs = null,
            lastListenerDisconnectedAtEpochMs = disconnectedAt
        )
        assertEquals(now - ListenerHealthPolicy.MAX_LOOKBACK_MS, since)
    }

    @Test fun clockGoingBackwardsIsIgnoredNotTrusted() {
        // "Last connected" timestamp is somehow in the future relative to `now`.
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = now + hour,
            lastListenerConnectedAtEpochMs = now + day,
            lastListenerDisconnectedAtEpochMs = null
        )
        assertEquals(now - ListenerHealthPolicy.FRESH_INSTALL_WINDOW_MS, since)
    }

    @Test fun noConsentMeansNoHistoryIsStillSafeToCompute() {
        // The caller (RecentSmsCatchUp.schedule) is responsible for not invoking this
        // at all without consent; the pure function itself just must not crash or
        // return something outside [floor, now] when given all-null/zero inputs.
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = 0L,
            lastListenerConnectedAtEpochMs = 0L,
            lastListenerDisconnectedAtEpochMs = 0L
        )
        assertEquals(now - ListenerHealthPolicy.FRESH_INSTALL_WINDOW_MS, since)
        assertTrue(since in (now - ListenerHealthPolicy.MAX_LOOKBACK_MS)..now)
    }

    @Test fun reconnectAfterOutageStopsWideningOnceCatchUpSucceeds() {
        // Listener reconnected, and a catch-up has since run successfully covering
        // the whole outage: the window should go back to the narrow rolling case.
        val lastSuccess = now - hour
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = lastSuccess,
            lastListenerConnectedAtEpochMs = now - 30L * 60_000L,
            lastListenerDisconnectedAtEpochMs = now - 6L * day
        )
        // Connected-at is after disconnected-at, so there is no "open outage" signal,
        // and the normal rolling window applies.
        assertEquals(lastSuccess - 5L * 60_000L, since)
    }

    // --- gapWarning ----------------------------------------------------------

    @Test fun noWarningWhenListenerHasNeverDisconnected() {
        assertEquals(
            ListenerHealthPolicy.GapWarning.NONE,
            ListenerHealthPolicy.gapWarning(
                now = now,
                lastListenerConnectedAtEpochMs = now - hour,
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
                lastListenerConnectedAtEpochMs = now - 10L * day,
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
                lastListenerConnectedAtEpochMs = now - 40L * day,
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
                lastListenerConnectedAtEpochMs = now - 10L * day,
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
                lastListenerConnectedAtEpochMs = null,
                lastListenerDisconnectedAtEpochMs = null,
                hasSmsCatchUpAccess = false
            )
        )
    }
}
