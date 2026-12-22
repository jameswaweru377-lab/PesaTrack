package com.kedevjimmy.pesatrack.data.local

import android.app.Application
import android.content.Context
import com.kedevjimmy.pesatrack.domain.model.SmartRule
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.planning.ScheduledBill
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What Home and Plan take off everyday money. All names and amounts are invented. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class MoneyLeftCommitmentsTest {
    private lateinit var app: Context
    private val now = 1_800_000_000_000L
    private val payday = now + TimeUnit.DAYS.toMillis(10)

    @Before fun setup() {
        app = RuntimeEnvironment.getApplication()
        clear()
    }

    @After fun clear() {
        PesaTrackDatabase.resetForTests()
        app.deleteDatabase("pesatrack.db")
        app.getSharedPreferences("salary_forecast_inputs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun commitment(id: String, category: TransactionCategory, remaining: Long) =
        CommitmentProgress(id, id, category.name, remaining, 0L, remaining)

    private fun snapshot(cycleStart: Long) = PayCycleSnapshot(
        cycle = PayCycle("cycle-$cycleStart", cycleStart, now, null, 5_000_000L, 0L, null, "OPEN"),
        startingFundsMinor = 5_000_000L, additionalIncomeMinor = 0L, spentMinor = 0L, feesMinor = 0L,
        savingsMinor = 0L, remainingCommitmentsMinor = 1_700_000L, availableToLiveMinor = 0L,
        safeTodayMinor = null, estimatedDaysRemaining = null,
        commitments = listOf(
            commitment("rent", TransactionCategory.RENT, 1_000_000L),
            commitment("water", TransactionCategory.WATER, 200_000L),
            commitment("goal", TransactionCategory.SAVINGS, 500_000L),
            commitment("paid", TransactionCategory.INTERNET, 0L)
        ),
        pendingSalary = null, userProtectedMinor = 300_000L
    )

    @Test fun scheduledBillsAreNotCountedTwiceAndPlannedSavingsAreNotTakenOff() {
        val water = ScheduledBill(
            SmartRule("water", "Fictional Water", TransactionCategory.WATER, plannedAmountMinor = 200_000L),
            remainingMinor = 150_000L, dueDay = 15, reminders = false, paidMinor = 50_000L
        )
        val value = SalaryForecastRepository(app).moneyLeftCommitments(snapshot(7L), listOf(water))
        assertEquals(listOf(1_000_000L), value.undatedMinor)
        assertEquals(listOf("water"), value.bills.map { it.id })
        assertEquals(200_000L, value.bills.single().amountPerOccurrenceMinor)
        assertEquals(50_000L, value.bills.single().paidMinorThisMonth)
        assertEquals(15, value.bills.single().dayOfMonth)
        assertEquals(300_000L, value.setAsideMinor)
        assertNull(value.confirmedPaydayEpochMs)
    }

    @Test fun confirmedPaydayBelongsToItsPayCycleAndRefreshesTheScreens() {
        val repository = SalaryForecastRepository(app)
        val before = LedgerUpdateBus.state.value.revision
        repository.confirm(payday, 5_000_000L, null, null, 7L, now)
        assertNotEquals(before, LedgerUpdateBus.state.value.revision)
        assertEquals(payday, repository.moneyLeftCommitments(snapshot(7L), emptyList()).confirmedPaydayEpochMs)
        assertNull(repository.moneyLeftCommitments(snapshot(8L), emptyList()).confirmedPaydayEpochMs)
    }
}
