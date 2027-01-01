package com.kedevjimmy.pesatrack.planning

import android.app.Application
import android.content.ContentValues
import android.content.Context
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.ingestion.resetIngestionStores
import java.time.Instant
import java.util.Calendar
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Which bills a reminder is due for. Three days' notice; every time is 9 in the morning in Kenya. All invented. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class BillRemindersDueTest {
    private lateinit var app: Context
    private val zone = TimeZone.getDefault()

    @Before fun setup() { app = RuntimeEnvironment.getApplication(); reset() }
    @After fun cleanup() { reset(); TimeZone.setDefault(zone) }

    private fun reset() {
        resetIngestionStores()
        app.deleteDatabase("pesatrack.db")
        prefs().edit().clear().commit()
    }

    private fun prefs() = app.getSharedPreferences("bill_schedules", Context.MODE_PRIVATE)
    private fun at(day: String) = Instant.parse("${day}T06:00:00Z").toEpochMilli()

    private fun rent(day: Int = 1, weekday: Int? = null, reminders: Boolean = true) {
        prefs().edit().putBoolean("bill:rent", true).putBoolean("enabled:rent", reminders).apply {
            if (weekday == null) putString("cadence:rent", "MONTHLY").putInt("day:rent", day)
            else putString("cadence:rent", "WEEKLY").putInt("weekday:rent", weekday)
        }.commit()
        PesaTrackDatabase.get(app).writableDatabase.insertOrThrow("smart_rules", null, ContentValues().apply {
            put("id", "rent"); put("name", "Fictional Rent"); put("category", "RENT"); put("direction", "EXPENSE")
            put("preset", "OTHER_RECURRING"); put("planned_amount_minor", 1_000_000L)
            put("created_at_epoch_ms", 1L); put("updated_at_epoch_ms", 1L)
        })
    }

    private fun paid(day: String, amount: Long = 1_000_000L) {
        PesaTrackDatabase.get(app).writableDatabase.insertOrThrow("transactions", null, ContentValues().apply {
            put("transaction_code", day); put("fingerprint", day); put("type", "PAY_BILL"); put("amount_minor", amount)
            put("fee_minor", 0L); put("counterparty", "Fictional Rent"); put("occurred_at_epoch_ms", at(day))
            put("received_at_epoch_ms", at(day)); put("created_at_epoch_ms", at(day)); put("source_kind", "historical_sms")
            put("direction", "EXPENSE"); put("category", "RENT"); put("review_state", "USER_CLASSIFIED"); put("rule_id", "rent")
        })
    }

    /** The earlier reminder for a bill due that day went out. */
    private fun reminded(day: String) =
        prefs().edit().putBoolean("sent:rent:" + Instant.parse("${day}T20:59:00Z").toEpochMilli(), true).commit()

    /** "2027-01-01" for a bill coming up, "late 2027-01-01" for one just missed. */
    private fun due(day: String) = BillSchedules(app).remindersDue(at(day)).map {
        (if (it.late) "late " else "") + Instant.ofEpochMilli(it.dueEpochMs).atZone(java.time.ZoneId.of("Africa/Nairobi")).toLocalDate()
    }

    @Test fun rentOnTheFirstIsMentionedBeforeTheMonthEnds() {
        rent(); paid("2026-12-01")
        assertEquals(emptyList<String>(), due("2026-12-28"))
        assertEquals(listOf("2027-01-01"), due("2026-12-30"))
        assertEquals(listOf("2027-01-01"), due("2027-01-01"))
    }

    @Test fun rentAlreadyPaidAheadIsNotMentioned() {
        rent(); paid("2026-12-01"); paid("2026-12-29")
        assertEquals(emptyList<String>(), due("2026-12-30"))
        assertEquals(emptyList<String>(), due("2027-01-02"))
    }

    @Test fun aMissedBillIsMentionedForThreeDaysThenLeftAlone() {
        rent(); paid("2026-12-01")
        assertEquals("A bill just added is not called missed", emptyList<String>(), due("2027-01-02"))
        reminded("2027-01-01")
        assertEquals(listOf("late 2027-01-01"), due("2027-01-02"))
        assertEquals(listOf("late 2027-01-01"), due("2027-01-04"))
        assertEquals(emptyList<String>(), due("2027-01-06"))
    }

    @Test fun aPaidBillIsNeverCalledMissedEvenWhenItCostALittleLess() {
        rent(); paid("2026-12-01"); paid("2027-01-01", 950_000L); reminded("2027-01-01"); reminded("2027-02-01")
        assertEquals(emptyList<String>(), due("2027-01-02"))
        BillSchedules(app).markPaid("rent", at("2027-02-01"))
        assertEquals(emptyList<String>(), due("2027-02-02"))
    }

    @Test fun aBillMissedOnTheLastDayIsMentionedInTheNewMonthUnlessPaidSince() {
        rent(day = 31); paid("2026-11-30"); reminded("2026-12-31")
        assertEquals(listOf("late 2026-12-31"), due("2027-01-02"))
        paid("2027-01-02")
        assertEquals(emptyList<String>(), due("2027-01-03"))
    }

    @Test fun weeklyBillsCrossTheMonthToo() {
        rent(weekday = Calendar.FRIDAY) // 1 January 2027 is a Friday.
        listOf("2026-12-04", "2026-12-11", "2026-12-18", "2026-12-25").forEach { paid(it) }
        assertEquals(listOf("2027-01-01"), due("2026-12-30"))
    }

    @Test fun aBillWithoutRemindersStaysQuiet() {
        rent(reminders = false); reminded("2027-01-01")
        assertEquals(emptyList<String>(), due("2026-12-30"))
        assertEquals(emptyList<String>(), due("2027-01-02"))
    }

    @Test fun kenyanDaysAreUsedOnAPhoneSetElsewhere() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        rent(); paid("2026-12-01")
        assertEquals(listOf("2027-01-01"), due("2026-12-30"))
    }
}
