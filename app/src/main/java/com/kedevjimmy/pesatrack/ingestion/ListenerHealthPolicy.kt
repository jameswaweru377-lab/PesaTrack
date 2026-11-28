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
     * - Routine case (listener's last known event was "connected", or there is no
     *   disconnect on record): same narrow rolling window as before, picking up
     *   from the last successful catch-up with a short overlap.
     * - After an outage (listener's last known event was "disconnected"): widens
     *   back to that disconnect time, so a gap longer than 2 days is not silently
     *   dropped, but never further back than [MAX_LOOKBACK_MS].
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

        val rollingSince = lastCatchUpSuccessAtEpochMs
            .takeIfUsable(now)
            ?.let { max(freshDefault, it - OVERLAP_MS) }
            ?: freshDefault

        val outageSince = outageStartEpochMs(
            now = now,
            lastListenerConnectedAtEpochMs = lastListenerConnectedAtEpochMs,
            lastListenerDisconnectedAtEpochMs = lastListenerDisconnectedAtEpochMs
        )?.let { max(floor, it) }

        val since = if (outageSince != null) min(rollingSince, outageSince) else rollingSince
        return since.coerceIn(floor, now)
    }

    /** Whether the owner should be warned that a capture gap may exist right now. */
    enum class GapWarning {
        /** No warning needed: either no known outage, or the catch-up window already covers it. */
        NONE,

        /** Listener has been disconnected longer than the catch-up can reliably widen for. */
        OUTAGE_BEYOND_LOOKBACK,

        /** Listener is (or was last known to be) disconnected, and SMS catch-up access is
         *  missing too, so no automatic scan can confirm or cover the gap at all. */
        ACCESS_MISSING_DURING_OUTAGE
    }

    fun gapWarning(
        now: Long,
        lastListenerConnectedAtEpochMs: Long?,
        lastListenerDisconnectedAtEpochMs: Long?,
        hasSmsCatchUpAccess: Boolean
    ): GapWarning {
        val outageStart = outageStartEpochMs(
            now = now,
            lastListenerConnectedAtEpochMs = lastListenerConnectedAtEpochMs,
            lastListenerDisconnectedAtEpochMs = lastListenerDisconnectedAtEpochMs
        ) ?: return GapWarning.NONE

        if (!hasSmsCatchUpAccess) return GapWarning.ACCESS_MISSING_DURING_OUTAGE

        val outageMs = now - outageStart
        return if (outageMs > MAX_LOOKBACK_MS) GapWarning.OUTAGE_BEYOND_LOOKBACK else GapWarning.NONE
    }

    /**
     * The start of an ongoing (or last-known, never-superseded) outage: the listener's
     * last known event was a disconnect, strictly after any known connect. Returns null
     * when the last known event was a connect, or when there is no usable history.
     */
    private fun outageStartEpochMs(
        now: Long,
        lastListenerConnectedAtEpochMs: Long?,
        lastListenerDisconnectedAtEpochMs: Long?
    ): Long? {
        val disconnectedAt = lastListenerDisconnectedAtEpochMs.takeIfUsable(now) ?: return null
        val connectedAt = lastListenerConnectedAtEpochMs.takeIfUsable(now)
        if (connectedAt != null && connectedAt >= disconnectedAt) return null
        return disconnectedAt
    }

    private fun Long?.takeIfUsable(now: Long): Long? = this?.takeIf { it in 1..now }
}
