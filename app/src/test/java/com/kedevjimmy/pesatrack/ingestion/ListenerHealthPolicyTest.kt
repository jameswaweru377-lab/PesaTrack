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
            lastListenerConnectedAtEpochMs = null,
            lastListenerDisconnectedAtEpochMs = null
        )
        assertEquals(now - ListenerHealthPolicy.FRESH_INSTALL_WINDOW_MS, since)
    }

    @Test fun normalShortOutageKeepsTheNarrowRollingWindow() {
        // Reconnected, and a catch-up already covered past the disconnect.
        val lastSuccess = now - 10L * minute
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = lastSuccess,
            lastListenerConnectedAtEpochMs = now - 5L * minute,
            lastListenerDisconnectedAtEpochMs = now - 2L * hour
        )
        // 5-minute overlap behind the last success, same as the original behaviour.
        assertEquals(lastSuccess - 5L * minute, since)
    }

    @Test fun longOutageWidensPastTwoDaysOnceReconnectedButUncovered() {
        val disconnectedAt = now - 6L * day
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = now - 20L * day, // stale, from before the outage
            lastListenerConnectedAtEpochMs = now - hour, // reconnected, but nothing has scanned the gap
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
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = now + hour,
            lastListenerConnectedAtEpochMs = now + day,
            lastListenerDisconnectedAtEpochMs = now + day
        )
        assertEquals(now - ListenerHealthPolicy.FRESH_INSTALL_WINDOW_MS, since)
    }

    @Test fun noConsentHistoryIsStillSafeToCompute() {
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = 0L,
            lastListenerConnectedAtEpochMs = 0L,
            lastListenerDisconnectedAtEpochMs = 0L
        )
        assertEquals(now - ListenerHealthPolicy.FRESH_INSTALL_WINDOW_MS, since)
        assertTrue(since in (now - ListenerHealthPolicy.MAX_LOOKBACK_MS)..now)
    }

    @Test fun successfulCatchUpAfterReconnectNarrowsTheWindowBackDown() {
        val lastSuccess = now - hour
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = lastSuccess,
            lastListenerConnectedAtEpochMs = now - 90L * minute,
            lastListenerDisconnectedAtEpochMs = now - 6L * day
        )
        assertEquals(lastSuccess - 5L * minute, since)
    }

    // Regression test for reviewer finding #1: reconnecting alone must not be treated
    // as recovery. Before the fix this incorrectly used the *connect* timestamp and
    // cleared the outage the moment the listener reconnected, even though no catch-up
    // had scanned the missed window yet.
    @Test fun reconnectBeforeAnyCatchUpDoesNotDropTheOutage() {
        val disconnectedAt = now - 6L * day
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = now - 20L * day, // stale, from well before the outage
            lastListenerConnectedAtEpochMs = now - hour, // reconnected...
            lastListenerDisconnectedAtEpochMs = disconnectedAt // ...but nothing has scanned the gap yet
        )
        assertEquals(
            "Reconnecting must not discard an outage that has not actually been scanned",
            disconnectedAt,
            since
        )

        // Still "pending" for the warning check too - it just doesn't cross the
        // warning threshold at only 6 days.
        assertEquals(
            ListenerHealthPolicy.GapWarning.NONE,
            ListenerHealthPolicy.gapWarning(
                now = now,
                lastCatchUpSuccessAtEpochMs = now - 20L * day,
                lastCatchUpCoveredSinceEpochMs = now - 21L * day,
                lastListenerConnectedAtEpochMs = now - hour,
                lastListenerDisconnectedAtEpochMs = disconnectedAt,
                hasSmsCatchUpAccess = true
            )
        )
    }

    // Regression test for reviewer finding #2: once reconnected AND a catch-up has
    // actually covered the outage, later runs must advance past the old disconnect
    // timestamp instead of re-requesting the full outage range forever.
    @Test fun coveredOutageStopsBeingRescannedOnLaterRuns() {
        val disconnectedAt = now - 6L * day
        val coveringSuccess = now - 10L * minute // a catch-up ran and covered past the outage
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = coveringSuccess,
            lastListenerConnectedAtEpochMs = now - 15L * minute, // reconnected before that scan
            lastListenerDisconnectedAtEpochMs = disconnectedAt
        )
        assertEquals(coveringSuccess - 5L * minute, since)
    }

    // Regression test for reviewer finding #3: a catch-up that succeeds *while the
    // listener is still disconnected* must not reset back to the narrow 2-day default
    // on the next run - nothing else is covering the gap while it stays down, so the
    // window must keep advancing from that last success, however long ago it was.
    @Test fun stillDisconnectedKeepsAdvancingFromLastSuccessNeverFallingBackToTwoDays() {
        val disconnectedAt = now - 10L * day
        val successWhileStillDisconnected = now - 4L * day // ran mid-outage, covered up to here
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = successWhileStillDisconnected,
            lastListenerConnectedAtEpochMs = null, // never reconnected
            lastListenerDisconnectedAtEpochMs = disconnectedAt
        )
        // Must continue from the 4-day-old success, not clamp to "now - 2 days".
        assertEquals(successWhileStillDisconnected - 5L * minute, since)
        assertTrue(since < now - ListenerHealthPolicy.FRESH_INSTALL_WINDOW_MS)
    }

    // --- gapWarning ----------------------------------------------------------

    @Test fun noWarningWhenListenerHasNeverDisconnected() {
        assertEquals(
            ListenerHealthPolicy.GapWarning.NONE,
            ListenerHealthPolicy.gapWarning(
                now = now,
                lastCatchUpSuccessAtEpochMs = now - hour,
                lastCatchUpCoveredSinceEpochMs = now - 2L * hour,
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
                lastCatchUpSuccessAtEpochMs = now - 10L * day,
                lastCatchUpCoveredSinceEpochMs = now - 12L * day,
                lastListenerConnectedAtEpochMs = null,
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
                lastCatchUpCoveredSinceEpochMs = now - 50L * day,
                lastListenerConnectedAtEpochMs = null,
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
                lastCatchUpCoveredSinceEpochMs = now - 12L * day,
                lastListenerConnectedAtEpochMs = null,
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
                lastCatchUpCoveredSinceEpochMs = null,
                lastListenerConnectedAtEpochMs = null,
                lastListenerDisconnectedAtEpochMs = null,
                hasSmsCatchUpAccess = false
            )
        )
    }

    @Test fun warningClearsOnceReconnectedAndACatchUpFullyCoversTheOutage() {
        val disconnectedAt = now - 5L * day // within the cap, so a single scan can fully reach it
        assertEquals(
            ListenerHealthPolicy.GapWarning.NONE,
            ListenerHealthPolicy.gapWarning(
                now = now,
                lastCatchUpSuccessAtEpochMs = now - 10L * minute, // finished recently...
                lastCatchUpCoveredSinceEpochMs = disconnectedAt, // ...and started at the disconnect itself
                lastListenerConnectedAtEpochMs = now - 15L * minute,
                lastListenerDisconnectedAtEpochMs = disconnectedAt,
                hasSmsCatchUpAccess = true
            )
        )
    }

    @Test fun warningStaysWhileStillDisconnectedEvenAfterAPartialCatchUp() {
        // Still disconnected, last scan covered up to 20 days ago (stale) - the
        // uncovered portion since then exceeds the cap, so this must still warn,
        // even though a catch-up did succeed at some point during the outage.
        assertEquals(
            ListenerHealthPolicy.GapWarning.OUTAGE_BEYOND_LOOKBACK,
            ListenerHealthPolicy.gapWarning(
                now = now,
                lastCatchUpSuccessAtEpochMs = now - 20L * day,
                lastCatchUpCoveredSinceEpochMs = now - 25L * day,
                lastListenerConnectedAtEpochMs = null,
                lastListenerDisconnectedAtEpochMs = now - 25L * day,
                hasSmsCatchUpAccess = true
            )
        )
    }

    // Regression test for reviewer finding #4 (the P1 "preserve warnings after a
    // cap-truncated scan" finding): when the outage is older than MAX_LOOKBACK_MS,
    // RecentSmsCatchUp's scan is capped and its `since` never reaches the disconnect,
    // yet it still records a "success" finishing just now. Before this fix, that
    // recent *finish* timestamp alone (being after the disconnect) was read as full
    // coverage and the warning cleared, even though the oldest part of the gap -
    // everything older than the cap - was never scanned and never will be by routine
    // catch-up. The warning must persist so the owner is told to use Import history.
    @Test fun truncatedCapScanDoesNotFalselyClearTheWarning() {
        val disconnectedAt = now - 20L * day // beyond the 14-day cap
        val coveredSince = now - ListenerHealthPolicy.MAX_LOOKBACK_MS // what the scan actually reached
        val finishedAt = now - minute // the scan "succeeded" just now

        assertEquals(
            ListenerHealthPolicy.GapWarning.OUTAGE_BEYOND_LOOKBACK,
            ListenerHealthPolicy.gapWarning(
                now = now,
                lastCatchUpSuccessAtEpochMs = finishedAt,
                lastCatchUpCoveredSinceEpochMs = coveredSince,
                lastListenerConnectedAtEpochMs = now - 2L * minute, // reconnected just before the scan
                lastListenerDisconnectedAtEpochMs = disconnectedAt,
                hasSmsCatchUpAccess = true
            )
        )
    }

    // A stale success/coverage pair left over from a *previous, already-resolved*
    // outage must not be mistaken for coverage of a brand-new disconnect: both the
    // finish time and the covered-since watermark must be anchored to this outage.
    @Test fun staleSuccessFromBeforeTheCurrentDisconnectDoesNotCountAsCoverage() {
        assertEquals(
            ListenerHealthPolicy.GapWarning.NONE, // within cap, so no warning either way here...
            ListenerHealthPolicy.gapWarning(
                now = now,
                lastCatchUpSuccessAtEpochMs = now - 30L * day, // predates the new disconnect entirely
                lastCatchUpCoveredSinceEpochMs = now - 32L * day,
                lastListenerConnectedAtEpochMs = now - 29L * day,
                lastListenerDisconnectedAtEpochMs = now - 3L * day, // a brand-new, short, uncovered outage
                hasSmsCatchUpAccess = true
            )
        )
        // ...but confirm it is "pending" rather than "fully covered", by checking the
        // window logic still widens back to the new disconnect instead of trusting the
        // old, irrelevant success.
        val since = ListenerHealthPolicy.catchUpSinceEpochMs(
            now = now,
            lastCatchUpSuccessAtEpochMs = now - 30L * day,
            lastListenerConnectedAtEpochMs = now - 29L * day,
            lastListenerDisconnectedAtEpochMs = now - 3L * day
        )
        assertEquals(now - 3L * day, since)
    }

    @Test fun preReconnectScanDoesNotClearWarning() {
        assertEquals(
            ListenerHealthPolicy.GapWarning.ACCESS_MISSING_DURING_OUTAGE,
            ListenerHealthPolicy.gapWarning(now, now - 4L * day, now - 8L * day,
                now - day, now - 8L * day, false)
        )
    }

    @Test fun preReconnectScanDoesNotSkipUncoveredTail() {
        assertEquals(now - 4L * day - 5L * minute,
            ListenerHealthPolicy.catchUpSinceEpochMs(now, now - 4L * day,
                now - day, now - 8L * day))
    }

    @Test fun fullManualCoverageClearsLongOutageAndSurvivesLaterScans() {
        val disconnect = now - 30L * day
        val reconnect = now - 3L * day
        val manual = ListenerHealthPolicy.ScanCoverage(disconnect, now - day)
        val later = ListenerHealthPolicy.ScanCoverage(now - 2L * hour, now - hour)
        val coverage = ListenerHealthPolicy.combineCoverage(manual, later, disconnect, reconnect)
        assertEquals(manual, coverage)
        assertEquals(ListenerHealthPolicy.GapWarning.NONE,
            ListenerHealthPolicy.gapWarning(now, coverage.through, coverage.since,
                reconnect, disconnect, false))
    }

    @Test fun overlappingScansCoverOutageWithoutInventingCoverageAcrossGaps() {
        val disconnect = now - 8L * day
        val reconnect = now - day
        val first = ListenerHealthPolicy.ScanCoverage(disconnect, now - 4L * day)
        val second = ListenerHealthPolicy.ScanCoverage(now - 4L * day - minute, now)
        val combined = ListenerHealthPolicy.combineCoverage(first, second, disconnect, reconnect)
        assertEquals(ListenerHealthPolicy.ScanCoverage(disconnect, now), combined)
        val truncated = ListenerHealthPolicy.ScanCoverage(now - 2L * day, now)
        assertEquals(truncated, ListenerHealthPolicy.combineCoverage(first, truncated, disconnect, reconnect))
    }
}
