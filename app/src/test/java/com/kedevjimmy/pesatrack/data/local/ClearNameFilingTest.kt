package com.kedevjimmy.pesatrack.data.local

import android.app.Application
import android.content.ContentValues
import android.content.Context
import com.kedevjimmy.pesatrack.domain.everyday.StatementActivityLine
import com.kedevjimmy.pesatrack.domain.everyday.StatementFinancialPolicy
import com.kedevjimmy.pesatrack.domain.model.MpesaTransactionType
import com.kedevjimmy.pesatrack.domain.model.ParsedMpesaTransaction
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.domain.rules.KenyanTransactionRecognizer
import com.kedevjimmy.pesatrack.ingestion.resetIngestionStores
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A business whose own name says what it sells is filed without asking. All names and amounts are invented. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class ClearNameFilingTest {
    private lateinit var context: Context
    private val at = 1_700_000_000_000L

    @Before fun setup() { context = RuntimeEnvironment.getApplication(); clear() }

    @After fun clear() { resetIngestionStores(); context.deleteDatabase("pesatrack.db") }

    private fun filed(type: MpesaTransactionType, name: String) = KenyanTransactionRecognizer.classify(
        ParsedMpesaTransaction(transactionCode = "SYN1", type = type, amountMinor = 5_000L, counterparty = name,
            counterpartyPhone = null, feeMinor = 0L, balanceMinor = null, occurredAtText = null, rawMessage = "",
            reversalOfCode = null))?.category

    @Test fun onlyAClearBusinessNamePaidAsABusinessIsFiled() {
        assertEquals(TransactionCategory.GROCERIES, filed(MpesaTransactionType.BUY_GOODS, "Sample Meat Suppliers"))
        assertEquals(TransactionCategory.GROCERIES, filed(MpesaTransactionType.BUY_GOODS, "SAMPLE SUPERMARKET"))
        assertEquals(TransactionCategory.HEALTH, filed(MpesaTransactionType.PAY_BILL, "Sample Hospital"))
        assertNull(filed(MpesaTransactionType.SENT_MONEY, "Sample Butchery"))
        assertNull(filed(MpesaTransactionType.BUY_GOODS, "Sample Hotel"))
        assertNull(filed(MpesaTransactionType.BUY_GOODS, "Sample Person"))
        val line = StatementActivityLine(page = 1, row = 1, reference = "SYN1234567", occurredAt = at,
            description = "Merchant Payment to 123456 - SAMPLE SUPERMARKET", paidInMinor = 0L,
            withdrawnMinor = 5_000L, balanceMinor = 0L)
        assertEquals("GROCERIES", StatementFinancialPolicy.classify("synthetic", line).categoryId)
    }

    private fun add(code: String, review: String): Long =
        PesaTrackDatabase.get(context).writableDatabase.insertOrThrow("transactions", null, ContentValues().apply {
            put("transaction_code", code); put("fingerprint", "synthetic-$code"); put("type", "BUY_GOODS")
            put("amount_minor", 5_000L); put("fee_minor", 0L); put("counterparty", "Sample Butchery")
            put("occurred_at_epoch_ms", at); put("received_at_epoch_ms", at); put("created_at_epoch_ms", at)
            put("source_kind", "sms"); put("direction", "EXPENSE"); put("category", "UNCATEGORIZED")
            put("review_state", review)
        })

    @Test fun savedUnsortedPaymentsAreFiledOnceAndOwnAnswersStay() {
        val unsorted = add("SYN1", "AUTO_CLASSIFIED")
        val byHand = add("SYN2", "USER_CLASSIFIED")

        val store = TransactionStore.get(context)
        store.activitySnapshotBetween(0L, at + 1)

        assertEquals("GROCERIES", store.getById(unsorted)!!.category)
        assertEquals("name_guess", store.getById(unsorted)!!.evidenceSource)
        assertEquals("UNCATEGORIZED", store.getById(byHand)!!.category)
    }
}
