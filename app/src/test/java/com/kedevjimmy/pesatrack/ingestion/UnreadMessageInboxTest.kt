package com.kedevjimmy.pesatrack.ingestion

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.kedevjimmy.pesatrack.data.local.FinancialSmsSenderApprovalStore
import com.kedevjimmy.pesatrack.data.local.SmsAccessConsentStore
import com.kedevjimmy.pesatrack.data.local.TaughtMessageStore
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageField
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageFormat
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessageKind
import com.kedevjimmy.pesatrack.domain.interpretation.TaughtMessages
import com.kedevjimmy.pesatrack.domain.interpretation.TeachMarks
import com.kedevjimmy.pesatrack.domain.interpretation.TeachResult
import com.kedevjimmy.pesatrack.domain.model.AccountType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Invented messages in a pretend inbox. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class UnreadMessageInboxTest {
    class FakeSms : ContentProvider() {
        val db: SQLiteDatabase = SQLiteDatabase.create(null).apply {
            execSQL("CREATE TABLE sms(_id INTEGER PRIMARY KEY, address TEXT, date INTEGER, body TEXT)")
        }
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor =
            db.query("sms", projection, selection, args, null, null, order)
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
    }

    private lateinit var context: Context
    private lateinit var sms: FakeSms
    private val now = 1_798_000_000_000L
    private val day = 86_400_000L
    private val first = "KES 1,250.00 has left your wallet to GREENSPOON KENYA. Balance is KES 640.00"
    private val second = "KES 85.50 has left your wallet to MAMA DEMO SHOP. Balance is KES 554.50"
    private val other = "Umelipa KES 300.00 kwa DUKA DEMO. Asante sana"

    @Before fun setup() {
        context = RuntimeEnvironment.getApplication()
        clean()
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.READ_SMS)
        assertTrue(SmsAccessConsentStore.setAccepted(context, true))
        assertTrue(FinancialSmsSenderApprovalStore(context).approve("ZURIWALLET"))
        TaughtMessageStore(context).connect()
        sms = Robolectric.setupContentProvider(FakeSms::class.java, "sms")
    }

    @After fun clean() {
        TaughtMessages.source = { emptyList() }
        listOf("pesatrack_taught_message_formats", "pesatrack_financial_sms_senders", SmsAccessConsentStore.PREFS_NAME)
            .forEach { context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
        resetIngestionStores()
        context.deleteDatabase("pesatrack.db")
    }

    private fun arrive(id: Int, body: String, daysAgo: Int, sender: String = "ZURIWALLET") =
        sms.db.execSQL("INSERT INTO sms VALUES(?,?,?,?)", arrayOf<Any>(id, sender, now - daysAgo * day, body))

    private fun lesson(): TaughtMessageFormat {
        val words = TeachMarks.words(first).map { first.substring(it.first, it.last + 1) }
        val marks = mapOf("1,250.00" to TaughtMessageField.AMOUNT, "GREENSPOON" to TaughtMessageField.PARTY,
            "KENYA." to TaughtMessageField.PARTY, "640.00" to TaughtMessageField.BALANCE).mapKeys { words.indexOf(it.key) }
        return (TaughtMessages.teach("ZURIWALLET", first, TaughtMessageKind.MONEY_OUT, AccountType.MOBILE_WALLET,
            TeachMarks.spans(first, marks)!!) as TeachResult.Ready).format
    }

    @Test fun showsTheNewestOfEachUnreadWordingFromTrustedSendersOnly() {
        arrive(1, first, 5)
        arrive(2, first.replace("1,250.00", "90.00"), 3)
        arrive(3, other, 4)
        arrive(4, first, 1, sender = "STRANGER")
        arrive(5, "Dear Alex, our offices close early on Friday.", 1)
        arrive(6, other.replace("300.00", "310.00"), 120)

        val found = UnreadMessageInbox(context).recent(now)
        assertEquals(listOf(first.replace("1,250.00", "90.00"), other), found.map { it.body })
        assertEquals(setOf("ZURIWALLET"), found.map { it.sender }.toSet())
    }

    @Test fun addsOnlyThePaymentsTheLessonReadsAndOnlyOnce() {
        arrive(1, first, 5)
        arrive(2, second, 3)
        arrive(3, other, 2)
        arrive(4, second.replace("85.50", "70.00"), 120)
        val format = lesson()
        TaughtMessageStore(context).save(format)

        val inbox = UnreadMessageInbox(context)
        assertEquals(2, inbox.addPast(format, now))
        assertEquals("Nothing is added twice", 0, inbox.addPast(format, now))
        val rows = TransactionStore.get(context).transactionsBetween(0L, Long.MAX_VALUE)
        assertEquals(listOf(8_550L, 125_000L), rows.map { it.amountMinor }.sorted())
        assertEquals("The taught wording is no longer unread", listOf(other), inbox.recent(now).map { it.body })
    }

    @Test fun nothingIsReadWithoutConsent() {
        arrive(1, first, 5)
        assertTrue(SmsAccessConsentStore.setAccepted(context, false))
        assertThrows(SecurityException::class.java) { UnreadMessageInbox(context).recent(now) }
    }
}
