package com.kedevjimmy.pesatrack.data.local

import android.content.Context

/** How many recorded payments came from messages, and when the latest one arrived. */
internal data class MessagePayments(val count: Int, val latestMs: Long?)

/** Payments typed in by hand, or added from a statement, are not messages. */
internal fun readMessagePayments(context: Context): MessagePayments = PesaTrackDatabase.get(context).readableDatabase.rawQuery(
    "SELECT COUNT(*), MAX(received_at_epoch_ms) FROM transactions WHERE source_kind LIKE '%notification%' " +
        "OR source_kind LIKE '%historical_sms%' OR source_kind LIKE '%historical_financial_message%'", null
).use { cursor ->
    cursor.moveToFirst()
    MessagePayments(cursor.getInt(0), if (cursor.isNull(1)) null else cursor.getLong(1))
}
