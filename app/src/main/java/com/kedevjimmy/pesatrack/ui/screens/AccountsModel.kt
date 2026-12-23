package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import java.util.Calendar
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.ReceivablePerson
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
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

internal fun isMpesaWallet(name: String, type: AccountType): Boolean =
    type == AccountType.MOBILE_WALLET && (name.contains("M-Pesa", true) || name.contains("Mpesa", true)) && !name.contains("KCB", true)

/** Accounts that are opened from the M-Pesa menu. */
internal fun isInsideMpesa(name: String): Boolean = MpesaService.holding(name) != null

internal enum class StreetKind { KIOSK, TOWER, HOUSE, JAR }
internal data class StreetStop(val kind: StreetKind, val name: String, val balanceMinor: Long?, val accountId: String?, val asleep: Boolean)

/** M-Pesa first, then the others by balance, then one jar for all savings. The jar has an amount only when every saving does. */
internal fun accountStreet(lines: List<AccountDisplayLine>, asleep: Set<String>, savingsName: String): List<StreetStop> {
    // Cash is in the pocket, not in a building.
    val (savings, everyday) = lines.filter { it.type != AccountType.CASH }.partition { it.type == AccountType.SAVINGS || isInsideMpesa(it.name) }
    val (mpesa, others) = everyday.partition { isMpesaWallet(it.name, it.type) }
    val sorted = others.sortedByDescending { it.balanceMinor ?: Long.MIN_VALUE }
    return mpesa.map { StreetStop(StreetKind.KIOSK, shortAccountName(it.name), it.balanceMinor, it.accountId, false) } +
        sorted.mapIndexed { index, line ->
            val sleeping = line.accountId in asleep
            StreetStop(if (index == 0 && !sleeping) StreetKind.TOWER else StreetKind.HOUSE, shortAccountName(line.name), line.balanceMinor,
                line.accountId, sleeping)
        } + if (savings.isEmpty()) emptyList() else listOf(StreetStop(StreetKind.JAR, savingsName,
            if (savings.any { it.balanceMinor == null }) null
            else CheckedMoney.orNull { CheckedMoney.sum(savings.asSequence().map { it.balanceMinor ?: 0L }) },
            savings.singleOrNull()?.accountId, false))
}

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
    val month = rows.filter { it.occurredAtEpochMs in fromMs until toMs && it.type != MpesaTransactionType.REVERSAL.name }
    val into = month.filter {
        (it.accountId == accountId && it.direction == MoneyDirection.INCOME.name) ||
            (it.linkedAccountId == accountId && it.accountId != accountId && it.direction == MoneyDirection.TRANSFER.name)
    }
    val out = month.filter { it.accountId == accountId &&
        (it.direction == MoneyDirection.EXPENSE.name || it.direction == MoneyDirection.TRANSFER.name) }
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

/** From -1, all owed to the person, to 1, all owed by them. */
internal fun debtTilt(oweMinor: Long, owedMinor: Long): Float {
    val heavier = maxOf(oweMinor, owedMinor)
    return if (heavier <= 0L) 0f else ((oweMinor.toDouble() - owedMinor.toDouble()) / heavier).toFloat().coerceIn(-1f, 1f)
}

/** One to five coins, so a small debt still shows. */
internal fun debtCoins(minor: Long, otherMinor: Long): Int =
    if (minor <= 0L) 0 else kotlin.math.ceil(minor.toDouble() / maxOf(minor, otherMinor) * 5).toInt().coerceIn(1, 5)
