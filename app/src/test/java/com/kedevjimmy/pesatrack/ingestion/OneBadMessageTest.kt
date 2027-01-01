package com.kedevjimmy.pesatrack.ingestion

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.kedevjimmy.pesatrack.data.local.*
import java.time.Instant
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

/** Every message here is invented. The database refuses to store a payment to "BAD SHOP". */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class OneBadMessageTest {
    private class Inbox : ContentProvider() {
        val db: SQLiteDatabase = SQLiteDatabase.create(null).apply { execSQL("CREATE TABLE sms(_id INTEGER PRIMARY KEY, address TEXT, date INTEGER, body TEXT)") }
        override fun onCreate() = true
        override fun query(uri: Uri, columns: Array<String>?, where: String?, args: Array<String>?, order: String?): Cursor =
            db.query("sms", columns, where, args, null, null, order)
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0
    }

    private lateinit var context: Application
    private lateinit var inbox: Inbox
    private val zone = TimeZone.getDefault()
    private val start = Instant.parse("2026-09-03T05:00:00Z").toEpochMilli()
    private val now = start + 86_400_000L
    private var sent = 0
    private var balance = 90_000

    @Before fun setup() {
        TimeZone.setDefault(TimeZone.getTimeZone("Africa/Nairobi"))
        context = RuntimeEnvironment.getApplication()
        reset()
        inbox = Inbox(); ShadowContentResolver.registerProviderInternal("sms", inbox)
        shadowOf(context).grantPermissions(Manifest.permission.READ_SMS)
        SmsAccessConsentStore.setAccepted(context, true)
        refuse()
    }

    @After fun cleanup() { reset(); TimeZone.setDefault(zone) }
    private fun reset() {
        resetIngestionStores(); context.deleteDatabase("pesatrack.db")
        listOf("money_check", "messages_set_aside", "pesatrack_runtime_sync").forEach { context.getSharedPreferences(it, 0).edit().clear().commit() }
    }

    private fun refuse() {
        TransactionStore.get(context)
        PesaTrackDatabase.get(context).writableDatabase.execSQL("CREATE TRIGGER refuse BEFORE INSERT ON transactions " +
            "WHEN NEW.counterparty LIKE '%BAD SHOP%' BEGIN SELECT RAISE(ABORT, 'refused'); END")
    }
    private fun repair() = PesaTrackDatabase.get(context).writableDatabase.execSQL("DROP TRIGGER refuse")

    private fun paid(shop: String) {
        val at = start + sent * 60_000L
        balance -= 100
        inbox.db.insertOrThrow("sms", null, ContentValues().apply {
            put("address", "MPESA"); put("date", at)
            put("body", "TST55B%04d Confirmed. Ksh100.00 paid to $shop. on 3/9/26 at %d:%02d AM.New M-PESA balance is Ksh$balance.00. Transaction cost, Ksh0.00."
                .format(sent, 8 + sent / 60, sent % 60))
        })
        sent++
    }
    private fun import(mode: HistoricalImportMode = HistoricalImportMode.IMPORT, resume: String? = null, cancelAfter: Int = Int.MAX_VALUE): HistoricalImportResult {
        var seen = 0
        return HistoricalSmsImporter(context).importSince(start - 1, rebuildPayCycles = false, mode = mode, resumeKey = resume,
            onProgress = { seen = it.scanned }, isCancelled = { seen >= cancelAfter })
    }
    private fun saved() = TransactionStore.get(context).transactionsBetween(0L, Long.MAX_VALUE).size
    private fun check(at: Long = now) = MoneyCheckReader(context).read(at)

    @Test fun theMessagesAfterABadOneAreStillSaved() {
        paid("FIRST SHOP"); paid("BAD SHOP"); paid("NEXT SHOP")
        val result = import()
        assertEquals(2, saved())
        assertEquals(1, result.setAside)
        assertEquals(3, result.scanned)
        assertFalse(result.cancelled)
    }

    @Test fun thePersonIsShownTheMessageAndWhatItCost() {
        paid("FIRST SHOP"); paid("BAD SHOP"); paid("NEXT SHOP")
        import()
        val found = check()
        val message = found.skipped.single()
        assertTrue(message.setAside); assertTrue("BAD SHOP" in message.body)
        assertEquals(-10_000L, found.gaps.single().differenceMinor)
        assertEquals(listOf(message), found.near(found.gaps.single()))
    }

    @Test fun anOldBadMessageIsStillShownButNoOldBalanceIsCompared() {
        paid("BAD SHOP"); import()
        val later = check(now + 60 * 86_400_000L)
        assertEquals(1, later.skipped.size); assertTrue(later.gaps.isEmpty()); assertEquals(0, later.balancesCompared)
    }

    @Test fun noMessageTextIsKept() {
        paid("BAD SHOP"); import()
        val kept = context.getSharedPreferences("messages_set_aside", 0).all
        assertEquals(1, kept.size)
        assertEquals(mapOf("1" to start), kept)
    }

    @Test fun readingAgainAfterAFixSavesItOnceAndClearsIt() {
        paid("FIRST SHOP"); paid("BAD SHOP"); paid("NEXT SHOP"); import()
        repair()
        assertEquals(0, import(HistoricalImportMode.REPROCESS).setAside)
        assertEquals(3, saved()); assertTrue(check().skipped.isEmpty()); assertTrue(check().gaps.isEmpty())
        import(HistoricalImportMode.REPROCESS); assertEquals(3, saved())
    }

    @Test fun whenEveryMessageFailsReadingStopsAndStartsThereAgain() {
        repeat(5) { paid("GOOD SHOP") }; repeat(40) { paid("BAD SHOP") }
        assertThrows(Exception::class.java) { import(resume = "ALL") }
        assertEquals(5, saved())
        repair()
        assertEquals(0, import(resume = "ALL").setAside)
        assertEquals(45, saved())
    }

    @Test fun aScanStoppedAmongBadMessagesDoesNotSkipThem() {
        repeat(5) { paid("GOOD SHOP") }; repeat(10) { paid("BAD SHOP") }; repeat(40) { paid("GOOD SHOP") }
        // Stopping is noticed at a progress step, here the 25th message, after the bad ones.
        assertTrue(import(resume = "ALL", cancelAfter = 25).cancelled)
        val rest = import(resume = "ALL")
        assertTrue(rest.resumed); assertEquals(45, saved())
        assertEquals(10, check().skipped.size)
    }

    @Test fun aFullPhoneIsNotTheMessagesFault() {
        listOf(android.database.sqlite.SQLiteFullException(), android.database.sqlite.SQLiteDiskIOException(),
            android.database.sqlite.SQLiteDatabaseLockedException(), SecurityException(), OutOfMemoryError(),
            java.util.concurrent.CancellationException()).forEach { assertFalse(it.toString(), SetAsideMessages.isAboutOneMessage(it)) }
        listOf(ArithmeticException(), IllegalArgumentException(), IllegalStateException(),
            android.database.sqlite.SQLiteConstraintException()).forEach { assertTrue(it.toString(), SetAsideMessages.isAboutOneMessage(it)) }
    }
}
