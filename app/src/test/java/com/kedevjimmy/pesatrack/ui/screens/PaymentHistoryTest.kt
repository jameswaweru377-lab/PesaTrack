package com.kedevjimmy.pesatrack.ui.screens

import android.app.Application
import android.content.ContentValues
import android.content.Context
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.ingestion.resetIngestionStores
import java.time.Instant
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** "Paid before" counts every earlier payment, and the month figure is the payment's own month. Invented records. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class PaymentHistoryTest {
    private lateinit var app: Context
    private lateinit var store: TransactionStore
    private var next = 0

    @Before fun setup() { app = RuntimeEnvironment.getApplication(); clear(); store = TransactionStore.get(app) }
    @After fun clear() { resetIngestionStores(); app.deleteDatabase("pesatrack.db") }

    private fun record(name: String, at: Long, minor: Long = 10_000L, direction: String = "EXPENSE", review: String = "USER_CLASSIFIED"): StoredTransaction {
        val key = "synthetic-history-${next++}"
        return store.getById(PesaTrackDatabase.get(app).writableDatabase.insertOrThrow("transactions", null, ContentValues().apply {
            put("transaction_code", key); put("fingerprint", key); put("type", "SENT_MONEY"); put("amount_minor", minor); put("fee_minor", 0L)
            put("counterparty", name); put("account_id", AccountStore.DEFAULT_MPESA_ID); put("source_kind", "sms")
            listOf("occurred_at_epoch_ms", "received_at_epoch_ms", "created_at_epoch_ms").forEach { put(it, at) }
            put("direction", direction); put("category", if (direction == "INCOME") "INCOME" else "TRANSPORT"); put("review_state", review)
        }))!!
    }
    private fun at(time: String) = Instant.parse(time).toEpochMilli()
    private fun before(row: StoredTransaction) = store.earlierInSameDirection(row).filter { sameMerchant(row, it) }

    @Test fun anOldPaymentIsCountedHoweverManyCameAfterIt() {
        val start = at("2026-03-02T09:00:00Z")
        record("Asha Sample", start, 10_000L)
        record("ASHA SAMPLE", start + 1, 12_000L)
        repeat(300) { record("Sample Mart", start + 1_000L + it) }
        val latest = record("Asha Sample", start + 10_000L)
        assertEquals(listOf(12_000L, 10_000L), before(latest).map { it.amountMinor })
    }

    @Test fun moneyTheySentLaterPaymentsAndLeftOutOnesAreNotPaidBefore() {
        val now = at("2026-12-30T10:54:00Z")
        record("Asha Sample", now - 1_000L, direction = "INCOME")
        record("Asha Sample", now - 2_000L, review = "EXCLUDED")
        record("Asha Sample", now + 1_000L)
        assertTrue(before(record("Asha Sample", now)).isEmpty())
    }

    @Test fun theMonthFigureIsThePaymentsOwnMonthInNairobi() {
        // 22:30 UTC on 30 November is already December in Nairobi.
        record("Sample Matatu", at("2026-11-30T20:30:00Z"), 5_000L)
        record("Sample Matatu", at("2026-11-30T22:30:00Z"), 20_000L)
        val payment = record("Sample Matatu", at("2026-12-30T10:54:00Z"), 12_000L)
        record("Sample Matatu", at("2026-12-31T22:30:00Z"), 70_000L)
        assertEquals(32_000L, groupSpending(app, payment))
        assertNull("Money in has no spending group", groupSpending(app, record("Asha Sample", payment.occurredAtEpochMs, direction = "INCOME")))
    }
}
