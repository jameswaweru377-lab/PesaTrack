package com.kedevjimmy.pesatrack.ingestion

import android.content.Context
import android.database.sqlite.*
import java.util.concurrent.CancellationException

/**
 * Inbox messages that could not be saved, so that one of them does not hold up the rest. Only the inbox number and the
 * time are kept, never the sender or the text. Each app update reads the history again, and a message that is saved
 * then leaves this list.
 */
class SetAsideMessages(context: Context) {
    private val kept = context.applicationContext.getSharedPreferences("messages_set_aside", Context.MODE_PRIVATE)

    fun ids(): List<Long> = kept.all.keys.mapNotNull(String::toLongOrNull)
    /** The time must match too, because another phone's inbox can use the same number. */
    fun has(id: Long, atEpochMs: Long) = kept.all[id.toString()] == atEpochMs
    fun add(id: Long, atEpochMs: Long) = kept.edit().putLong(id.toString(), atEpochMs).apply()
    fun remove(id: Long) { if (kept.contains(id.toString())) kept.edit().remove(id.toString()).apply() }

    companion object {
        /** So many failures one after another mean that something else is wrong. */
        const val MOST_IN_A_ROW = 20

        /** False when the phone, the database file or a permission is the problem: every message would fail. */
        fun isAboutOneMessage(failure: Throwable) = failure is Exception && failure !is SecurityException && failure !is CancellationException &&
            failure !is SQLiteFullException && failure !is SQLiteDiskIOException && failure !is SQLiteDatabaseLockedException &&
            failure !is SQLiteTableLockedException && failure !is SQLiteDatabaseCorruptException && failure !is SQLiteCantOpenDatabaseException &&
            failure !is SQLiteReadOnlyDatabaseException && failure !is SQLiteAccessPermException && failure !is SQLiteOutOfMemoryException
    }
}
