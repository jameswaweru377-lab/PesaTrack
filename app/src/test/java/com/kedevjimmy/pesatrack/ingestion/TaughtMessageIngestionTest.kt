package com.kedevjimmy.pesatrack.ingestion

import android.app.Application
import android.content.Context
import com.kedevjimmy.pesatrack.data.local.TaughtMessageStore
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtFieldSpan
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageField
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageKind
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessages
import com.kedevjimmy.pesatrack.domain.interpretation.TeachResult
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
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
        store = TaughtMessageStore(context).also { it.connect() }
    }

    @After fun cleanup() {
        TaughtMessages.source = { emptyList() }
        settings().edit().clear().commit()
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

    private fun receive(body: String, at: Long = 1_798_000_000_000L) = FinancialMessageIngestionCoordinator.get(context).ingest(
        title = "ZURIWALLET", body = body, sourcePackage = null,
        sourceKind = HistoricalSmsImporter.SOURCE_HISTORICAL_FINANCIAL_MESSAGE,
        receivedAtEpochMs = at, rebuildPayCycles = false
    )

    private fun ledger() = TransactionStore.get(context).transactionsBetween(0L, Long.MAX_VALUE)

    @Test fun aLessonRecordsTheMissedMessageAndTheNextOneOnceEach() {
        receive(example)
        assertTrue("Nothing is recorded before the lesson", ledger().isEmpty())

        assertTrue(store.save(lesson()))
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
        assertTrue(store.save(lesson(AccountType.BANK)))
        receive(example)
        assertNotNull(ledger().single().accountId)
    }

    @Test fun forgettingStopsNewRecordsAndKeepsOldOnes() {
        val format = lesson()
        store.save(format)
        receive(example)
        assertTrue(store.forget(format.id))
        assertTrue(store.list().isEmpty())
        receive(next)
        assertEquals(listOf(125_000L), ledger().map { it.amountMinor })
    }

    @Test fun lessonsSurviveARestartAndSavingAgainReplacesTheFirst() {
        // Both are prepared first: once saved, the same example is refused as already understood.
        val lessons = listOf(lesson(), lesson(AccountType.SAVINGS))
        lessons.forEach { assertTrue(store.save(it)) }
        assertEquals(listOf(AccountType.SAVINGS), TaughtMessageStore(context).list().map { it.accountType })
    }

    @Test fun damagedSettingsNeverStopMessages() {
        settings().edit().putString("formats", "damaged").commit()
        assertTrue(store.list().isEmpty())
        receive(example)
        assertTrue(ledger().isEmpty())
    }
}
