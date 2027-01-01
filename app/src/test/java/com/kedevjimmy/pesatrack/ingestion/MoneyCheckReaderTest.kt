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

/** Every message here is invented. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class MoneyCheckReaderTest {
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
    private val now = Instant.parse("2026-09-04T09:00:00Z").toEpochMilli()
    private var code = 0

    @Before fun setup() {
        TimeZone.setDefault(TimeZone.getTimeZone("Africa/Nairobi"))
        context = RuntimeEnvironment.getApplication()
        reset()
        inbox = Inbox(); ShadowContentResolver.registerProviderInternal("sms", inbox)
        shadowOf(context).grantPermissions(Manifest.permission.READ_SMS)
        SmsAccessConsentStore.setAccepted(context, true)
    }

    @After fun cleanup() { reset(); TimeZone.setDefault(zone) }
    private fun reset() {
        resetIngestionStores(); context.deleteDatabase("pesatrack.db")
        context.getSharedPreferences("money_check", 0).edit().clear().commit()
    }

    private fun receive(body: String, hour: Int, sender: String = "MPESA") {
        val time = Instant.parse("2026-09-03T%02d:15:20Z".format(hour - 3)).toEpochMilli()
        inbox.db.insertOrThrow("sms", null, ContentValues().apply { put("address", sender); put("date", time); put("body", body) })
        FinancialMessageIngestionCoordinator.get(context).ingest(title = sender, body = body, sourcePackage = null,
            sourceKind = HistoricalSmsImporter.SOURCE_HISTORICAL_FINANCIAL_MESSAGE, receivedAtEpochMs = time, rebuildPayCycles = false)
    }
    private fun next() = "TST77CHK%02d".format(++code)
    private fun day(hour: Int) = "on 3/9/26 at $hour:15 AM"
    private fun got(amount: String, balance: String, hour: Int) =
        receive("${next()} Confirmed.You have received Ksh$amount from SAMPLE PERSON 0700000001 ${day(hour)} New M-PESA balance is Ksh$balance.", hour)
    private fun paid(amount: String, balance: String, hour: Int) =
        receive("${next()} Confirmed. Ksh$amount paid to EXAMPLE SHOP. ${day(hour)}.New M-PESA balance is Ksh$balance. Transaction cost, Ksh0.00.", hour)
    /** A wording nothing in the app reads. */
    private fun strange(amount: String, balance: String, hour: Int) =
        receive("${next()} Confirmed.${day(hour)} Toa Ksh$amount kwa 123456 SAMPLE VAULT New M-PESA balance is Ksh$balance. Transaction cost, Ksh0.00.", hour)
    private fun check() = MoneyCheckReader(context).read(now)

    @Test fun paymentsThatAddUpRaiseNothing() {
        got("5,000.00", "6,000.00", 8); paid("350.00", "5,650.00", 9)
        receive("${next()} Confirmed.on 3/9/26 at 10:15 AMWithdraw Ksh2,000.00 from 123456 - Example Agent Nairobi New M-PESA balance is Ksh3,621.00. Transaction cost, Ksh29.00.", 10)
        receive("${next()} Confirmed. On 3/9/26 at 11:15 AM Give Ksh1,000.00 cash to Example Agent New M-PESA balance is Ksh4,621.00. You can now access M-PESA via *334#", 11)
        check().let { assertEquals(emptyList<Any>(), it.gaps); assertEquals(emptyList<Any>(), it.skipped); assertTrue(it.balancesCompared >= 3) }
    }

    @Test fun aSkippedMessageIsShownWithTheMoneyItLeavesUnexplained() {
        got("5,000.00", "6,000.00", 8); strange("1,500.00", "4,500.00", 9); paid("500.00", "4,000.00", 10)
        val check = check()
        val gap = check.gaps.single()
        assertEquals(-150_000L, gap.differenceMinor)
        assertEquals(check.skipped.single(), check.near(gap).single())
        assertTrue("SAMPLE VAULT" in check.skipped.single().body)
    }

    @Test fun itIsFoundEvenWhenTheSkippedMessageIsTheLastOne() {
        got("5,000.00", "6,000.00", 8); strange("1,500.00", "4,500.00", 9)
        assertEquals(-150_000L, check().gaps.single().differenceMinor)
    }

    @Test fun aStrangePaymentAlreadyWaitingInReviewIsNotReportedTwice() {
        got("5,000.00", "6,000.00", 8)
        receive("${next()} Confirmed. Ksh1,500.00 zimeenda kwa SAMPLE VAULT ${day(9)}. New M-PESA balance is Ksh4,500.00. Transaction cost, Ksh0.00.", 9)
        assertEquals(1, TransactionStore.get(context).transactionsBetween(0L, Long.MAX_VALUE).count { it.reviewState == "NEEDS_REVIEW" })
        check().let { assertTrue(it.gaps.isEmpty()); assertTrue(it.skipped.isEmpty()) }
    }

    @Test fun aDeletedMessageStillLeavesAGap() {
        got("5,000.00", "6,000.00", 8); paid("500.00", "5,300.00", 10)
        check().let { assertEquals(-20_000L, it.gaps.single().differenceMinor); assertTrue(it.near(it.gaps.single()).isEmpty()) }
    }

    @Test fun whatThePersonMarksAsSortedStaysAway() {
        got("5,000.00", "6,000.00", 8); strange("1,500.00", "4,500.00", 9)
        val check = check()
        MoneyCheckReader(context).run { hide(check.gaps.single().key); hide(check.skipped.single().key) }
        check().let { assertTrue(it.gaps.isEmpty()); assertTrue(it.skipped.isEmpty()) }
    }

    private fun balance() = PaydaySnapshotStore.get(context).currentAccountSnapshot(
        AccountStore.get(context).listAccounts().first { it.id == AccountStore.DEFAULT_MPESA_ID }, now).balanceMinor

    @Test fun addingWhatIsMissingClearsTheQuestionAndLeavesTheStatedBalance() {
        got("5,000.00", "6,000.00", 8); paid("500.00", "5,300.00", 10)
        val gap = check().gaps.single()
        assertTrue(MoneyCheckReader(context).add(gap, "Example Stall"))
        assertFalse("Saving twice adds it once", MoneyCheckReader(context).add(gap, "Example Stall"))
        assertTrue(check().gaps.isEmpty())
        val added = TransactionStore.get(context).transactionsBetween(0L, Long.MAX_VALUE).single { it.counterparty == "Example Stall" }
        assertEquals(20_000L, added.amountMinor); assertEquals("EXPENSE", added.direction); assertEquals("account-mpesa", added.accountId)
        assertEquals(530_000L, balance())
    }

    @Test fun theBalanceStillOnlyComesFromMpesaAfterAdding() {
        got("5,000.00", "6,000.00", 8); strange("1,500.00", "4,500.00", 9)
        MoneyCheckReader(context).add(check().gaps.single(), "Example Agent")
        assertEquals(600_000L, balance()); assertTrue(check().gaps.isEmpty())
        paid("500.00", "4,000.00", 10)
        assertEquals(400_000L, balance()); assertTrue(check().gaps.isEmpty())
    }

    @Test fun nothingCanBeAddedWhileMpesaIsSwitchedOff() {
        got("5,000.00", "6,000.00", 8); paid("500.00", "5,300.00", 10)
        assertTrue(check().canAdd)
        PesaTrackDatabase.get(context).writableDatabase.execSQL("UPDATE money_accounts SET enabled=0 WHERE id='account-mpesa'")
        assertFalse(check().canAdd)
    }

    @Test fun lookingChangesNothingSaved() {
        got("5,000.00", "6,000.00", 8); strange("1,500.00", "4,500.00", 9)
        fun saved() = TransactionStore.get(context).transactionsBetween(0L, Long.MAX_VALUE) to
            PesaTrackDatabase.get(context).readableDatabase.rawQuery("SELECT COUNT(*), SUM(balance_minor) FROM account_balance_observations", null)
                .use { it.moveToFirst(); it.getLong(0) to it.getLong(1) }
        val before = saved(); repeat(2) { check() }
        assertEquals(before, saved())
    }

    @Test fun withoutPermissionNoMessageIsOpenedButBalancesAreStillCompared() {
        got("5,000.00", "6,000.00", 8); paid("500.00", "5,300.00", 10)
        SmsAccessConsentStore.setAccepted(context, false)
        check().let { assertFalse(it.messagesRead); assertEquals(1, it.gaps.size) }
    }

    @Test fun messagesThatMovedNoMoneyOrWereReadAreNotCalledSkipped() {
        val fulizaCode = next()
        listOf(
            "${next()} Failed. You have insufficient funds in your M-PESA account to send Ksh500.00. Your M-PESA balance is Ksh20.00.",
            "$fulizaCode Confirmed. Fuliza M-PESA amount is Ksh 500.00. Access Fee charged Ksh 5.00. Total Fuliza M-PESA outstanding amount is Ksh505.00 due on 03/10/26. To check daily charges, Dial *334#OK Select Fuliza M-PESA to Query Charges.",
            "${next()} Confirmed. Ksh 505.00 from your M-PESA has been used to fully pay your outstanding Fuliza M-PESA. Available Fuliza M-PESA limit is Ksh 2,000.00. M-PESA balance is Ksh95.00.",
            "${next()} Confirmed. Your M-Shwari loan has been approved ${day(8)} and Ksh2,000.00 has been deposited to your M-PESA account. New M-PESA balance is Ksh2,100.00.",
            "${next()} Confirmed.Ksh500.00 transferred to M-Shwari account ${day(8)}. M-PESA balance is Ksh8,500.00 .New M-Shwari saving account balance is Ksh500.00. Transaction cost Ksh.0.00",
            "${next()} Confirmed.Ksh500.00 transferred from M-Shwari account ${day(8)}. M-Shwari balance is Ksh0.00 .M-PESA balance is Ksh9,500.00 .Transaction cost Ksh.0.00",
            "${next()} confirmed.You bought Ksh100.00 of airtime ${day(8)}.New M-PESA balance is Ksh8,900.00. Transaction cost, Ksh0.00.",
            "${next()} Confirmed. Transaction TST77OLD01 has been reversed ${day(8)} and Ksh1,000.00 is credited to your M-PESA account. New M-PESA account balance is Ksh10,000.00.",
            "${next()} Confirmed. Your M-PESA balance was Ksh500.00 ${day(8)}.",
            "Get up to Ksh50,000 with M-PESA today. Dial *334# and win big!",
            "Your one time PIN is 123456. Do not share it with anyone."
        ).forEach { body ->
            reset(); inbox.db.delete("sms", null, null)
            receive(body, 8)
            assertEquals(body, emptyList<String>(), check().skipped.map { it.body })
        }
    }

    @Test fun savingsFulizaAndReversalsDoNotRaiseAFalseAlarm() {
        got("5,000.00", "6,000.00", 7)
        receive("${next()} Confirmed.Ksh500.00 transferred to M-Shwari account on 3/9/26 at 8:15 AM. M-PESA balance is Ksh5,500.00 .New M-Shwari saving account balance is Ksh500.00. Transaction cost Ksh.0.00", 8)
        receive("${next()} Confirmed.Ksh500.00 transferred from M-Shwari account on 3/9/26 at 9:15 AM. M-Shwari balance is Ksh0.00 .M-PESA balance is Ksh6,000.00 .Transaction cost Ksh.0.00", 9)
        val shop = next()
        receive("$shop Confirmed. Ksh6,500.00 paid to EXAMPLE SHOP. ${day(10)}.New M-PESA balance is Ksh0.00. Transaction cost, Ksh0.00.", 10)
        receive("$shop Confirmed. Fuliza M-PESA amount is Ksh 500.00. Access Fee charged Ksh 5.00. Total Fuliza M-PESA outstanding amount is Ksh505.00 due on 03/10/26.", 10)
        receive("${next()} Confirmed.You have received Ksh600.00 from SAMPLE PERSON 0700000001 ${day(11)} New M-PESA balance is Ksh600.00.", 11)
        receive("${next()} Confirmed. Ksh 505.00 from your M-PESA has been used to fully pay your outstanding Fuliza M-PESA. Available Fuliza M-PESA limit is Ksh 2,000.00. M-PESA balance is Ksh95.00.", 11)
        assertEquals(emptyList<Any>(), check().gaps)
    }
}
