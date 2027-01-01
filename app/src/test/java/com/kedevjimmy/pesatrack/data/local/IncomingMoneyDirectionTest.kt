package com.kedevjimmy.pesatrack.data.local

import android.app.Application
import android.content.ContentValues
import android.content.Context
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.MpesaTransactionType
import com.kedevjimmy.pesatrack.domain.model.ParsedMpesaTransaction
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.domain.rules.SmartRuleEngine
import com.kedevjimmy.pesatrack.ingestion.resetIngestionStores
import com.kedevjimmy.pesatrack.ui.screens.TransactionCategoryDecisions
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Money that arrived is never counted as money sent. All names and amounts are invented. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class IncomingMoneyDirectionTest {
    private lateinit var context: Context
    private val at = 1_700_000_000_000L

    @Before fun setup() { context = RuntimeEnvironment.getApplication(); clear() }

    @After fun clear() { resetIngestionStores(); context.deleteDatabase("pesatrack.db") }

    private fun add(type: String, direction: String, category: String, review: String, ruleId: String?): Long =
        PesaTrackDatabase.get(context).writableDatabase.insertOrThrow("transactions", null, ContentValues().apply {
            put("transaction_code", "SYN$type$review"); put("fingerprint", "synthetic-$type-$review")
            put("type", type); put("amount_minor", 5_000L); put("fee_minor", 0L)
            put("counterparty", "Sample Friend"); put("occurred_at_epoch_ms", at)
            put("received_at_epoch_ms", at); put("created_at_epoch_ms", at); put("source_kind", "sms")
            put("direction", direction); put("category", category); put("review_state", review); put("rule_id", ruleId)
        })

    private fun row(id: Long) = TransactionStore.get(context).getById(id)!!

    @Test fun aSpendingRuleForAPersonLeavesTheirMoneyInAlone() {
        val rule = RuleStore.get(context).save(name = "Sample Friend", counterpartyContains = "Sample Friend",
            category = TransactionCategory.OTHER, direction = MoneyDirection.EXPENSE, displayLabel = null)
        fun parsed(type: MpesaTransactionType) = ParsedMpesaTransaction(transactionCode = "SYN1", type = type, amountMinor = 5_000L,
            counterparty = "Sample Friend", counterpartyPhone = null, feeMinor = 0L, balanceMinor = null,
            occurredAtText = null, rawMessage = "", reversalOfCode = null)
        assertNull(SmartRuleEngine.matchTransaction(parsed(MpesaTransactionType.RECEIVED), listOf(rule)))
        assertNotNull(SmartRuleEngine.matchTransaction(parsed(MpesaTransactionType.SENT_MONEY), listOf(rule)))
    }

    @Test fun savedMoneyInThatWasCountedAsSentIsPutRight() {
        val byRule = add("RECEIVED", "EXPENSE", "OTHER", "AUTO_CLASSIFIED", "synthetic-rule")
        val byHand = add("RECEIVED", "EXPENSE", "OTHER", "USER_CLASSIFIED", null)
        val sent = add("SENT_MONEY", "EXPENSE", "OTHER", "AUTO_CLASSIFIED", "synthetic-rule")

        TransactionStore.get(context).activitySnapshotBetween(0L, at + 1)

        assertEquals("INCOME" to "UNCATEGORIZED", row(byRule).let { it.direction to it.category })
        assertEquals("INCOME" to "OTHER", row(byHand).let { it.direction to it.category })
        assertEquals("EXPENSE", row(sent).direction)
    }

    @Test fun sortingMoneyInDoesNotMakeItSpending() {
        val id = add("RECEIVED", "INCOME", "UNCATEGORIZED", "AUTO_CLASSIFIED", null)

        TransactionCategoryDecisions(context).classifyOnly(row(id), TransactionCategory.OTHER.name)

        assertEquals("INCOME", row(id).direction)
    }
}
