package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import android.content.Intent
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.MoneyAccount
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** All names, numbers and amounts here are invented. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class AccountsWaveTest {
    private val day = 86_400_000L
    private val now = 1_798_000_000_000L

    private fun row(id: Long, direction: String, amount: Long, account: String?, linked: String? = null, fee: Long = 0, at: Long = now,
        category: String = "OTHER", review: String = "AUTO_CLASSIFIED", type: String = "SYNTHETIC") = StoredTransaction(id = id, transactionCode = "FAKE$id",
        fingerprint = "synthetic-$id", type = type, amountMinor = amount, feeMinor = fee, balanceMinor = null, counterparty = "Sample payer",
        counterpartyPhone = null, occurredAtText = null, occurredAtEpochMs = at, receivedAtEpochMs = at, sourcePackage = null, sourceKind = "TEST",
        direction = direction, category = category, reviewState = review, ruleId = null, planningMonth = null, reversalOfCode = null,
        accountId = account, linkedAccountId = linked, payCycleId = null, cycleCandidateReason = null, cycleOverride = null)

    private fun line(name: String, type: AccountType, balance: Long?, id: String = name) =
        AccountDisplayLine(name, id, type, balance, PaydayBalanceQuality.OBSERVED, now)

    @Test fun accountsUseTheNamePeopleSay() {
        assertEquals("Equity", shortAccountName("Equity Bank Kenya (•••• 5689)"))
        assertEquals("Co-op", shortAccountName("Co-operative Bank of Kenya"))
        assertEquals("I&M", shortAccountName("I&M Bank Kenya"))
        assertEquals("KCB M-Pesa", shortAccountName("KCB M-Pesa"))
        assertEquals("M-Shwari Lock Savings", shortAccountName("M-Shwari Lock Savings"))
        assertEquals("Co-operative Bank", compactAccountLabel("Co-operative Bank of Kenya"))
    }

    @Test fun onlyTheWalletItselfIsMpesa() {
        assertTrue(isMpesaWallet("M-Pesa ··· 497", AccountType.MOBILE_WALLET))
        assertFalse(isMpesaWallet("KCB M-Pesa", AccountType.MOBILE_WALLET))
        assertFalse(isMpesaWallet("M-Pesa savings", AccountType.SAVINGS))
    }

    @Test fun aMoveNeedsBothEndsToBeTheirs() {
        val owned = setOf("wallet", "bank")
        val moves = accountMoves(listOf(
            row(1, "TRANSFER", 500, "wallet", "bank", fee = 25),
            row(2, "TRANSFER", 700, "wallet", "somebody-else"),
            row(3, "TRANSFER", 700, "wallet", "bank", review = "NEEDS_REVIEW"),
            row(4, "INCOME", 9_000, "bank", category = "SALARY", at = now - day),
            row(5, "INCOME", 100, "bank"),
            row(6, "TRANSFER", 700, "wallet", null),
            row(7, "TRANSFER", 700, "wallet", "bank", review = "EXCLUDED")), owned)
        assertEquals(listOf(1L, 4L), moves.map { it.id })
        assertEquals("wallet" to "bank", moves[0].fromId to moves[0].toId)
        assertEquals(25L, moves[0].feeMinor)
        assertTrue(moves[1].salary)
        assertEquals("bank", moves[1].toId)
        assertEquals("Salary is not money moved between accounts", 500L, movedThisMonth(moves, now))
        assertEquals(0L, movedThisMonth(moves, now + 40 * day))
    }

    @Test fun aMonthStartsAtMidnightInNairobi() {
        fun at(text: String) = java.time.Instant.parse(text).toEpochMilli()
        val december = at("2026-11-30T21:00:00Z")
        assertEquals(december, nairobiMonthStart(december))
        assertEquals(december, nairobiMonthStart(at("2026-12-31T20:59:59Z")))
        assertEquals(at("2026-10-31T21:00:00Z"), nairobiMonthStart(december - 1))
        assertEquals(at("2026-12-31T21:00:00Z"), nairobiMonthStart(at("2026-12-31T21:00:00Z")))
    }

    @Test fun aFeeLeavesTheAccountThatSentTheMoney() {
        val rows = listOf(row(1, "TRANSFER", 1_000, "wallet", "bank", fee = 30), row(2, "INCOME", 400, "wallet"), row(3, "EXPENSE", 200, "wallet", fee = 5),
            row(4, "NEUTRAL", 9_999, "wallet"), row(5, "EXPENSE", 200, "wallet", at = now - 60 * day), row(6, "INCOME", 80, "wallet", type = "REVERSAL"))
        assertEquals(AccountFlow(400, 1_235), accountFlow(rows, "wallet", now - day, now + 1))
        assertEquals(AccountFlow(1_000, 0), accountFlow(rows, "bank", now - day, now + 1))
        assertTrue(AccountFilter.IN.keeps(rows[0], "bank"))
        assertFalse(AccountFilter.IN.keeps(rows[0], "wallet"))
        assertNull(accountFlow(listOf(row(1, "INCOME", Long.MAX_VALUE, "wallet"), row(2, "INCOME", 1, "wallet")), "wallet", 0, now + 1))
    }

    @Test fun onlyAQuietEverydayAccountIsAsleep() {
        fun account(id: String, type: AccountType) = MoneyAccount(id, id, type)
        val bank = account("bank", AccountType.BANK)
        val accounts = listOf(bank, account("savings", AccountType.SAVINGS), account(AccountStore.DEFAULT_MPESA_ID, AccountType.MOBILE_WALLET),
            account("never-seen", AccountType.BANK))
        val old = now - 100 * day
        val moved = mapOf("bank" to old, "savings" to old, AccountStore.DEFAULT_MPESA_ID to old)
        assertEquals(listOf(SleepingAccount(bank, old)), sleepingAccounts(accounts, moved, emptyMap(), emptyMap(), now))
        assertTrue("A newer balance message means it is awake", sleepingAccounts(accounts, moved, mapOf("bank" to now - day), emptyMap(), now).isEmpty())
        assertTrue("One day short is not asleep", sleepingAccounts(accounts, mapOf("bank" to now - 89 * day), emptyMap(), emptyMap(), now).isEmpty())
        assertTrue("I still use it keeps it quiet", sleepingAccounts(accounts, moved, emptyMap(), mapOf("bank" to now - 30 * day), now).isEmpty())
        assertEquals("It asks again after the same wait", 1, sleepingAccounts(accounts, moved, emptyMap(), mapOf("bank" to now - 91 * day), now).size)
    }

    @Test fun stillUsedAndLastMovedAreRead() {
        val context = RuntimeEnvironment.getApplication()
        com.kedevjimmy.pesatrack.ingestion.resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
        val bank = AccountOwnershipConsentStore(context).createOwnedAccount("Sample Bank", AccountType.BANK)
        AccountStore.get(context).updateDetails(bank.id, "SYNTHETIC001", 5_000, System.currentTimeMillis() - day)
        val visibility = BalanceAccountVisibility(context)
        assertTrue(visibility.stillUsed(listOf(bank.id)).isEmpty())
        visibility.markStillUsed(bank.id, now)
        assertEquals(mapOf(bank.id to now), BalanceAccountVisibility(context).stillUsed(listOf(bank.id, "other")))
        assertTrue("It is not put away by answering", visibility.archivedAccountIds().isEmpty())
        assertNull(TransactionStore.get(context).lastMovedAt()[bank.id])
        val entries = EverydayMoneyStore(context)
        val recent = System.currentTimeMillis() - day
        entries.addEntry("invented-1", bank.id, 5_000, recent - day, "Sample shop", TransactionCategory.GROCERIES.name, false)
        entries.addEntry("invented-2", bank.id, 5_000, recent, "Sample shop", TransactionCategory.GROCERIES.name, false)
        assertEquals(recent, TransactionStore.get(context).lastMovedAt()[bank.id])
    }

    @Test fun theBarIsDrawnOnlyWhenBothPartsAreKnownAndAddUp() {
        val split = balanceSplit(2_665_000, 820_000)!!
        assertEquals(BalanceSplit(1_845_000, 820_000), split)
        assertEquals("The two parts are the total", 2_665_000L, split.useMinor + split.savedMinor)
        assertNull("Savings could not be read", balanceSplit(2_665_000, null))
        assertNull("Nothing is saved", balanceSplit(2_665_000, 0))
        assertNull("Everything is saved", balanceSplit(500, 500))
        assertNull("An overdraft elsewhere is not a share", balanceSplit(300, 500))
    }

    @Test fun savingsInsideMpesaUseAShortName() {
        assertEquals("Lock Savings", insideMpesaName("M-Shwari Lock Savings"))
        assertEquals("M-Shwari", insideMpesaName("M-Shwari"))
        assertEquals("KCB M-Pesa", insideMpesaName("KCB M-Pesa"))
    }

    @Test fun onlyKnownDebtsAreAdded() {
        fun person(left: Long?) = ReceivablePerson("p$left", "Sample", null, left, null)
        assertEquals(OwedTotals(700, 2, 1), owedTotals(listOf(person(500), person(200), person(0), person(null))))
        assertEquals(OwedTotals(null, 0, 1), owedTotals(listOf(person(null))))
    }

    @Test fun loanSumsLeaveOutRecordsWhosePaymentChanged() {
        fun event(id: Long, kind: String, amount: Long, active: Boolean = true) = ReceivableEvent(id, "p", kind, amount, now, null, null, active)
        val sums = loanSums(listOf(event(1, PersonalReceivableStore.LENT, 4_000), event(2, PersonalReceivableStore.REPAID, 1_000),
            event(3, PersonalReceivableStore.REPAID, 2_000, active = false)))
        assertEquals(LoanSums(4_000, 1_000), sums)
        assertEquals(0.25f, sums!!.share, 0f)
        assertEquals("Brian", firstName(" Brian Sample "))
    }

    @Test fun theReminderOpensAMessageAndSendsNothing() {
        val intent = reminderIntent("0700000000", "Sasa!")
        assertEquals(Intent.ACTION_SENDTO, intent.action)
        assertEquals("smsto", intent.data?.scheme)
        assertEquals("0700000000", intent.data?.schemeSpecificPart)
        assertEquals("Sasa!", intent.getStringExtra("sms_body"))
        assertEquals("", reminderIntent(null, "Sasa!").data?.schemeSpecificPart)
    }

    @Test fun anOrderIsNeverCountedAsBought() {
        fun event(type: InvestmentEventType, label: String) = ObservedInvestmentEvent(type, label, 10_000_000, null, now)
        val events = listOf(event(InvestmentEventType.ORDER_SUBMITTED, "SCOM"), event(InvestmentEventType.BUY_EXECUTED, "Safaricom PLC"),
            event(InvestmentEventType.SELL_EXECUTED, "SCOM"))
        assertEquals(1, timesBought(events, "SCOM"))
        assertEquals(0, timesBought(events, "KPLC"))
        assertEquals("150", investmentUnits(150_000_000))
        assertEquals("1,204.5", investmentUnits(1_204_500_000))
        assertEquals("0.000001", investmentUnits(1))
        assertEquals(R.string.inv_order, investmentEventLabel(InvestmentEventType.ORDER_SUBMITTED))
    }

    @Test fun aCardNamesTheBankWithoutTheCountry() {
        assertEquals(listOf("M-Pesa", "Equity Bank", "I&M Bank", "Co-op Bank"),
            cardAccountNames(listOf("M-Pesa", "Equity Bank Kenya", "I&M Bank Kenya", "Co-operative Bank of Kenya")))
        assertEquals("Two at one bank stay apart", listOf("Equity Bank ··· 111", "Equity Bank ··· 222"),
            cardAccountNames(listOf("Equity Bank Kenya (•••• 0111)", "Equity Bank Kenya (•••• 0222)")))
    }

    @Test fun usualPaydaysCountDownAndOneConfirmedDayDoesNot() {
        fun at(day: Int) = java.time.Instant.parse("2027-01-%02dT09:00:00Z".format(day)).toEpochMilli()
        val usual = com.kedevjimmy.pesatrack.domain.rules.ExpectedPayWindow(at(24), at(28))
        val waiting = com.kedevjimmy.pesatrack.domain.rules.SalaryStage.WAITING
        assertEquals(23, daysToUsualPayday(usual, waiting, at(1)))
        assertEquals(0, daysToUsualPayday(usual, com.kedevjimmy.pesatrack.domain.rules.SalaryStage.DUE, at(26)))
        assertNull(daysToUsualPayday(usual, com.kedevjimmy.pesatrack.domain.rules.SalaryStage.LATE, at(30)))
        assertNull(daysToUsualPayday(com.kedevjimmy.pesatrack.domain.rules.ExpectedPayWindow(at(25), at(25)), waiting, at(1)))
    }
}
