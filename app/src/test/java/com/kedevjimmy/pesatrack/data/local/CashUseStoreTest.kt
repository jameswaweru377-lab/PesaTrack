package com.kedevjimmy.pesatrack.data.local

import android.app.Application
import android.content.ContentValues
import android.content.Context
import com.kedevjimmy.pesatrack.domain.everyday.MoneyPart
import com.kedevjimmy.pesatrack.ingestion.resetIngestionStores
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Withdrawn cash stays the person's until they say what it paid for. Every amount here is made up. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class CashUseStoreTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val db get() = PesaTrackDatabase.get(context).writableDatabase
    private val store get() = CashUseStore(context)
    private val money get() = EverydayMoneyStore(context)
    private val now = System.currentTimeMillis() - 86_400_000L

    @Before fun fresh() { resetIngestionStores(); context.deleteDatabase("pesatrack.db") }
    @After fun clean() = resetIngestionStores()

    private fun row(name: String, more: ContentValues.() -> Unit = {}): Long = db.insertOrThrow("transactions", null, ContentValues().apply {
        put("fingerprint", name); put("transaction_code", name); put("type", "WITHDRAWAL"); put("amount_minor", 500_000L); put("fee_minor", 6_900L)
        put("counterparty", "Sample Agent"); put("occurred_at_epoch_ms", now); put("received_at_epoch_ms", now); put("created_at_epoch_ms", now)
        put("source_kind", "live_sms"); put("direction", "TRANSFER"); put("category", "TRANSFER"); put("review_state", "AUTO_CLASSIFIED")
        put("account_id", AccountStore.DEFAULT_MPESA_ID); put("linked_account_id", AccountStore.DEFAULT_CASH_ID); more()
    })
    private fun use(from: Long, minor: Long, token: String = "use-$minor", group: String = "SHOPPING", at: Long = now, account: String = AccountStore.DEFAULT_CASH_ID) =
        money.addEntry(token, account, minor, at, "Sample chair", group, false, from)
    private fun refused(action: () -> Unit) { assertTrue("Should have been refused", runCatching(action).isFailure) }
    private fun count(table: String) = db.rawQuery("SELECT COUNT(*) FROM $table", null).use { it.moveToFirst(); it.getInt(0) }
    private fun spending() = PeriodSpending.from(TransactionStore.get(context).transactionsBetween(0L, Long.MAX_VALUE), { null }, { 0L })!!.expenses

    @Test fun onlyWhatTheCashPaidForIsSpendingAndTheRestIsStillCash() {
        val id = row("SAMPLECASH1")
        assertEquals(0L, spending())
        assertEquals(500_000L, store.cashFrom(id)!!.leftMinor)
        assertTrue(use(id, 420_000L)); assertTrue(use(id, 30_000L, group = "TRANSPORT"))
        val cash = store.cashFrom(id)!!
        assertEquals(listOf(420_000L, 30_000L), cash.uses.map { it.amountMinor })
        assertEquals(50_000L, cash.leftMinor)
        assertEquals(450_000L, spending())
        assertEquals(mapOf(id to 50_000L), store.leftByWithdrawal())
        // The withdrawal itself has not changed.
        val withdrawal = TransactionStore.get(context).getById(id)!!
        assertEquals(listOf("TRANSFER", "500000", "6900"), listOf(withdrawal.direction, "${withdrawal.amountMinor}", "${withdrawal.feeMinor}"))
        assertEquals(id, store.withdrawalOf(cash.uses.first().id))
    }

    @Test fun usesCanNeverAddUpToMoreThanTheWithdrawalAndARefusalSavesNothing() {
        val id = row("SAMPLECASH1")
        refused { use(id, 500_001L) }
        assertEquals(1, count("transactions")); assertEquals(0, count("cash_uses")); assertEquals(0, count("evidence_observations"))
        assertTrue(use(id, 500_000L))
        refused { use(id, 1L) }
        assertEquals(0L, store.cashFrom(id)!!.leftMinor)
        assertTrue(store.withCashLeft().isEmpty())
    }

    @Test fun savingTheSameAnswerTwiceCountsItOnce() {
        val id = row("SAMPLECASH1")
        assertTrue(use(id, 100_000L, "same")); assertEquals(false, use(id, 100_000L, "same"))
        assertEquals(100_000L, spending())
    }

    @Test fun onlyMoneyThatBecameCashCanBeExplained() {
        val saved = row("SAMPLESAVE") { put("linked_account_id", "account-sample") }
        val paid = row("SAMPLEPAID") { put("direction", "EXPENSE"); putNull("linked_account_id") }
        val unsure = row("SAMPLEUNSURE") { put("review_state", "NEEDS_REVIEW") }
        val back = row("SAMPLEBACK")
        row("SAMPLEREV") { put("type", "REVERSAL"); put("reversal_of_code", "SAMPLEBACK"); put("direction", "INCOME"); putNull("linked_account_id") }
        listOf(saved, paid, unsure, back, 999L).forEach { assertNull(store.cashFrom(it)); refused { use(it, 1_000L, "no-$it") } }
        assertEquals(0, count("cash_uses"))
    }

    @Test fun onlyCashSpentAfterTheWithdrawalCanComeFromIt() {
        val id = row("SAMPLECASH1")
        refused { use(id, 1_000L, at = now - 1L) }
        db.insertOrThrow("money_accounts", null, ContentValues().apply {
            db.rawQuery("SELECT * FROM money_accounts WHERE id='account-cash'", null).use { c -> c.moveToFirst(); android.database.DatabaseUtils.cursorRowToContentValues(c, this) }
            put("id", "account-tin"); put("name", "Sample tin")
        })
        refused { use(id, 1_000L, account = "account-tin") }
        refused { money.addEntry("income", AccountStore.DEFAULT_CASH_ID, 1_000L, now, "Sample", "INCOME", true, id) }
        assertEquals(1, count("transactions"))
    }

    @Test fun aUseCanBeChangedKeepingItsPlaceAndNeverPastWhatWasWithdrawn() {
        val id = row("SAMPLECASH1"); use(id, 420_000L)
        val use = store.cashFrom(id)!!.uses.single().id
        TransactionAnnotationStore.get(context).saveNote(use, "Sample note")
        money.changeCashUse(use, 450_000L, now + 1_000L, "Sample table", "GROCERIES")
        val after = store.cashFrom(id)!!.uses.single()
        assertEquals(listOf(use, 450_000L, now + 1_000L, "Sample table", "GROCERIES"), listOf(after.id, after.amountMinor, after.occurredAtEpochMs, after.counterparty, after.category))
        assertEquals(50_000L, store.cashFrom(id)!!.leftMinor)
        assertEquals("Sample note", TransactionAnnotationStore.get(context).get(use).note)
        assertEquals(listOf(false), EvidenceJournalStore.sourcesFor(context, use).map { it.needsReview })
        refused { money.changeCashUse(use, 500_001L, now, "Sample table", "GROCERIES") }
        refused { money.changeCashUse(use, 1_000L, now - 1L, "Sample table", "GROCERIES") }
        assertEquals(after, store.cashFrom(id)!!.uses.single())
        assertEquals(450_000L, spending())
    }

    @Test fun removingAUseGivesTheCashBackAndOtherPaymentsAreNeverRemoved() {
        val id = row("SAMPLECASH1"); use(id, 420_000L)
        money.addEntry("plain", AccountStore.DEFAULT_CASH_ID, 7_000L, now, "Sample tea", "GROCERIES", false)
        val plain = TransactionStore.get(context).transactionsBetween(0L, Long.MAX_VALUE).single { it.amountMinor == 7_000L }.id
        listOf(id, plain).forEach { refused { store.remove(it) } }
        store.remove(store.cashFrom(id)!!.uses.single().id)
        assertEquals(500_000L, store.cashFrom(id)!!.leftMinor)
        assertEquals(7_000L, spending()); assertEquals(0, count("cash_uses"))
    }

    @Test fun aSplitUseIsNotChangedOrRemovedUnderneathItsSplit() {
        val id = row("SAMPLECASH1"); use(id, 420_000L)
        val use = store.cashFrom(id)!!.uses.single().id
        money.split(use, listOf(MoneyPart("SHOPPING", 400_000L), MoneyPart("GROCERIES", 20_000L)))
        refused { store.remove(use) }; refused { money.changeCashUse(use, 1_000L, now, "Sample", "SHOPPING") }
        assertEquals(420_000L, store.cashFrom(id)!!.usedMinor)
    }

    @Test fun aUseLeftOutOfTheTotalsHasUsedNoCash() {
        val id = row("SAMPLECASH1"); use(id, 420_000L)
        TransactionStore.get(context).excludeFromBudget(store.cashFrom(id)!!.uses.single().id)
        assertEquals(500_000L, store.cashFrom(id)!!.leftMinor)
        assertTrue(store.leftByWithdrawal().isEmpty())
    }

    @Test fun aKnownCashBalanceRisesOnceAndFallsOnceForEachUse() {
        db.execSQL("UPDATE money_accounts SET opening_balance_minor = 10000, opening_balance_as_of_epoch_ms = ${now - 1_000L} WHERE id = 'account-cash'")
        fun balance() = PaydaySnapshotStore.get(context).currentAccountSnapshot(AccountStore.get(context).listAccounts().single { it.id == AccountStore.DEFAULT_CASH_ID }).balanceMinor
        val id = row("SAMPLECASH1")
        assertEquals(510_000L, balance())
        use(id, 420_000L)
        assertEquals(90_000L, balance())
    }

    @Test fun aBackupBringsBackWhichWithdrawalPaid() {
        val id = row("SAMPLECASH1"); use(id, 420_000L)
        val before = store.cashFrom(id)!!
        val manager = com.kedevjimmy.pesatrack.security.PesaBackupManager(context)
        val backup = manager.exportEncryptedBytes("invented-cash-backup-secret")
        db.delete("transactions", null, null); assertEquals(0, count("cash_uses"))
        // Here the journal starts in memory; a phone keeps it in a file, which a restore insists on.
        db.rawQuery("PRAGMA journal_mode=DELETE", null).use { it.moveToFirst() }
        manager.restoreEncryptedBytes(backup, "invented-cash-backup-secret")
        assertEquals(before, store.cashFrom(id))
        assertEquals(80_000L, store.cashFrom(id)!!.leftMinor)
    }

    @Test fun anOlderPhoneGetsTheNewTableAndKeepsEveryRecord() {
        val id = row("SAMPLECASH1")
        db.execSQL("DROP TRIGGER trg_delete_cash_uses"); db.execSQL("DROP TABLE cash_uses"); db.version = 41
        resetIngestionStores()
        assertEquals(42, db.version)
        assertEquals(500_000L, store.cashFrom(id)!!.leftMinor)
        assertTrue(use(id, 420_000L)); assertEquals(80_000L, store.cashFrom(id)!!.leftMinor)
        db.delete("transactions", "id = ?", arrayOf("$id"))
        assertEquals(0, count("cash_uses"))
    }
}
