package com.kedevjimmy.pesatrack.data.local

import android.database.sqlite.SQLiteDatabase
import com.kedevjimmy.pesatrack.domain.rules.ReversalEvidence
import com.kedevjimmy.pesatrack.domain.rules.ReversalMatches
import com.kedevjimmy.pesatrack.domain.rules.ReversalMatchingPolicy
import com.kedevjimmy.pesatrack.domain.rules.ReversalOriginal
import java.util.Locale

/** References alone are not proof: never exclude an unrelated cash leg. */
internal object ReversalAccountingReader {
    fun read(db: SQLiteDatabase): ReversalMatches {
        val reversals = db.rawQuery(
            """
            SELECT reversal_of_code, amount_minor, account_id, occurred_at_epoch_ms, id
            FROM transactions
            WHERE type = 'REVERSAL' AND reversal_of_code IS NOT NULL
              AND review_state != 'EXCLUDED'
            """.trimIndent(), null
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(ReversalEvidence(
                    cursor.getString(0), cursor.getLong(1),
                    if (cursor.isNull(2)) null else cursor.getString(2), cursor.getLong(3), cursor.getLong(4)
                ))
            }
        }
        if (reversals.isEmpty()) return ReversalMatches()

        // Two linear scans avoid an expression join on the receipt-code index.
        val leftOut = mutableSetOf<String>()
        val originals = mutableMapOf<String, MutableList<ReversalOriginal>>()
        db.rawQuery(
            """
            SELECT id, transaction_code, amount_minor, account_id, occurred_at_epoch_ms,
                   direction = 'EXPENSE', review_state = 'EXCLUDED'
            FROM transactions
            WHERE transaction_code IS NOT NULL AND type != 'REVERSAL'
            """.trimIndent(), null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val code = cursor.getString(1)
                if (cursor.getInt(6) != 0) leftOut += key(code)
                else originals.getOrPut(key(code)) { mutableListOf() }
                    .add(ReversalOriginal(cursor.getLong(0), code, cursor.getLong(2),
                        if (cursor.isNull(3)) null else cursor.getString(3), cursor.getLong(4), cursor.getInt(5) != 0))
            }
        }
        val matches = ReversalMatchingPolicy.matchAll(reversals) { originals[key(it)].orEmpty() }
        // The person already left that payment out, so there is nothing to ask about it.
        val settled = reversals.filter { key(it.originalCode) in leftOut }.map { it.id }
        return matches.copy(unplaced = matches.unplaced - settled.toSet())
    }

    private fun key(code: String) = code.trim().uppercase(Locale.ROOT)
}
