package com.kedevjimmy.pesatrack.ingestion

import android.app.Application
import android.content.Context
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.FinancialSmsSenderApprovalStore
import com.kedevjimmy.pesatrack.data.local.RuleStore
import com.kedevjimmy.pesatrack.data.local.TaughtMessageStore
import com.kedevjimmy.pesatrack.data.local.TaughtSaveResult
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtFieldSpan
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageField
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageFormat
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageKind
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessages
import com.kedevjimmy.pesatrack.domain.interpretation.TeachResult
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.MpesaTransactionType
import com.kedevjimmy.pesatrack.domain.model.ParsedMpesaTransaction
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Invented messages, from lesson to ledger, in an isolated database. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class TaughtMessageIngestionTest {
    private lateinit var context: Context
    private lateinit var store: TaughtMessageStore
    private val example = "Dear Alex, KES 1,250.00 has left your wallet to GREENSPOON KENYA on 20/12/26. Ref DEMO77X. Balance is KES 640.00"
    private val next = "Dear Alex, KES 85.50 has left your wallet to MAMA DEMO SHOP on 22/12/26. Ref DEMO91Q. Balance is KES 554.50"

    @Before fun setup() {
        context = RuntimeEnvironment.getApplication()
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
        settings().edit().clear().commit()
        context.getSharedPreferences("pesatrack_financial_sms_senders", Context.MODE_PRIVATE).edit().clear().commit()
        store = TaughtMessageStore(context).also { it.connect() }
    }

    @After fun cleanup() {
        TaughtMessages.source = { emptyList() }
        settings().edit().clear().commit()
        context.getSharedPreferences("pesatrack_financial_sms_senders", Context.MODE_PRIVATE).edit().clear().commit()
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
    }

    private fun settings() = context.getSharedPreferences("pesatrack_taught_message_formats", Context.MODE_PRIVATE)

    private fun lesson(type: AccountType = AccountType.MOBILE_WALLET) = (TaughtMessages.teach(
        "ZURIWALLET", example, TaughtMessageKind.MONEY_OUT, type,
        listOf(
            TaughtMessageField.AMOUNT to "1,250.00", TaughtMessageField.PARTY to "GREENSPOON KENYA",
            TaughtMessageField.REFERENCE to "DEMO77X", TaughtMessageField.BALANCE to "640.00"
        ).map { (field, text) -> example.indexOf(text).let { TaughtFieldSpan(field, it, it + text.length) } }
    ) as TeachResult.Ready).format

    private fun receive(body: String, at: Long = 1_798_000_000_000L, kind: String = HistoricalSmsImporter.SOURCE_HISTORICAL_FINANCIAL_MESSAGE) = FinancialMessageIngestionCoordinator.get(context).ingest(
        title = "ZURIWALLET", body = body, sourcePackage = null,
        sourceKind = kind,
        receivedAtEpochMs = at, rebuildPayCycles = false
    )

    private val spent = "You have spent KES 500.00 at DEMO SHOP. Thank you"
    private val noon = 1_798_000_000_000L

    private fun simple(body: String, kind: TaughtMessageKind, amount: String, party: String) = (TaughtMessages.teach(
        "ZURIWALLET", body, kind, AccountType.MOBILE_WALLET,
        listOf(TaughtMessageField.AMOUNT to amount, TaughtMessageField.PARTY to party)
            .map { (field, text) -> body.indexOf(text).let { TaughtFieldSpan(field, it, it + text.length) } }
    ) as TeachResult.Ready).format

    private fun save(format: TaughtMessageFormat) =
        assertEquals(TaughtSaveResult.SAVED_SENDER_NOT_APPROVED, store.save(format))

    private fun ledger() = TransactionStore.get(context).transactionsBetween(0L, Long.MAX_VALUE)

    @Test fun aLessonRecordsTheMissedMessageAndTheNextOneOnceEach() {
        receive(example)
        assertTrue("Nothing is recorded before the lesson", ledger().isEmpty())

        save(lesson())
        listOf(example, next, example, next).forEach { receive(it) }

        val rows = ledger().sortedBy { it.amountMinor }
        assertEquals(listOf(8_550L, 125_000L), rows.map { it.amountMinor })
        assertEquals(listOf("MAMA DEMO SHOP", "GREENSPOON KENYA"), rows.map { it.counterparty })
        rows.forEach {
            assertEquals(MoneyDirection.EXPENSE.name, it.direction)
            assertNotNull(it.accountId)
        }
        assertEquals(1, rows.map { it.accountId }.distinct().size)
    }

    @Test fun aConfirmedBankAccountRecordsTheMoneyToo() {
        save(lesson(AccountType.BANK))
        receive(example)
        assertNotNull(ledger().single().accountId)
    }

    @Test fun forgettingStopsNewRecordsAndKeepsOldOnes() {
        val format = lesson()
        save(format)
        receive(example)
        assertTrue(store.forget(format.id))
        assertTrue(store.list().isEmpty())
        receive(next)
        assertEquals(listOf(125_000L), ledger().map { it.amountMinor })
    }

    @Test fun lessonsSurviveARestartAndSavingAgainReplacesTheFirst() {
        // Prepared first: once saved, the same example is refused as already understood.
        val lessons = listOf(lesson(), lesson())
        lessons.forEach { save(it) }
        assertEquals(1, TaughtMessageStore(context).list().size)
    }

    @Test fun aSecondLessonCannotMoveTheSenderToAnotherAccount() {
        val savings = lesson(AccountType.SAVINGS)
        save(lesson())
        val accounts = AccountStore.get(context).listAccounts(enabledOnly = false)
        assertEquals(TaughtSaveResult.ACCOUNT_DIFFERS, store.save(savings))
        assertEquals(accounts, AccountStore.get(context).listAccounts(enabledOnly = false))
        assertEquals(listOf(AccountType.MOBILE_WALLET), store.list().map { it.accountType })
    }

    @Test fun savingSaysWhenSmsFromTheSenderWouldStayUnread() {
        val format = lesson()
        assertEquals(TaughtSaveResult.SAVED_SENDER_NOT_APPROVED, store.save(format))
        assertTrue(FinancialSmsSenderApprovalStore(context).listApproved().isEmpty())
        assertTrue(FinancialSmsSenderApprovalStore(context).approve("ZURIWALLET"))
        assertEquals(TaughtSaveResult.SAVED, store.save(format))
    }

    @Test fun taughtMoneyInIsIncome() {
        val body = "Umepokea KES 900.00 kutoka JANE DEMO. Asante sana"
        save(simple(body, TaughtMessageKind.MONEY_IN, "900.00", "JANE DEMO"))
        receive(body)
        assertEquals(MoneyDirection.INCOME.name, ledger().single().direction)
    }

    @Test fun anAlertAndItsSmsCountOnceButTwoEqualPaymentsCountTwice() {
        save(simple(spent, TaughtMessageKind.MONEY_OUT, "500.00", "DEMO SHOP"))
        receive(spent, noon + 2_000, MpesaNotificationListenerService.SOURCE_FINANCIAL_NOTIFICATION)
        receive(spent, noon)
        assertEquals("One payment, seen twice", 1, ledger().size)
        receive(spent, noon + 60_000)
        assertEquals("A second equal SMS is a second payment", 2, ledger().size)
        // Reading everything again, in any order, changes nothing.
        receive(spent, noon + 60_000); receive(spent, noon); receive(spent, noon + 2_000, MpesaNotificationListenerService.SOURCE_FINANCIAL_NOTIFICATION)
        assertEquals(2, ledger().size)
        receive(spent, noon + 3_600_000, MpesaNotificationListenerService.SOURCE_FINANCIAL_NOTIFICATION)
        assertEquals(3, ledger().size)
    }

    @Test fun aMessageItsCustomRuleRecordedIsNotRecordedAgain() {
        val rule = RuleStore.get(context).save(
            name = "Demo shop", counterpartyContains = "", category = TransactionCategory.OTHER,
            direction = MoneyDirection.EXPENSE, notificationTitleContains = "ZURIWALLET", messageContains = "DEMO SHOP"
        )
        fun recordByRule(kind: String, at: Long) = TransactionStore.get(context).insertIfNew(
            parsed = ParsedMpesaTransaction(
                transactionCode = null, type = MpesaTransactionType.OTHER, amountMinor = 50_000L, counterparty = "Demo shop",
                feeMinor = 0L, balanceMinor = null, occurredAtText = null, rawMessage = spent
            ),
            sourcePackage = null, sourceKind = kind, receivedAtEpochMs = at, matchedRule = rule
        )
        assertTrue(recordByRule(HistoricalSmsImporter.SOURCE_HISTORICAL_SMS, noon))
        assertTrue(recordByRule(MpesaNotificationListenerService.SOURCE_CONFIGURED_NOTIFICATION, noon + 3_600_000))
        save(simple(spent, TaughtMessageKind.MONEY_OUT, "500.00", "DEMO SHOP"))
        repeat(2) {
            receive(spent, noon)
            receive(spent, noon + 3_598_000)
        }
        assertEquals(2, ledger().size)
        assertTrue(ledger().all { it.ruleId == rule.id })
        receive(spent, noon + 7_200_000)
        assertEquals("A new payment is still recorded", 3, ledger().size)
    }

    @Test fun damagedSettingsNeverStopMessages() {
        settings().edit().putString("formats", "damaged").commit()
        assertTrue(store.list().isEmpty())
        receive(example)
        assertTrue(ledger().isEmpty())
    }
}
