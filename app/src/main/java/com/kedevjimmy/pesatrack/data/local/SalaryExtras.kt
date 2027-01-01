package com.kedevjimmy.pesatrack.data.local

import android.content.Context

enum class SalaryExtraKind { BONUS, OVERTIME, OTHER }

data class SalaryExtra(val amountMinor: Long, val kind: SalaryExtraKind)

/**
 * Which part of a received salary was extra (owner decision, 1 January 2027). The ledger keeps one payment with the
 * whole amount; this only says how it splits, so the extra is never counted a second time. Backups include it.
 */
class SalaryExtras(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("salary_extras", Context.MODE_PRIVATE)

    /** Null when nothing was noted, or when the note does not fit inside [receivedMinor]. */
    fun of(transactionId: Long, receivedMinor: Long): SalaryExtra? {
        val (amount, kind) = prefs.getString(transactionId.toString(), null)?.split('|')?.takeIf { it.size == 2 } ?: return null
        val minor = amount.toLongOrNull()?.takeIf { it in 1L until receivedMinor } ?: return null
        return SalaryExtra(minor, SalaryExtraKind.entries.firstOrNull { it.name == kind } ?: return null)
    }

    fun save(transactionId: Long, extra: SalaryExtra?) = prefs.edit().apply {
        if (extra == null) remove(transactionId.toString()) else putString(transactionId.toString(), "${extra.amountMinor}|${extra.kind.name}")
    }.apply()
}
