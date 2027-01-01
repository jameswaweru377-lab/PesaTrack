package com.kedevjimmy.pesatrack.data.local

import android.app.Application
import android.content.Context
import com.kedevjimmy.pesatrack.domain.model.SmartRule
import com.kedevjimmy.pesatrack.ingestion.resetIngestionStores
import java.time.Instant
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Recording a salary by hand (owner decisions, 1 January 2027). All names and amounts are invented. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class SalaryPaydayTest {
    private lateinit var app: Context
    private lateinit var salaries: SalaryReceiptRepository
    private lateinit var rule: SmartRule
    private fun at(time: String) = Instant.parse(time).toEpochMilli()
    private val payday = at("2026-11-26T04:42:00Z")

    @Before fun setup() {
        app = RuntimeEnvironment.getApplication()
        clear()
        salaries = SalaryReceiptRepository(app)
        rule = salaries.saveSource(null, "Example employer", AccountStore.DEFAULT_MPESA_ID, 6_500_000, 25, 28)
    }

    @After fun clear() {
        resetIngestionStores()
        app.deleteDatabase("pesatrack.db")
        listOf("salary_extras", "pesatrack_preferences").forEach { app.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun cycles() = PayCycleStore.get(app).listCycles()

    @Test fun setupKeepsTheUsualAmountAndTheDays() {
        val saved = RuleStore.get(app).getById(rule.id)!!
        assertEquals(6_500_000L, saved.plannedAmountMinor)
        assertEquals(25 to 28, saved.payWindowStartDay to saved.payWindowEndDay)
        assertTrue(saved.startsPayCycle)
        // Changing the days keeps the same rule, so past salaries stay with it.
        assertEquals(rule.id, salaries.saveSource(saved, "Example employer", AccountStore.DEFAULT_MPESA_ID, 7_000_000, 28, 2).id)
        assertEquals(1, RuleStore.get(app).listRules(true).count { it.startsPayCycle })
    }

    @Test fun theDayTheTimeAndTheExtraAreKept() {
        assertTrue(salaries.recordManualSalary(7_000_000, payday, rule, SalaryExtra(500_000, SalaryExtraKind.BONUS)))
        val saved = salaries.receipts(rule.id).single()
        assertEquals(payday, saved.receivedAtEpochMs)
        // One payment of 70,000 with 5,000 of it noted as extra. Nothing is counted twice.
        assertEquals(7_000_000L, saved.amountMinor)
        assertEquals(SalaryExtra(500_000, SalaryExtraKind.BONUS), saved.extra)
        assertEquals(7_000_000L, cycles().single().openingIncomeMinor)
        assertEquals("The usual amount stays", 6_500_000L, RuleStore.get(app).getById(rule.id)!!.plannedAmountMinor)
    }

    @Test fun aBonusSoonAfterDoesNotStartANewPayCycle() {
        assertTrue(salaries.recordManualSalary(6_500_000, payday, rule))
        assertTrue(salaries.recordManualSalary(500_000, at("2026-11-29T09:00:00Z"), rule))
        assertEquals(listOf(payday), cycles().map { it.startEpochMs })
        assertEquals(listOf(6_500_000L), salaries.receipts(rule.id).map { it.amountMinor })
        assertEquals(payday, TransactionStore.get(app).latestSalaryReceipt(rule.id)?.occurredAtEpochMs)
        // The next month's salary still does.
        assertTrue(salaries.recordManualSalary(6_500_000, at("2026-12-26T05:00:00Z"), rule))
        assertEquals(2, cycles().size)
    }

    @Test fun anExtraCanBeNotedLaterAndGoesAwayWithTheSalary() {
        salaries.recordManualSalary(7_000_000, payday, rule)
        val first = salaries.receipts(rule.id).single()
        salaries.noteExtra(first, SalaryExtra(500_000, SalaryExtraKind.OVERTIME))
        assertEquals(500_000L, salaries.receipts(rule.id).single().extra?.amountMinor)
        assertThrows(IllegalArgumentException::class.java) { salaries.noteExtra(first, SalaryExtra(7_000_000, SalaryExtraKind.BONUS)) }
        assertTrue(salaries.removeSalary(first.transactionId, rule.id))
        assertNull(SalaryExtras(app).of(first.transactionId, 7_000_000))
    }

    @Test fun aDamagedExtraIsIgnored() {
        val prefs = app.getSharedPreferences("salary_extras", Context.MODE_PRIVATE)
        listOf("", "abc|BONUS", "500|GIFT", "-5|BONUS", "9000000|BONUS", "500").forEachIndexed { index, value ->
            prefs.edit().putString("$index", value).commit()
            assertNull(value, SalaryExtras(app).of(index.toLong(), 7_000_000))
        }
    }

    @Test fun moneyIsCountedToPaydayOnlyForAPersonWithASalary() {
        assertFalse(MoneyPeriod.byMonth(app, hasPayday = true))
        assertTrue(MoneyPeriod.byMonth(app, hasPayday = false))
        MoneyPeriod.choose(app, byMonth = true)
        assertTrue(MoneyPeriod.byMonth(app, hasPayday = true))
        MoneyPeriod.choose(app, byMonth = false)
        assertFalse(MoneyPeriod.byMonth(app, hasPayday = false))
    }
}
