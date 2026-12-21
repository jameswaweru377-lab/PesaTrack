package com.kedevjimmy.pesatrack.ingestion

import android.app.Application
import android.content.Context
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.kedevjimmy.pesatrack.data.local.FinancialUnderstandingStore
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.AccountOwnershipConsentStore
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.ingestion.TransactionDateResolver
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialMessageInterpreter
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialProviderRegistry
import com.kedevjimmy.pesatrack.domain.interpretation.PaymentEventFact
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class DirectedOwnedWalletPaymentIntegrationTest {
    private lateinit var context: Context
    private val full = "equity_transfer_mpesa_reference"
    private val noPhone = "equity_transfer_long_currency_wording"
    private val savedWalletPhone = "+254700000001"
    private val receivedAt = 1_790_000_000_000L

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()
        resetCachedStores()
        PesaTrackDatabase.resetForTests()
        context.deleteDatabase("pesatrack.db")
    }

    @After
    fun cleanup() {
        resetCachedStores()
        PesaTrackDatabase.resetForTests()
        context.deleteDatabase("pesatrack.db")
    }

    private fun resetCachedStores() {
        // Robolectric shares these static caches across test classes, even when
        // it replaces the Application and the disposable database underneath them.
        for (type in listOf(FinancialUnderstandingStore::class.java, FinancialMessageIngestionCoordinator::class.java)) {
            type.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        }
    }

    @Test
    fun archivedSamplesUseOneIsolatedLedger() {
        // Keep the process-wide coordinator/store singletons on one test
        // database handle. Each case rolls back independently.
        isolated(::newlyObservedExactRecipientCreatesOneOwnedTransferAndReimportDoesNotDuplicateIt)
        isolated(::otherwiseIdenticalPaymentToADifferentFullPhoneDoesNotBecomeOwned)
        isolated(::missingRecipientPhoneCannotPromoteAPaymentEvenWithBothRefs)
        isolated(::existingOrdinaryPaymentIsNotRetrospectivelyPromotedWhenWalletIsLaterConfirmed)
        isolated(::archivedImMerchantPaymentDoesNotBecomeAnOwnedWalletTransfer)
        isolated(::alreadyPostedCanonicalReceiptIsNotRewrittenOrDuplicated)
        isolated(::conflictingExactWalletReferenceRemainsInReview)
        isolated(::matchingAmountAndReferenceOnWrongAccountRemainsInReview)
        isolated(::alreadyPostedTransferIsNotDuplicatedByOrdinaryWalletReceipt)
        isolated { pairedGenericReceiptDoesNotPostPrincipalTwice(bankFirst = true) }
        isolated { pairedGenericReceiptDoesNotPostPrincipalTwice(bankFirst = false) }
    }

    private fun isolated(test: () -> Unit) {
        val database = PesaTrackDatabase.get(context).writableDatabase
        database.beginTransaction()
        try { test() } finally { database.endTransaction() }
    }

    private fun newlyObservedExactRecipientCreatesOneOwnedTransferAndReimportDoesNotDuplicateIt() {
        val bank = confirmBank()
        val wallet = confirmWallet(savedWalletPhone)
        val message = fixture(3, full)
        val parsed = FinancialMessageInterpreter.interpret(message["title"].asString, message["body"].asString,
            sourceKind = HistoricalSmsImporter.SOURCE_HISTORICAL_FINANCIAL_MESSAGE)
        val payment = parsed.events.single() as PaymentEventFact
        val routed = FinancialTransferRecipientRouting(context)
        val shape = checkNotNull(DirectedWalletPaymentEvidence.candidate(payment, parsed))
        val understanding = FinancialUnderstandingStore.get(context)
        assertNotNull("Both accounts: " + AccountStore.get(context).listAccounts().map {
            listOf(it.type, FinancialProviderRegistry.resolveAccount(it.name).providerKey,
                it.identifier == savedWalletPhone, it.id in AccountOwnershipConsentStore(context).confirmedRevisions().keys)
        } + "; mapped source=" + (understanding.entityByKey(payment.source.entityKey)?.confirmedAccountId == bank) +
            "; mapped destination=" + (understanding.entityByKey(shape.transfer.destination.entityKey)?.confirmedAccountId == wallet) +
            "; canApply=" + routed.canApply(shape.transfer, bank, wallet, directedPayment = true),
            routed.directedWalletPayment(payment, parsed, HistoricalSmsImporter.SOURCE_HISTORICAL_FINANCIAL_MESSAGE, null))
        ingest(message)
        val applied = row()
        assertEquals("TRANSFER", applied.direction)
        assertEquals(bank, applied.accountId)
        assertEquals(wallet, applied.linkedAccountId)
        assertEquals(2_000_000L, applied.amount)
        assertEquals(0L, applied.fee)
        ingest(message)
        assertEquals(applied, row())
    }

    private fun otherwiseIdenticalPaymentToADifferentFullPhoneDoesNotBecomeOwned() {
        confirmBank()
        confirmWallet("+254700000002")
        ingest(fixture(3, full))
        val row = row()
        assertNotEquals("TRANSFER", row.direction)
        assertNull(row.linkedAccountId)
    }

    private fun missingRecipientPhoneCannotPromoteAPaymentEvenWithBothRefs() {
        confirmBank()
        confirmWallet(savedWalletPhone)
        ingest(fixture(3, noPhone))
        val row = row()
        assertNotEquals("TRANSFER", row.direction)
        assertNull(row.linkedAccountId)
    }

    private fun existingOrdinaryPaymentIsNotRetrospectivelyPromotedWhenWalletIsLaterConfirmed() {
        confirmBank()
        val message = fixture(3, full)
        ingest(message)
        val old = row()
        assertNotEquals("TRANSFER", old.direction)
        confirmWallet(savedWalletPhone)
        ingest(message)
        assertEquals(old, row())
    }

    private fun archivedImMerchantPaymentDoesNotBecomeAnOwnedWalletTransfer() {
        val message = fixture(4, "iandm_paid_to_public_template")
        val event = FinancialMessageInterpreter.interpret(message["title"].asString, message["body"].asString)
            .events.single() as PaymentEventFact
        assertNotNull(FinancialUnderstandingStore.get(context).setInstitutionOwned(event.source))
        confirmWallet(savedWalletPhone)
        ingest(message)
        assertNotEquals("TRANSFER", row().direction)
        assertNull(row().linkedAccountId)
    }

    private fun conflictingExactWalletReferenceRemainsInReview() {
        confirmBank()
        confirmWallet(savedWalletPhone)
        val bank = fixture(3, full)
        val conflictingReceipt = ordinaryWalletReceipt(bank).apply {
            addProperty("body", get("body").asString.replace("20,000.00", "21,000.00"))
        }
        ingest(conflictingReceipt)
        assertEquals(2_100_000L, row().amount)
        val saved = ledgerState()

        ingest(bank)
        ingest(bank)
        assertEquals("No prior movement may be changed or duplicated", saved, ledgerState())
        assertEquals(1, postedMovementCount())
        assertOneUnlinkedPendingBankNotice()
    }

    private fun matchingAmountAndReferenceOnWrongAccountRemainsInReview() {
        val bankAccountId = confirmBank()
        confirmWallet(savedWalletPhone)
        val bank = fixture(3, full)
        ingest(ordinaryWalletReceipt(bank))
        val prior = row()
        assertNotEquals(bankAccountId, prior.accountId)
        // Deliberately place the same reference and amount on an unrelated ledger account.
        PesaTrackDatabase.get(context).writableDatabase.execSQL(
            "UPDATE transactions SET account_id = ? WHERE id = ?", arrayOf<Any>(bankAccountId, prior.id)
        )
        val saved = ledgerState()
        ingest(bank)
        assertEquals(saved, ledgerState())
        assertEquals(1, postedMovementCount())
        assertOneUnlinkedPendingBankNotice()
    }

    private fun assertOneUnlinkedPendingBankNotice() {
        val db = PesaTrackDatabase.get(context).readableDatabase
        db.rawQuery(
            "SELECT amount_minor, linked_transaction_id FROM financial_events " +
                "WHERE event_type = 'TRANSFER' AND status = 'PENDING_REVIEW'",
            null
        ).use { cursor ->
            assertEquals("Conflicting bank notice is kept once for review", 1, cursor.count)
            check(cursor.moveToFirst())
            assertEquals(2_000_000L, cursor.getLong(0))
            assertTrue("Do not link an unrelated prior movement", cursor.isNull(1))
        }
    }
    private fun alreadyPostedCanonicalReceiptIsNotRewrittenOrDuplicated() {
        confirmBank()
        confirmWallet(savedWalletPhone)
        val bank = fixture(3, full)
        val receipt = ordinaryWalletReceipt(bank)
        ingest(receipt)
        val prior = row()
        assertEquals(2_000_000L, prior.amount)
        assertNotEquals("TRANSFER", prior.direction)
        val saved = ledgerState()
        ingest(bank)
        assertEquals(prior, row())
        assertEquals("The bank notice does not rewrite any stored transaction fields", saved, ledgerState())
        assertEquals(0L, TransactionStore.get(context)
            .activitySnapshotBetween(0L, Long.MAX_VALUE, performMaintenance = false).summary.incomeMinor)
    }

    private fun alreadyPostedTransferIsNotDuplicatedByOrdinaryWalletReceipt() {
        confirmBank()
        confirmWallet(savedWalletPhone)
        val bank = fixture(3, full)
        ingest(bank)
        assertEquals("TRANSFER", row().direction)
        ingest(ordinaryWalletReceipt(bank))
        assertEquals("TRANSFER", row().direction)
        assertEquals(0L, TransactionStore.get(context)
            .activitySnapshotBetween(0L, Long.MAX_VALUE, performMaintenance = false).summary.incomeMinor)
    }

    private fun ordinaryWalletReceipt(bank: JsonObject): JsonObject {
        val ref = bank.getAsJsonObject("expectedFields")["EXTERNAL_REFERENCE"].asString
        // Controlled reuse of the repository's ordinary_mpesa_receipt wording;
        // replace principal, time and reference with the controlled movement values.
        return JsonObject().apply {
            addProperty("title", "MPESA")
            addProperty("body", "$ref Confirmed. You have received Ksh 20,000.00 from SAMPLE PERSON 0712000001 on " +
                "29/9/26 at 8:54 PM. New M-PESA balance is Ksh 9,650.00.")
        }
    }

    private fun ledgerState(): List<String?> =
        PesaTrackDatabase.get(context).readableDatabase.rawQuery("SELECT * FROM transactions", null)
            .use { cursor ->
                check(cursor.moveToFirst())
                (0 until cursor.columnCount).map { index ->
                    if (cursor.getType(index) == android.database.Cursor.FIELD_TYPE_BLOB) {
                        cursor.getBlob(index).contentToString()
                    } else cursor.getString(index)
                }
            }
    private fun pairedGenericReceiptDoesNotPostPrincipalTwice(bankFirst: Boolean) {
        confirmBank()
        confirmWallet(savedWalletPhone)
        val bankMessage = fixture(3, full)
        val bankInterpretation = FinancialMessageInterpreter.interpret(
            bankMessage["title"].asString, bankMessage["body"].asString
        )
        val sameMovementAt = TransactionDateResolver.resolve(bankInterpretation.occurredAtText, receivedAt)
        val ref = bankMessage.getAsJsonObject("expectedFields")["EXTERNAL_REFERENCE"].asString
        // Adapt the generic receipt shape already exercised by
        // FinancialIntelligenceV2CorrelationTest. Not an archived provider pair.
        val receipt = JsonObject().apply {
            addProperty("title", "M-Pesa")
            addProperty("body", ref + " Confirmed. You have received KES 20,000 from your bank account.")
        }
        if (bankFirst) {
            ingest(bankMessage)
            ingest(receipt, sameMovementAt)
        } else {
            ingest(receipt, sameMovementAt)
            assertEquals("The standalone generic wallet notice does not post a row", 0, postedMovementCount())
            ingest(bankMessage)
        }
        val once = row()
        assertEquals(2_000_000L, once.amount)
        assertEquals("TRANSFER", once.direction)
        val summary = TransactionStore.get(context).activitySnapshotBetween(0L, Long.MAX_VALUE, performMaintenance = false).summary
        assertEquals("The principal is not reported as income in either order", 0L, summary.incomeMinor)
    }

    private fun confirmBank(): String {
        val message = fixture(3, full)
        val payment = FinancialMessageInterpreter.interpret(message["title"].asString, message["body"].asString)
            .events.single() as PaymentEventFact
        return checkNotNull(FinancialUnderstandingStore.get(context).setInstitutionOwned(payment.source))
    }

    private fun confirmWallet(phone: String): String {
        val wallet = checkNotNull(FinancialProviderRegistry.referenceForProviderKey("SAFARICOM_MPESA"))
        return checkNotNull(FinancialUnderstandingStore.get(context).setInstitutionOwned(wallet, phone))
    }

    private fun fixture(version: Int, id: String): JsonObject =
        checkNotNull(javaClass.getResourceAsStream("/message-packs/ke/fixtures-v$version.json"))
            .bufferedReader().use { reader ->
                JsonParser.parseReader(reader).asJsonArray.map { it.asJsonObject }.single { it["id"].asString == id }
            }

    private fun ingest(message: JsonObject, at: Long = receivedAt) = FinancialMessageIngestionCoordinator.get(context).ingest(
        title = message["title"].asString,
        body = message["body"].asString,
        sourcePackage = null,
        sourceKind = HistoricalSmsImporter.SOURCE_HISTORICAL_FINANCIAL_MESSAGE,
        receivedAtEpochMs = at,
        rebuildPayCycles = false
    )

    private fun postedMovementCount(): Int =
        PesaTrackDatabase.get(context).readableDatabase.rawQuery("SELECT count(*) FROM transactions", null)
            .use { cursor -> check(cursor.moveToFirst()); cursor.getInt(0) }

    private fun row(): LedgerRow =
        PesaTrackDatabase.get(context).readableDatabase.rawQuery(
            "SELECT id, direction, account_id, linked_account_id, amount_minor, fee_minor FROM transactions",
            null
        ).use { rows ->
            assertEquals("Exactly one posted movement", 1, rows.count)
            check(rows.moveToFirst())
            LedgerRow(rows.getLong(0), rows.getString(1), rows.getString(2), rows.getString(3),
                rows.getLong(4), rows.getLong(5))
        }

    private data class LedgerRow(
        val id: Long,
        val direction: String,
        val accountId: String?,
        val linkedAccountId: String?,
        val amount: Long,
        val fee: Long
    )
}
