package com.kedevjimmy.pesatrack.ingestion

import android.content.Context

/**
 * Persists listener health as two timestamps only: when
 * [MpesaNotificationListenerService] was last connected, and when it was
 * last disconnected. Never store message content, sender, or amounts here.
 *
 * Shares the same preferences file as [RecentSmsCatchUp] (`pesatrack_runtime_sync`)
 * because both describe the same "is capture currently healthy" runtime state.
 */
object ListenerHealthStore {
    private const val PREFS = "pesatrack_runtime_sync"
    private const val LAST_CONNECTED = "listener_last_connected"
    private const val LAST_DISCONNECTED = "listener_last_disconnected"

    fun recordConnected(context: Context, atEpochMs: Long) {
        prefs(context).edit().putLong(LAST_CONNECTED, atEpochMs).apply()
    }

    fun recordDisconnected(context: Context, atEpochMs: Long) {
        prefs(context).edit().putLong(LAST_DISCONNECTED, atEpochMs).apply()
    }

    fun lastConnectedAtEpochMs(context: Context): Long? =
        prefs(context).getLong(LAST_CONNECTED, 0L).takeIf { it > 0L }

    fun lastDisconnectedAtEpochMs(context: Context): Long? =
        prefs(context).getLong(LAST_DISCONNECTED, 0L).takeIf { it > 0L }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
