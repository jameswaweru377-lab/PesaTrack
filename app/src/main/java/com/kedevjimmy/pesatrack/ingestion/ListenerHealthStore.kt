package com.kedevjimmy.pesatrack.ingestion

import android.content.Context

/**
 * Persists listener/capture health timestamps only: when
 * [MpesaNotificationListenerService] was last connected, when it was last
 * disconnected, and when/how-far-back [RecentSmsCatchUp] last finished a scan
 * successfully. Never store message content, sender, or amounts here.
 *
 * Shares the same preferences file as [RecentSmsCatchUp] used before this
 * store existed (`pesatrack_runtime_sync`, key `recent_sms_last_success`
 * preserved as-is so existing installs keep their recorded history across
 * the update) because all of these describe the same "is capture currently
 * healthy" runtime state.
 */
object ListenerHealthStore {
    private const val PREFS = "pesatrack_runtime_sync"
    private const val LAST_CONNECTED = "listener_last_connected"
    private const val LAST_DISCONNECTED = "listener_last_disconnected"
    private const val LAST_CATCHUP_SUCCESS = "recent_sms_last_success"
    private const val LAST_CATCHUP_COVERED_SINCE = "recent_sms_last_covered_since"
    private const val COVERAGE_SINCE = "listener_scan_coverage_since"
    private const val COVERAGE_THROUGH = "listener_scan_coverage_through"

    fun recordConnected(context: Context, atEpochMs: Long) {
        prefs(context).edit().putLong(LAST_CONNECTED, atEpochMs).apply()
    }

    fun recordDisconnected(context: Context, atEpochMs: Long) {
        prefs(context).edit().putLong(LAST_DISCONNECTED, atEpochMs).apply()
    }

    /**
     * @param finishedAtEpochMs when the successful scan started (conservative coverage end).
     * @param coveredSinceEpochMs the `since` the scan actually used (which may have
     *   been capped at [ListenerHealthPolicy.MAX_LOOKBACK_MS] rather than reaching
     *   all the way back to a long-ago disconnect) - needed so a gap older than the
     *   cap is never mistaken for "covered" just because a (truncated) scan ran.
     */
    @Synchronized
    fun recordCatchUpSuccess(context: Context, finishedAtEpochMs: Long, coveredSinceEpochMs: Long) {
        recordImportCoverage(context, coveredSinceEpochMs, finishedAtEpochMs)
        prefs(context).edit()
            .putLong(LAST_CATCHUP_SUCCESS, finishedAtEpochMs)
            .putLong(LAST_CATCHUP_COVERED_SINCE, coveredSinceEpochMs)
            .apply()
    }

    @Synchronized
    fun recordImportCoverage(context: Context, since: Long, through: Long) {
        if (since > through || through <= 0L) return
        val coverage = ListenerHealthPolicy.combineCoverage(
            scanCoverage(context),
            ListenerHealthPolicy.ScanCoverage(since.coerceAtLeast(1L), through),
            lastDisconnectedAtEpochMs(context),
            lastConnectedAtEpochMs(context)
        )
        prefs(context).edit()
            .putLong(COVERAGE_SINCE, coverage.since)
            .putLong(COVERAGE_THROUGH, coverage.through)
            .apply()
    }

    @Synchronized
    fun scanCoverage(context: Context): ListenerHealthPolicy.ScanCoverage? {
        val preferences = prefs(context)
        val since = preferences.getLong(COVERAGE_SINCE, 0L).takeIf { it > 0L }
            ?: lastCatchUpCoveredSinceEpochMs(context) ?: return null
        val through = preferences.getLong(COVERAGE_THROUGH, 0L).takeIf { it > 0L }
            ?: lastCatchUpSuccessAtEpochMs(context) ?: return null
        return if (since <= through) ListenerHealthPolicy.ScanCoverage(since, through) else null
    }

    fun lastConnectedAtEpochMs(context: Context): Long? =
        prefs(context).getLong(LAST_CONNECTED, 0L).takeIf { it > 0L }

    fun lastDisconnectedAtEpochMs(context: Context): Long? =
        prefs(context).getLong(LAST_DISCONNECTED, 0L).takeIf { it > 0L }

    fun lastCatchUpSuccessAtEpochMs(context: Context): Long? =
        prefs(context).getLong(LAST_CATCHUP_SUCCESS, 0L).takeIf { it > 0L }

    fun lastCatchUpCoveredSinceEpochMs(context: Context): Long? =
        prefs(context).getLong(LAST_CATCHUP_COVERED_SINCE, 0L).takeIf { it > 0L }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
