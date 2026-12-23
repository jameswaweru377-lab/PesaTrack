package com.kedevjimmy.pesatrack.data.local

import android.content.Context
import com.kedevjimmy.pesatrack.domain.model.MoneyAccount

/** Current balance presentation only. Account ownership and ledger history remain authoritative. */
internal class BalanceAccountVisibility(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences("balance_account_visibility", Context.MODE_PRIVATE)

    fun archivedAccountIds(): Set<String> = synchronized(lock) {
        preferences.getStringSet(ARCHIVED_ACCOUNTS, emptySet()).orEmpty().toSet()
    }

    fun visibleAccounts(accounts: List<MoneyAccount>): List<MoneyAccount> {
        val archived = archivedAccountIds()
        return accounts.filterNot { it.id in archived }
    }

    fun setArchived(accountId: String, archived: Boolean) {
        synchronized(lock) {
            val current = archivedAccountIds()
            val updated = if (archived) current + accountId else current - accountId
            if (updated == current) return
            if (!preferences.edit().putStringSet(ARCHIVED_ACCOUNTS, updated).commit()) {
                preferences.edit().putStringSet(ARCHIVED_ACCOUNTS, current).commit()
                error("Could not save balance account visibility.")
            }
            LedgerUpdateBus.requestPresentationRefresh()
        }
    }

    /** When the person last said a quiet account is still in use. */
    fun stillUsed(accountIds: Collection<String>): Map<String, Long> = accountIds
        .filter { preferences.contains(STILL_USED + it) }.associateWith { preferences.getLong(STILL_USED + it, 0L) }

    fun markStillUsed(accountId: String, atEpochMs: Long) {
        check(preferences.edit().putLong(STILL_USED + accountId, atEpochMs).commit()) { "Could not save that this account is still used." }
        LedgerUpdateBus.requestPresentationRefresh()
    }

    private companion object {
        const val ARCHIVED_ACCOUNTS = "archived_accounts"
        const val STILL_USED = "still_used:"
        val lock = Any()
    }
}
