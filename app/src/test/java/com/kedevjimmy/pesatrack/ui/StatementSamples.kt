package com.kedevjimmy.pesatrack.ui

import android.content.Context
import com.kedevjimmy.pesatrack.data.local.AccountOwnershipConsentStore
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.StatementAccountConsentReader
import com.kedevjimmy.pesatrack.data.local.StatementActivityStore
import com.kedevjimmy.pesatrack.data.local.StatementBankArchiveStore
import com.kedevjimmy.pesatrack.domain.everyday.StatementActivityLine
import com.kedevjimmy.pesatrack.domain.everyday.StatementActivityProof
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import com.kedevjimmy.pesatrack.domain.statements.StatementAdmissionResult
import com.kedevjimmy.pesatrack.domain.statements.StatementBankAdmission
import com.kedevjimmy.pesatrack.domain.statements.StatementDocumentAssurance
import com.kedevjimmy.pesatrack.domain.statements.StatementDocumentProof
import com.kedevjimmy.pesatrack.domain.statements.StatementPrintedTotal
import com.kedevjimmy.pesatrack.domain.statements.StatementSourceProfileRegistry
import com.kedevjimmy.pesatrack.domain.statements.StatementTablePage
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import java.util.Calendar
import java.util.Locale

/** Invented statements for 2026. No real person, shop, number or amount. */
internal class StatementSamples(private val context: Context) {
    val wallet = owned("Sample M-Pesa", AccountType.MOBILE_WALLET, "0700000000")
    val bank by lazy { owned("Sample Equity", AccountType.BANK, "001234567890") }

    private fun owned(name: String, type: AccountType, number: String) = AccountOwnershipConsentStore(context).createOwnedAccount(name, type)
        .also { AccountStore.get(context).updateDetails(it.id, number, null) }

    fun at(month: Int, day: Int, hour: Int = 10): Long = Calendar.getInstance(LedgerClock.zone).apply { clear(); set(2026, month - 1, day, hour, 0) }.timeInMillis

    data class Row(val day: Int, val text: String, val shillings: Long)

    /** A month of rows. Money in is above zero. */
    fun month(month: Int): List<Row> = listOf(
        Row(1, "Salary from SAMPLE EMPLOYER", 82_000), Row(2, "Pay Bill to SAMPLE HOMES", -12_000L), Row(3, "Pay Bill Charge", -60),
        Row(4, "Merchant Payment to 654321 - SAMPLE MART", -(3_100L + month * 150)), Row(6, "Customer Transfer to - ASHA SAMPLE", -(2_000L + month * 300)),
        Row(9, "Merchant Payment to SAMPLE FUNDIS", -(900L * month)), Row(12, "KPLC PREPAID", -1_500), Row(14, "NAIVAS SAMPLE", -(4_000L + month * 200)),
        Row(18, "OWN ACCOUNT transfer", -5_000), Row(20, "FUNDS CHARGE WITHDRAWAL CHARGE", -35), Row(24, "Merchant Payment to SAMPLE FURNITURE", if (month == 9) -21_000 else -1_200)
    )

    fun lines(months: Iterable<Int>): List<StatementActivityLine> {
        var balance = 500_000_00L
        val rows = months.sorted().flatMap { month -> month(month).map { month to it } }.map { (month, row) ->
            balance += row.shillings * 100
            Triple(at(month, row.day), row, balance)
        }.reversed()
        return rows.mapIndexed { index, (time, row, after) ->
            StatementActivityLine(index / 40 + 1, index % 40 + 1, code(time), time, row.text, maxOf(0L, row.shillings) * 100, maxOf(0L, -row.shillings) * 100, after)
        }
    }

    /** The same moment always gets the same code, so two papers agree about one payment. */
    private fun code(time: Long) = "SM" + java.lang.Long.toString(time / 1000, 36).uppercase(Locale.ROOT).padStart(8, '0')

    fun saveMpesa(months: Iterable<Int>, proved: Boolean = true, lines: List<StatementActivityLine> = lines(months)): String =
        StatementActivityStore(context).save(wallet.id, lines, StatementActivityProof(lines.size, lines.count { !it.informational }, proved)).batchId

    fun saveBank(limited: Boolean = false, rows: List<Row> = listOf(Row(3, "Sample deposit", 30_000), Row(8, "SAMPLE SCHOOL", -18_000), Row(15, "SAMPLE GARAGE", -6_500), Row(21, "ATM SAMPLE", -4_000)), month: Int = 9) {
        val profile = StatementSourceProfileRegistry.forProvider("KENYAN_BANK_EQUITY")!!
        fun money(shillings: Long) = KesMoneyFormat.number(shillings * 100).let { if ('.' in it) it else "$it.00" }
        var balance = 10_000L
        val cells = rows.mapIndexed { index, row ->
            balance += row.shillings
            listOf(row.text, "SAMPLE%05d".format(index), "%02d/%02d/2026".format(row.day, month), if (row.shillings > 0) money(row.shillings) else "", if (row.shillings < 0) money(-row.shillings) else "", money(balance))
        }
        val pages = listOf(StatementTablePage(1, listOf("Transaction Details", "Payment reference", "Date", "Credit", "Debit", "Balance"), cells))
        val proof = StatementDocumentProof(profile.providerKey, "001234567890", "KES", "PDF", true, 1, emptyMap(),
            StatementPrintedTotal(-rows.filter { it.shillings < 0 }.sumOf { it.shillings } * 100, rows.filter { it.shillings > 0 }.sumOf { it.shillings } * 100), null,
            if (limited) StatementDocumentAssurance.GRAND_TOTAL_AND_CHAIN_ONLY else StatementDocumentAssurance.VERIFIED_DERIVED_OPENING, if (limited) null else balance * 100)
        val account = bank.let { own -> AccountStore.get(context).listAccounts().first { it.id == own.id } }
        val admitted = StatementBankAdmission.verify(profile, account, StatementAccountConsentReader(context).confirmedAccountIds(), profile.providerKey, proof, pages)
        StatementBankArchiveStore(context).save(admitted as? StatementAdmissionResult.Accepted ?: error("$admitted"), pages)
    }
}
