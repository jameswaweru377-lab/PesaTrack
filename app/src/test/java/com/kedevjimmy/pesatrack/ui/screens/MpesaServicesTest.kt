package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialAccountNature
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialProviderRegistry
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.FinancialInstitutionDirectory
import com.kedevjimmy.pesatrack.domain.model.MpesaService
import com.kedevjimmy.pesatrack.domain.model.MpesaServiceKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** All names and amounts here are invented. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class MpesaServicesTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Before fun fresh() {
        com.kedevjimmy.pesatrack.ingestion.resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
        context.getSharedPreferences("mpesa_services", 0).edit().clear().commit()
    }

    private fun payment(id: Long, name: String?) = StoredTransaction(id = id, transactionCode = "FAKE$id", fingerprint = "synthetic-$id",
        type = "PAYBILL", amountMinor = 100, feeMinor = 0, balanceMinor = null, counterparty = name, counterpartyPhone = null, occurredAtText = null,
        occurredAtEpochMs = id, receivedAtEpochMs = id, sourcePackage = null, sourceKind = "TEST", direction = "EXPENSE", category = "OTHER",
        reviewState = "AUTO_CLASSIFIED", ruleId = null, planningMonth = null, reversalOfCode = null, accountId = "wallet", linkedAccountId = null,
        payCycleId = null, cycleCandidateReason = null, cycleOverride = null)

    @Test fun everyServiceThatIsSavedHasTheRightKindOfAccount() {
        MpesaService.entries.forEach { service ->
            val references = service.providerKeys.map { checkNotNull(FinancialProviderRegistry.referenceForProviderKey(it)) }
            when (service.kind) {
                MpesaServiceKind.MONEY -> assertTrue(service.title, references.isNotEmpty() && references.all {
                    it.nature == FinancialAccountNature.ASSET && it.accountTypeHint == AccountType.SAVINGS })
                MpesaServiceKind.DEBT -> assertTrue(service.title, references.single().nature == FinancialAccountNature.LIABILITY)
                else -> assertTrue("${service.title} holds no money", references.isEmpty())
            }
        }
        assertEquals("Saved ids stay different", MpesaService.entries.size, MpesaService.entries.map { it.id }.toSet().size)
    }

    @Test fun messagesAreStillReadAsBefore() {
        listOf("Ziidi", "Ziidi Shariah", "Ziidi Trader", "Mali", "Pochi la Biashara", "Faraja").forEach {
            assertNull(it, FinancialProviderRegistry.resolveAccount(it).providerKey)
        }
        assertTrue(FinancialInstitutionDirectory.options.none { it.reference.providerKey == "SAFARICOM_ZIIDI" })
    }

    @Test fun onlyAWholeNameIsInsideMpesa() {
        assertEquals(MpesaService.ZIIDI, MpesaService.holding("Ziidi"))
        assertEquals(MpesaService.ZIIDI_SHARIAH, MpesaService.holding("Ziidi Shariah"))
        assertEquals(MpesaService.MSHWARI, MpesaService.holding("M-Shwari Lock Savings"))
        listOf("Malindi Sacco", "M-Pesa", "Ziidi Trader", "Ratiba", "Equity Bank Kenya").forEach { assertNull(it, MpesaService.holding(it)) }
    }

    @Test fun itAsksOnlyAboutAClearNameNotYetAnswered() {
        val rows = listOf(payment(1, "ZIIDI MMF"), payment(2, "Ziidi"), payment(3, "Ziidi Trader"), payment(4, "Pochi la Biashara - Vendor"),
            payment(5, "Faraja Sample"), payment(6, "Mali Sample"), payment(7, null), payment(8, "Ziidiana Shop"))
        assertEquals(MpesaService.ZIIDI to 2, mpesaServiceToAsk(rows, MpesaServicesState()))
        assertEquals(MpesaService.ZIIDI_TRADER to 1, mpesaServiceToAsk(rows, MpesaServicesState(notMine = setOf(MpesaService.ZIIDI))))
        assertNull(mpesaServiceToAsk(rows, MpesaServicesState(accounts = mapOf(MpesaService.ZIIDI to "a"), chosen = setOf(MpesaService.ZIIDI_TRADER))))
        assertNull(mpesaServiceToAsk(rows.drop(3), MpesaServicesState()))
    }

    @Test fun addingAFundSavesOneAccountAndNoSpendingOrIncome() = runBlocking {
        assertTrue(readMpesaServices(context).accounts.isEmpty())
        assertTrue(saveMpesaService(context, MpesaService.ZIIDI, true, 250_000))
        assertTrue(saveMpesaService(context, MpesaService.ZIIDI, true, null))
        val id = checkNotNull(readMpesaServices(context).accounts[MpesaService.ZIIDI])
        val account = AccountStore.get(context).listAccounts(true).single { it.name == "Ziidi" }
        assertEquals(id, account.id)
        val balance = PaydaySnapshotStore.get(context).currentAccountSnapshot(account)
        assertEquals(250_000L, balance.balanceMinor)
        assertEquals("Not offered as money to spend", PaydaySpendability.PROTECTED, balance.spendability)
        assertTrue(TransactionStore.get(context).recent(10).isEmpty())
    }

    @Test fun aServiceThatIsNotMineIsTakenOffAndNotAskedAboutAgain() = runBlocking {
        saveMpesaService(context, MpesaService.ZIIDI, true, null)
        saveMpesaService(context, MpesaService.ZIIDI, false, null)
        val state = readMpesaServices(context)
        assertTrue(MpesaService.ZIIDI !in state.added)
        assertNull(mpesaServiceToAsk(listOf(payment(1, "Ziidi")), state))
        assertTrue(AccountStore.get(context).listAccounts(true).none { it.name == "Ziidi" })
        saveMpesaService(context, MpesaService.ZIIDI, true, null)
        assertTrue(MpesaService.ZIIDI in readMpesaServices(context).added)
        assertTrue(readMpesaServices(context).notMine.isEmpty())
    }

    @Test fun helpersAndSharesNeverBecomeAccounts() = runBlocking {
        val before = AccountStore.get(context).listAccounts(false).map { it.id }.toSet()
        listOf(MpesaService.RATIBA, MpesaService.ZIIDI_TRADER, MpesaService.FARAJA).forEach { saveMpesaService(context, it, true, null) }
        assertEquals(setOf(MpesaService.RATIBA, MpesaService.ZIIDI_TRADER, MpesaService.FARAJA), readMpesaServices(context).added)
        assertEquals(before, AccountStore.get(context).listAccounts(false).map { it.id }.toSet())
        assertTrue("No amount was given, so no debt is made up", readMpesaServices(context).debts.isEmpty())
        saveMpesaService(context, MpesaService.RATIBA, false, null)
        assertFalse(MpesaService.RATIBA in readMpesaServices(context).added)
    }

    @Test fun whatIsOwedGoesToDebtsOnly() = runBlocking {
        saveMpesaService(context, MpesaService.FARAJA, true, 90_000)
        assertEquals(90_000L, readMpesaServices(context).debts[MpesaService.FARAJA]?.outstandingMinor)
        assertTrue(TransactionStore.get(context).recent(10).isEmpty())
    }

    @Test fun anUnknownSavedServiceIsIgnored() {
        context.getSharedPreferences("mpesa_services", 0).edit().putStringSet("chosen", setOf("from_a_newer_app", "ratiba")).commit()
        assertEquals(setOf(MpesaService.RATIBA), MpesaServiceChoices(context).chosen())
        assertTrue("A backup carries these choices", com.kedevjimmy.pesatrack.security.BackupPreferences.allowed("mpesa_services"))
    }
}
