package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import java.util.Calendar
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.ReceivablePerson
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.data.local.isKeptFee
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.MoneyAccount
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.MpesaService
import com.kedevjimmy.pesatrack.domain.model.MpesaTransactionType

/** The name people use: "Equity", not "Equity Bank Kenya (•••• 5689)". */
internal fun shortAccountName(raw: String): String = compactAccountLabel(raw)
    .replace(Regex("\\s*···.*$"), "")
    .replace(Regex("(?i)\\s+bank(\\s+of)?(\\s+kenya)?\\s*$"), "")
    .replace(Regex("(?i)^co-operative$"), "Co-op")
    .trim()

/** "Equity Bank" for a small card. Two accounts at one bank keep the end of their numbers. */
internal fun cardAccountNames(names: List<String>): List<String> {
    val short = names.map { compactAccountLabel(it).replace(Regex("\\s*···.*$"), "").replace(Regex("(?i)^co-operative\\b"), "Co-op").trim() }
    return short.mapIndexed { index, name -> if (short.count { it.equals(name, true) } > 1) compactAccountLabel(names[index]) else name }
}

internal fun isMpesaWallet(name: String, type: AccountType): Boolean =
    type == AccountType.MOBILE_WALLET && (name.contains("M-Pesa", true) || name.contains("Mpesa", true)) && !name.contains("KCB", true)

/** Accounts that are opened from the M-Pesa menu. */
internal fun isInsideMpesa(name: String): Boolean = MpesaService.holding(name) != null

/** When the month of [atMs] began in Nairobi. Calendar, because java.time is missing on Android 7. */
internal fun nairobiMonthStart(atMs: Long): Long = Calendar.getInstance(LedgerClock.zone).apply {
    timeInMillis = atMs
    set(Calendar.DAY_OF_MONTH, 1)
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** Money between the person's own accounts, or their salary arriving in one. */
internal data class AccountMove(val id: Long, val salary: Boolean, val fromId: String?, val toId: String?, val payer: String?,
    val amountMinor: Long, val feeMinor: Long, val atMs: Long)

/** Both ends must be confirmed as the person's own. A payee's name is never enough. */
internal fun accountMoves(rows: List<StoredTransaction>, owned: Set<String>): List<AccountMove> = rows.mapNotNull { row ->
    val from = row.accountId?.takeIf { it in owned }
    val to = row.linkedAccountId?.takeIf { it in owned }
    when {
        row.reviewState == "EXCLUDED" || row.reviewState == "NEEDS_REVIEW" || from == null -> null
        row.direction == MoneyDirection.TRANSFER.name && to != null && to != from ->
            AccountMove(row.id, false, from, to, null, row.amountMinor, row.feeMinor, row.occurredAtEpochMs)
        row.direction == MoneyDirection.INCOME.name && (row.category.equals("Salary", true) || row.type.contains("SALARY", true)) ->
            AccountMove(row.id, true, null, from, row.counterparty, row.amountMinor, 0L, row.occurredAtEpochMs)
        else -> null
    }
}.sortedByDescending { it.atMs }

internal data class AccountFlow(val inMinor: Long, val outMinor: Long)

/** What went in and out of one account. A fee leaves the account that sent the money. Null means the sum is too large to trust. */
internal fun accountFlow(rows: List<StoredTransaction>, accountId: String, fromMs: Long, toMs: Long): AccountFlow? {
    val month = rows.filter { it.occurredAtEpochMs in fromMs until toMs &&
        (it.type != MpesaTransactionType.REVERSAL.name || it.relationType == TransactionStore.RELATION_REFUND) }
    val into = month.filter {
        (it.accountId == accountId && (it.direction == MoneyDirection.INCOME.name || it.type == MpesaTransactionType.REVERSAL.name)) ||
            (it.linkedAccountId == accountId && it.accountId != accountId && it.direction == MoneyDirection.TRANSFER.name)
    }
    val out = month.filter { it.accountId == accountId && it.type != MpesaTransactionType.REVERSAL.name &&
        (it.direction == MoneyDirection.EXPENSE.name || it.direction == MoneyDirection.TRANSFER.name || it.isKeptFee) }
    val inMinor = CheckedMoney.orNull { CheckedMoney.sum(into.asSequence().map { it.amountMinor }) } ?: return null
    val outMinor = CheckedMoney.orNull { CheckedMoney.sum(out.asSequence().map {
        CheckedMoney.add(if (it.linkedAccountId == accountId) 0L else it.amountMinor, it.feeMinor) }) } ?: return null
    return AccountFlow(inMinor, outMinor)
}

internal const val SLEEPING_DAYS = 90L
internal data class SleepingAccount(val account: MoneyAccount, val sinceMs: Long)

/**
 * Accounts that had money moving and then went quiet for [SLEEPING_DAYS]. An account PesaTrack never saw move is not
 * called asleep, and savings are left out because they are meant to sit.
 */
internal fun sleepingAccounts(accounts: List<MoneyAccount>, lastMoved: Map<String, Long>, lastBalance: Map<String, Long>,
    stillUsed: Map<String, Long>, nowMs: Long): List<SleepingAccount> = accounts.mapNotNull { account ->
    val moved = lastMoved[account.id]
    if (moved == null || account.id == AccountStore.DEFAULT_MPESA_ID ||
        account.type != AccountType.BANK && account.type != AccountType.MOBILE_WALLET) return@mapNotNull null
    val seen = maxOf(moved, lastBalance[account.id] ?: Long.MIN_VALUE)
    fun quiet(since: Long) = planDay(nowMs) - planDay(since) >= SLEEPING_DAYS
    if (quiet(seen) && stillUsed[account.id]?.let(::quiet) != false) SleepingAccount(account, seen) else null
}

/** What people owe where a balance is known, and how many need checking. */
internal data class OwedTotals(val knownMinor: Long?, val people: Int, val unsure: Int)

internal fun owedTotals(people: List<ReceivablePerson>): OwedTotals {
    val known = people.mapNotNull { it.outstandingMinor }.filter { it > 0L }
    return OwedTotals(if (known.isEmpty()) null else CheckedMoney.orNull { CheckedMoney.sum(known.asSequence()) }, known.size,
        people.count { it.outstandingMinor == null })
}

/** The known total in two parts that add up to it. */
internal data class BalanceSplit(val useMinor: Long, val savedMinor: Long)

/** Null when a part is missing, so a bar is never drawn for a split that is not known or has only one side. */
internal fun balanceSplit(totalMinor: Long, savedMinor: Long?): BalanceSplit? {
    val saved = savedMinor?.takeIf { it > 0L } ?: return null
    val use = CheckedMoney.orNull { CheckedMoney.subtract(totalMinor, saved) }?.takeIf { it > 0L } ?: return null
    return BalanceSplit(use, saved)
}

/** The name on a small card inside M-Pesa, where "M-Shwari Lock Savings" does not fit. */
internal fun insideMpesaName(raw: String): String = shortAccountName(raw).let { it.removePrefix("M-Shwari ").ifBlank { it } }
