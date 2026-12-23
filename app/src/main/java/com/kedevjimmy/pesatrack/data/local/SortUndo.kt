package com.kedevjimmy.pesatrack.data.local

import android.content.ContentValues
import android.content.Context
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase

/** What some payments, and the names PesaTrack remembers, said before one was sorted, so Undo puts exactly that back. */
class SortUndo private constructor(private val before: Picture, private val after: Picture) {
    /** How many payments got another answer. */
    val changed: Int = before.payments.count { (id, was) -> after.payments[id]?.row != was.row }

    /** Puts everything back. A payment or name that someone changed again since then keeps the newer answer. False when nothing was put back. */
    fun undo(context: Context): Boolean = synchronized(CanonicalStoreLock.monitor) {
        val db = PesaTrackDatabase.get(context).writableDatabase
        var undone = false
        db.beginTransaction()
        try {
            val now = picture(db, before.payments.keys)
            before.payments.forEach { (id, was) ->
                if (was == after.payments[id] || now.payments[id] != after.payments[id]) return@forEach
                val key = arrayOf(id.toString())
                db.update("transactions", was.row, "id = ?", key)
                db.delete("transaction_allocations", "transaction_id = ?", key)
                was.split.forEach { db.insertOrThrow("transaction_allocations", null, it) }
                db.delete("personal_learning_applications", "transaction_id = ?", key)
                was.learned.forEach { db.insertOrThrow("personal_learning_applications", null, it) }
                undone = true
            }
            (before.names.keys + after.names.keys).forEach { id ->
                val was = before.names[id]
                if (was == after.names[id] || now.names[id] != after.names[id]) return@forEach
                db.delete("identity_category_preferences", "identity_id = ?", arrayOf(id))
                if (was != null) db.insertOrThrow("identity_category_preferences", null, was)
                undone = true
            }
            if (undone) PayCycleStore.get(context).rebuild()
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        if (undone) LedgerUpdateBus.notifyChanged()
        undone
    }

    private data class Payment(val row: ContentValues, val split: List<ContentValues>, val learned: List<ContentValues>)
    private class Picture(val payments: Map<Long, Payment>, val names: Map<String, ContentValues>)

    companion object {
        /** Runs [sort], which may change only the payments in [ids], and keeps what they said before it. */
        fun around(context: Context, ids: Collection<Long>, sort: () -> Unit): SortUndo = synchronized(CanonicalStoreLock.monitor) {
            val db = PesaTrackDatabase.get(context).writableDatabase
            val before = picture(db, ids)
            sort()
            SortUndo(before, picture(db, ids))
        }

        private fun picture(db: SQLiteDatabase, ids: Collection<Long>) = Picture(
            ids.distinct().mapNotNull { id ->
                val key = arrayOf(id.toString())
                rows(db, "SELECT category, direction, review_state, account_id, linked_account_id, evidence_source FROM transactions WHERE id = ?", key)
                    .firstOrNull()?.let { row ->
                        id to Payment(row, rows(db, "SELECT * FROM transaction_allocations WHERE transaction_id = ? ORDER BY position", key),
                            rows(db, "SELECT * FROM personal_learning_applications WHERE transaction_id = ?", key))
                    }
            }.toMap(),
            rows(db, "SELECT * FROM identity_category_preferences", emptyArray()).associateBy { it.getAsString("identity_id") }
        )

        private fun rows(db: SQLiteDatabase, sql: String, key: Array<String>): List<ContentValues> = db.rawQuery(sql, key).use { cursor ->
            buildList { while (cursor.moveToNext()) add(ContentValues().also { DatabaseUtils.cursorRowToContentValues(cursor, it) }) }
        }
    }
}
