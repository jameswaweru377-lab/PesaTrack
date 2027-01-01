package com.kedevjimmy.pesatrack.ingestion

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialMessageInterpreter
import com.kedevjimmy.pesatrack.domain.interpretation.PaymentEventFact
import java.time.Instant
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

/** A payment read from a bank's message can show that message again. Every message here is invented. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class BankMessageLookupTest {
    /** The phone's inbox, answering the same queries. */
    private class Inbox : ContentProvider() {
        val bodiesRead = mutableListOf<String>()
        val db: SQLiteDatabase = SQLiteDatabase.create(null).apply { execSQL("CREATE TABLE sms(_id INTEGER PRIMARY KEY, address TEXT, date INTEGER, body TEXT)") }
        override fun onCreate() = true
        override fun query(uri: Uri, columns: Array<String>?, where: String?, args: Array<String>?, order: String?): Cursor =
            db.query("sms", columns, where, args, null, null, order).also { found ->
                val body = found.getColumnIndex("body")
                if (body >= 0) { while (found.moveToNext()) bodiesRead += found.getString(body); found.moveToPosition(-1) }
            }
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0
    }

    private lateinit var context: Application
    private lateinit var inbox: Inbox
    private val at = Instant.parse("2026-09-03T15:15:50Z").toEpochMilli()
    private val equity = "Your transaction of Kshs. 1400.0  has been credited to  254700000001 SAMPLE PERSON. Ref. EQA1234567C89F. MPESA Ref. TST7T114J7 on  03/09/2026 at 18:15:44."

    @Before fun setup() {
        context = RuntimeEnvironment.getApplication(); clear()
        inbox = Inbox(); ShadowContentResolver.registerProviderInternal("sms", inbox)
        shadowOf(context).grantPermissions(Manifest.permission.READ_SMS)
        SmsAccessConsentStore.setAccepted(context, true)
        AccountOwnershipConsentStore(context).recordConsent(AccountStore.DEFAULT_MPESA_ID, true)
        // Knowing the person's own number is what tells money sent to someone else from a move of their own.
        AccountStore.get(context).updateDetails(AccountStore.DEFAULT_MPESA_ID, "0700000009", null)
        // The bank is theirs too, confirmed the way account setup does it.
        FinancialMessageInterpreter.interpret("Equity Bank", equity).events.filterIsInstance<PaymentEventFact>().single().source.let {
            FinancialUnderstandingStore.get(context).run { observeEntity(it, at); assertNotNull(confirmEntityOwned(it.entityKey)) }
        }
    }
    @After fun clear() { resetIngestionStores(); context.deleteDatabase("pesatrack.db") }

    private fun inInbox(sender: String, body: String, time: Long = at) =
        inbox.db.insertOrThrow("sms", null, ContentValues().apply { put("address", sender); put("date", time); put("body", body) })
    private fun receive(sender: String, body: String, time: Long = at) {
        inInbox(sender, body, time)
        FinancialMessageIngestionCoordinator.get(context).ingest(title = sender, body = body, sourcePackage = null,
            sourceKind = HistoricalSmsImporter.SOURCE_HISTORICAL_FINANCIAL_MESSAGE, receivedAtEpochMs = time, rebuildPayCycles = false)
    }
    private fun rows() = TransactionStore.get(context).transactionsBetween(0L, Long.MAX_VALUE)
    private fun read(row: StoredTransaction = rows().single()) = TransactionMessageEvidenceReader(context).read(row)
    private fun inReview(row: StoredTransaction = rows().single()) = TransactionMessageEvidenceReader(context).readAll(row).map { it.body }

    @Test fun moneySentFromEquityShowsEquitysMessage() {
        receive("Equity Bank", equity)
        receive("Equity Bank", equity.replace("TST7T114J7", "TST7T114K8").replace("EQA1234567C89F", "EQA1234567C90A"), at + 60_000L)
        assertEquals(2, rows().size)
        val first = rows().minByOrNull { it.receivedAtEpochMs }!!
        assertNull("The fault: a bank payment has no code of its own", first.transactionCode)
        assertEquals("EXPENSE", first.direction)
        assertEquals("The time in the message", "18:15:44", java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).apply { timeZone = com.kedevjimmy.pesatrack.domain.rules.LedgerClock.zone }.format(first.occurredAtEpochMs))
        assertEquals(equity, read(first).message?.body)
        assertEquals("Same person and amount a minute later stays apart", listOf(equity), inReview(first))
    }

    @Test fun aPaymentSavedInAnotherTimeZoneIsNotSavedAgain() {
        receive("Equity Bank", equity)
        val saved = rows().single()
        assertEquals("In Kenyan time", Instant.parse("2026-09-03T15:15:44Z").toEpochMilli(), saved.occurredAtEpochMs)
        // As the version before this one saved it on a phone set to UTC: three hours later, recognised by that time.
        PesaTrackDatabase.get(context).writableDatabase.update("transactions", ContentValues().apply {
            put("occurred_at_epoch_ms", 1_788_459_344_000L)
            put("fingerprint", "a85b1450f62f5f66332a5af7afb71b46723aca76e30531ea1d20e0a8a2deeea7")
        }, "id = ?", arrayOf(saved.id.toString()))
        receive("Equity Bank", equity)
        assertEquals("Read again after the update", saved.id, rows().single().id)
    }

    @Test fun otherBanksShowTheirMessagesToo() {
        listOf(
            "I&M BANK" to "You have received KES 1,600.00 from SAMPLE THREE. Transaction Ref ID: 1234ABCD5679. Mpesa Ref ID: TST7T114J9.",
            "KCB" to "KES 1,700.00 has been debited from your account XX9087 on 03/09/26 at 18:15. Ref FT26246ABCD. Available balance KES 4,925.50.",
            "EQUITY BANK" to "KES 1,800.00 has been debited from your account XX9087. Available balance KES 4,925.50."
        ).forEach { (sender, body) ->
            setup()
            inInbox(sender, "Your KCB, I&M and Equity statement is ready.")
            receive(sender, body)
            assertEquals(sender, body, read().message?.body)
            assertEquals("Only the payment's own message leaves the inbox", setOf(body), inbox.bodiesRead.toSet())
            assertEquals(sender, listOf(body), inReview())
        }
    }

    @Test fun aDeletedMessageIsNotReplacedByAnother() {
        receive("Equity Bank", equity)
        inbox.db.delete("sms", null, null)
        inInbox("Equity Bank", equity.replace("TST7T114J7", "TST7T114K8").replace("EQA1234567C89F", "EQA1234567C90A"), at + 30_000L)
        assertNull(read().message)
        assertNotNull(read().unavailableReason)
        assertTrue(inReview().isEmpty())
    }

    @Test fun aPaymentTypedInByHandNeverBorrowsAMessage() {
        inInbox("EQUITY BANK", "KES 1,800.00 has been debited from your account XX9087. Available balance KES 4,925.50.")
        receive("KCB", "KES 1,800.00 has been debited from your account XX9087. Available balance KES 4,925.50.", at + 3_600_000L)
        val typed = rows().single().copy(sourceKind = "manual", receivedAtEpochMs = at)
        assertNull(read(typed).message)
    }

    @Test fun nothingIsReadWithoutPermissionFromThePerson() {
        receive("Equity Bank", equity)
        SmsAccessConsentStore.setAccepted(context, false)
        assertNull(read().message); assertTrue(inReview().isEmpty())
    }

    @Test fun anMpesaPaymentStillShowsMpesasMessageFirst() {
        val mpesa = "TST7T114J7 Confirmed. Ksh1,400.00 sent to SAMPLE PERSON 0700000001 on 3/9/26 at 6:15 PM. New M-PESA balance is Ksh820.00. Transaction cost, Ksh0.00."
        receive("MPESA", mpesa)
        inInbox("Equity Bank", equity)
        assertEquals(mpesa, read().message?.body)
        assertEquals(listOf(mpesa, equity), inReview())
    }
}
