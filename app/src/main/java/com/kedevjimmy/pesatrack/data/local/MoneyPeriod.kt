package com.kedevjimmy.pesatrack.data.local

import android.content.Context

/** How the person wants their money counted: from one payday to the next, or from the 1st to the end of the month. */
object MoneyPeriod {
    private const val KEY = "money_counted_by_month"
    private fun prefs(context: Context) = context.getSharedPreferences("pesatrack_preferences", Context.MODE_PRIVATE)

    /** Until they choose, a person with a payday counts to payday and everyone else counts by month. */
    fun byMonth(context: Context, hasPayday: Boolean): Boolean = prefs(context).getBoolean(KEY, !hasPayday)

    fun choose(context: Context, byMonth: Boolean) {
        prefs(context).edit().putBoolean(KEY, byMonth).apply()
        LedgerUpdateBus.notifyChanged()
    }
}
