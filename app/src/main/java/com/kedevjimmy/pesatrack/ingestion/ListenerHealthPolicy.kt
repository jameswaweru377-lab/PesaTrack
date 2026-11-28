package com.kedevjimmy.pesatrack.ingestion

import kotlin.math.max
import kotlin.math.min

/**
 * Pure, Android-free policy for how far back the recent-SMS catch-up should
 * scan, and whether the user should be warned about a possible capture gap.
 *
 * Every function takes `now` (and any other timestamps) as plain epoch-millis
 * parameters rather than reading a clock itself, so it can be unit-tested
 * with any injected time, including a clock that moves backwards.
 *
 * This file knows nothing about notifications, SMS, or SharedPreferences.
 * The Android-facing read/write of these timestamps lives in
 * [ListenerHealthStore]; the decision of when to scan and when to warn lives
 * here so it can be tested without Android.
 *
 * Two things that are deliberately *not* used to declare a gap "resolved":
 * - A reconnect timestamp alone: the listener coming back does not recover
 *   messages that arrived while it was down - only a catch-up that actually
 *   scans past the disconnect does.
 * - A past catch-up success while the listener is *still* disconnected: that
 *   success only proves coverage up to itself. Anything after it, up to now,
 *   is still unwatched for as long as the listener remains down, so each
 *   later run must keep advancing from that last success - never falling
 *   back to the narrow fresh-install default, which assumes live capture is
 *   filling the gaps in between (true once reconnected, false while still
 *   disconnected).
 */
object ListenerHealthPolicy {

    /** Look-back used for a fresh install or when there is no listener-health history yet. */
    const val FRESH_INSTALL_WINDOW_MS = 2L * 24L * 60L * 60L * 1000L // 2 days

    /**
     * Upper bound on how far back one catch-up pass will ever scan, however long the
     * listener has apparently been disconnected.
     *
     * PROPOSED — needs owner confirmation. 14 days was chosen to sit well inside the
     * existing [AutomaticHistoryRepairPolicy.MAX_HISTORY_MS] (100 days): that repair
     * runs at most once per app update and reprocesses from the earliest captured
     * message, while this cap bounds a scan that can run every time the app returns
     * to the foreground. Widening beyond a couple of weeks on every foreground visit
     * would make routine catch-up as expensive as a historical import. If the owner
     * wants a different cap, change this constant; nothing else needs to move in
     * step with it except re-checking it stays below MAX_HISTORY_MS.
     */
    const val MAX_LOOKBACK_MS = 14L * 24L * 60L * 60L * 1000L

    private const val OVERLAP_MS = 5L * 60L * 1000L

    /**
     * The epoch millis to scan the SMS inbox from.
     *
     * - Fresh install / no listener-health history: now - [FRESH_INSTALL_WINDOW_MS].
     * - Listener currently disconnected (no reconnect on record since): always continue
     *   from the last successful catch-up (or the disconnect time itself, if no catch-up
     *   has run since), uncapped by the 2-day default, since nothing else is covering the
     *   gap while the listener stays down. Still bounded below by [MAX_LOOKBACK_MS].
     * - Listener connected (or never disconnected): the normal narrow rolling window,
     *   picking up from the last successful catch-up with a short overlap - unless an
     *   earlier disconnect was never covered by any catch-up, in which case it still
     *   widens back to that disconnect time (reconnecting alone does not clear it).
     * - A timestamp that is zero, negative, or in the future (clock moved backwards,
     *   or corrupt state) is treated as "no usable signal" rather than trusted.
     */
    fun catchUpSinceEpochMs(
        now: Long,
        lastCatchUpSuccessAtEpochMs: Long?,
        lastListenerConnectedAtEpochMs: Long?,
        lastListenerDisconnectedAtEpochMs: Long?
    ): Long {
        val floor = now - MAX_LOOKBACK_MS
        val freshDefault = now - FRESH_INSTALL_WINDOW_MS
        val lastSuccess = lastCatchUpSuccessAtEpochMs.takeIfUsable(now)
        val disconnectedAt = lastListenerDisconnectedAtEpochMs.takeIfUsable(now)

        val connectedAt = lastListenerConnectedAtEpochMs.takeIfUsable(now)
        val since = if (disconnectedAt != null &&
            (isCurrentlyDisconnected(now, connectedAt, disconnectedAt) ||
                (lastSuccess != null && lastSuccess >= disconnectedAt &&
                    connectedAt != null && lastSuccess < connectedAt))
        ) {
            val basis = if (lastSuccess != null && lastSuccess >= disconnectedAt) {
                lastSuccess - OVERLAP_MS
            } else {
                disconnectedAt
            }
            max(floor, basis)
        } else {
            val rolling = lastSuccess?.let { max(freshDefault, it - OVERLAP_MS) } ?: freshDefault
            val uncoveredOutageStart = disconnectedAt
                ?.takeIf { lastSuccess == null || lastSuccess < it }
                ?.let { max(floor, it) }
            if (uncoveredOutageStart != null) min(rolling, uncoveredOutageStart) else rolling
        }

        return since.coerceIn(floor, now)
    }

    /** Whether the owner should be warned that a capture gap may exist right now. */
    enum class GapWarning {
        /** No warning needed: no outage on record, or it was fully covered after reconnecting. */
        NONE,

        /** The gap since the listener disconnected (or since the last catch-up while still
         *  disconnected) is wider than the catch-up can reliably scan in one pass. */
        OUTAGE_BEYOND_LOOKBACK,

        /** The listener is (or was last known to be) disconnected with an uncovered gap,
         *  and SMS catch-up access is missing too, so no automatic scan can confirm or
         *  cover it at all. */
        ACCESS_MISSING_DURING_OUTAGE
    }

    /**
     * @param lastCatchUpSuccessAtEpochMs the conservative end of confirmed scan coverage.
     * @param lastCatchUpCoveredSinceEpochMs the start of confirmed scan coverage. A scan
     *   capped at [MAX_LOOKBACK_MS] (because the outage is older than the cap) still
     *   "succeeds" and still finishes just now - without this second timestamp, a merely
     *   recent *finish* time would look like full coverage even though the oldest part of
     *   the outage, beyond the cap, was never actually scanned.
     */
    fun gapWarning(
        now: Long,
        lastCatchUpSuccessAtEpochMs: Long?,
        lastCatchUpCoveredSinceEpochMs: Long?,
        lastListenerConnectedAtEpochMs: Long?,
        lastListenerDisconnectedAtEpochMs: Long?,
        hasSmsCatchUpAccess: Boolean
    ): GapWarning {
        val disconnectedAt = lastListenerDisconnectedAtEpochMs.takeIfUsable(now) ?: return GapWarning.NONE
        val lastSuccess = lastCatchUpSuccessAtEpochMs.takeIfUsable(now)
        val coveredSince = lastCatchUpCoveredSinceEpochMs.takeIfUsable(now)
        val disconnected = isCurrentlyDisconnected(now, lastListenerConnectedAtEpochMs, disconnectedAt)

        // Fully resolved only once reconnected, AND the most recent successful scan both
        // reached at least the reconnect and started at/before the disconnect - i.e. its [since, now]
        // range actually contains the whole outage, not just a cap-truncated slice of it.
        val connectedAt = lastListenerConnectedAtEpochMs.takeIfUsable(now)
        val fullyCovered = !disconnected && connectedAt != null &&
            lastSuccess != null && lastSuccess >= connectedAt &&
            coveredSince != null && coveredSince <= disconnectedAt
        if (fullyCovered) return GapWarning.NONE

        if (!hasSmsCatchUpAccess) return GapWarning.ACCESS_MISSING_DURING_OUTAGE

        // Deliberately measured from the disconnect itself, not from any success/finish
        // timestamp: a truncated scan can finish "just now" while still having missed
        // everything older than the cap, so only the raw age of the disconnect can tell
        // us whether automatic catch-up could ever reach all the way back to it.
        val outageMs = now - disconnectedAt
        return if (outageMs > MAX_LOOKBACK_MS) GapWarning.OUTAGE_BEYOND_LOOKBACK else GapWarning.NONE
    }

    /** Completed scan interval, using the conservative scan-start time as its end. */
    data class ScanCoverage(val since: Long, val through: Long)

    /** Join only overlapping intervals; never claim a gap between separate scans was read.
     * Preserve a completed outage even when later incremental scans are disjoint.
     */
    fun combineCoverage(
        previous: ScanCoverage?,
        current: ScanCoverage,
        disconnectedAt: Long?,
        connectedAt: Long?
    ): ScanCoverage {
        if (previous == null) return current
        if (previous.since <= current.through && current.since <= previous.through) {
            return ScanCoverage(min(previous.since, current.since), max(previous.through, current.through))
        }
        if (disconnectedAt != null && connectedAt != null && connectedAt >= disconnectedAt &&
            previous.since <= disconnectedAt && previous.through >= connectedAt
        ) return previous
        return if (current.through >= previous.through) current else previous
    }

    /** True when the listener's last known event was a disconnect, i.e. there is no
     *  record of it having reconnected since [disconnectedAtEpochMs]. */
    private fun isCurrentlyDisconnected(
        now: Long,
        lastListenerConnectedAtEpochMs: Long?,
        disconnectedAtEpochMs: Long
    ): Boolean {
        val connectedAt = lastListenerConnectedAtEpochMs.takeIfUsable(now)
        return connectedAt == null || disconnectedAtEpochMs > connectedAt
    }

    private fun Long?.takeIfUsable(now: Long): Long? = this?.takeIf { it in 1..now }
}
