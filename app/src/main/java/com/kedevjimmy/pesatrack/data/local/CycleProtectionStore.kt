package com.kedevjimmy.pesatrack.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase

data class CycleProtection(
    val cycleStartTransactionId: Long,
    val amountMinor: Long,
    val label: String
)

class CycleProtectionStore private constructor(
    context: Context
) {
    private val database =
        PesaTrackDatabase.get(
            context.applicationContext
        )

    fun get(
        cycleStartTransactionId: Long
    ): CycleProtection? = synchronized(CanonicalStoreLock.monitor) {
        database.readableDatabase
            .rawQuery(
                """
                SELECT cycle_start_transaction_id,
                       amount_minor,
                       label
                FROM cycle_protections
                WHERE cycle_start_transaction_id = ?
                LIMIT 1
                """.trimIndent(),
                arrayOf(
                    cycleStartTransactionId
                        .toString()
                )
            ).use { cursor ->
                if (!cursor.moveToFirst()) {
                    null
                } else {
                    CycleProtection(
                        cycleStartTransactionId =
                            cursor.getLong(0),
                        amountMinor =
                            cursor.getLong(1),
                        label =
                            cursor.getString(2)
                    )
                }
            }
    }

    /** Money set aside stays set aside in later pay cycles until the person changes it. */
    fun currentAmountMinor(): Long = synchronized(CanonicalStoreLock.monitor) {
        database.readableDatabase.rawQuery(
            """SELECT amount_minor FROM cycle_protections
               ORDER BY updated_at_epoch_ms DESC, cycle_start_transaction_id DESC LIMIT 1""".trimIndent(), null
        ).use { if (it.moveToFirst()) it.getLong(0) else 0L }
    }

    fun set(
        cycleStartTransactionId: Long,
        amountMinor: Long,
        label: String =
            "Protected money"
    ) {
        synchronized(CanonicalStoreLock.monitor) {
        require(amountMinor >= 0L) {
            "Protected amount cannot be negative."
        }

        // Zero is saved too, so an earlier cycle's amount does not come back.
        val now =
            System.currentTimeMillis()
        val existing =
            get(
                cycleStartTransactionId
            )
        val values =
            ContentValues().apply {
                put(
                    "cycle_start_transaction_id",
                    cycleStartTransactionId
                )
                put(
                    "amount_minor",
                    amountMinor
                )
                put(
                    "label",
                    label.trim()
                        .ifBlank {
                            "Protected money"
                        }
                )
                put(
                    "created_at_epoch_ms",
                    existing?.let {
                        database.readableDatabase
                            .rawQuery(
                                """
                                SELECT created_at_epoch_ms
                                FROM cycle_protections
                                WHERE cycle_start_transaction_id = ?
                                LIMIT 1
                                """.trimIndent(),
                                arrayOf(
                                    cycleStartTransactionId
                                        .toString()
                                )
                            ).use { cursor ->
                                if (
                                    cursor.moveToFirst()
                                ) {
                                    cursor.getLong(0)
                                } else {
                                    now
                                }
                            }
                    } ?: now
                )
                put(
                    "updated_at_epoch_ms",
                    now
                )
            }

        database.writableDatabase
            .insertWithOnConflict(
                "cycle_protections",
                null,
                values,
                SQLiteDatabase
                    .CONFLICT_REPLACE
            )
        LedgerUpdateBus.notifyChanged()
    }
    }

    companion object {
        @Volatile
        private var instance:
            CycleProtectionStore? = null

        fun get(
            context: Context
        ): CycleProtectionStore =
            instance ?: synchronized(this) {
                instance
                    ?: CycleProtectionStore(
                        context.applicationContext
                    ).also {
                        instance = it
                    }
            }
    }
}
