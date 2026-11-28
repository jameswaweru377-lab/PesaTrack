package com.kedevjimmy.pesatrack.ingestion

import android.content.Context

/**
 * Persists listener/capture health timestamps only: when
 * [MpesaNotificationListenerService] was last connected, when it was last
 * disconnected, and when [RecentSmsCatchUp] last finished a scan
 * successfully. Never store message content, sender, or amounts here.
 *
 * Shares the same preferences file as [RecentSmsCatchUp] used before this
 * store existed (`pesatrack_runtime_sync`, key `recent_sms_last_success`
 * preserved as-is so existing installs keep their recorded history across
 * the update) because all three describe the same "is capture currently
 * healthy" runtime state.
 */
object ListenerHealthStore {
    private const val PREFS = "pesatrack_runtime_sync"
    private const val LAST_CONNECTED = "listener_last_connected"
    private const val LAST_DISCONNECTED = "listener_last_disconnected"
    private const val LAST_CATCHUP_SUCCESS = "recent_sms_last_success"

    fun recordConnected(context: Context, atEpochMs: Long) {
        prefs(context).edit().putLong(LAST_CONNECTED, atEpochMs).apply()
    }

    fun recordDisconnected(context: Context, atEpochMs: Long) {
        prefs(context).edit().putLong(LAST_DISCONNECTED, atEpochMs).apply()
    }

    fun recordCatchUpSuccess(context: Context, atEpochMs: Long) {
        prefs(context).edit().putLong(LAST_CATCHUP_SUCCESS, atEpochMs).apply()
    }

    fun lastConnectedAtEpochMs(context: Context): Long? =
        prefs(context).getLong(LAST_CONNECTED, 0L).takeIf { it > 0L }

    fun lastDisconnectedAtEpochMs(context: Context): Long? =
        prefs(context).getLong(LAST_DISCONNECTED, 0L).takeIf { it > 0L }

    fun lastCatchUpSuccessAtEpochMs(context: Context): Long? =
        prefs(context).getLong(LAST_CATCHUP_SUCCESS, 0L).takeIf { it > 0L }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
