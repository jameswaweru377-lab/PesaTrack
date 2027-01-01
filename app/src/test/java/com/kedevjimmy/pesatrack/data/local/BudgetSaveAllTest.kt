package com.kedevjimmy.pesatrack.data.local

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kedevjimmy.pesatrack.domain.everyday.BudgetCadence
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import com.kedevjimmy.pesatrack.ingestion.resetIngestionStores
import com.kedevjimmy.pesatrack.ui.screens.readBudgetPlan
import java.util.Calendar
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [28])
class BudgetSaveAllTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val food = TransactionCategory.GROCERIES.name
    private val bus = TransactionCategory.TRANSPORT.name

    @Before fun start() = resetIngestionStores()
    @After fun end() = resetIngestionStores()

    private fun limits() = BudgetStore.get(context).list().associate { it.categoryId to it.baseLimitMinor }

    @Test fun everyLimitIsSavedAndOthersAreLeftAlone() {
        BudgetStore.get(context).save(TransactionCategory.RENT.name, 2_400_000L)
        BudgetStore.get(context).saveAll(mapOf(food to 2_200_000L, bus to 900_000L))
        assertEquals(mapOf(TransactionCategory.RENT.name to 2_400_000L, food to 2_200_000L, bus to 900_000L), limits())
    }

    @Test fun oneBadLimitSavesNothing() {
        BudgetStore.get(context).save(food, 1_000_000L)
        assertTrue(runCatching { BudgetStore.get(context).saveAll(linkedMapOf(food to 2_200_000L, bus to 0L)) }.isFailure)
        assertEquals(mapOf(food to 1_000_000L), limits())
    }

    @Test fun aWeeklyLimitIsNotOfferedForSharing() {
        BudgetStore.get(context).saveAll(mapOf(food to 1_000_000L, bus to 200_000L))
        FlexibleBudgetRepository(context).save(bus, BudgetCadence.WEEKLY, 1, false)
        val plan = readBudgetPlan(context)
        assertTrue(plan.groups.none { it.id == bus })
        assertEquals(listOf(CategoryStore.get(context).labelFor(bus)), plan.ownPeriod)
        assertEquals(mapOf(food to 1_000_000L), plan.firstShares())
    }

    @Test fun moneyInAndMoneyOutUseTheSameKenyanMonthOnAnyPhone() {
        val phone = TimeZone.getDefault()
        val wallet = AccountStore.DEFAULT_CASH_ID
        // Midnight in Kenya at the start of last month, while a phone on UTC is still in the month before.
        val lastMonth = Calendar.getInstance(LedgerClock.zone).apply {
            set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); add(Calendar.MONTH, -1)
        }.timeInMillis
        val store = EverydayMoneyStore(context)
        val minute = 60_000L
        store.addEntry("in-before", wallet, 7_000_000L, lastMonth - minute, "Example Employer", TransactionCategory.INCOME.name, true)
        store.addEntry("in-after", wallet, 8_000_000L, lastMonth + minute, "Example Employer", TransactionCategory.INCOME.name, true)
        store.addEntry("rent-before", wallet, 2_000_000L, lastMonth - minute, "Example Homes", TransactionCategory.RENT.name, false)
        store.addEntry("rent-after", wallet, 2_400_000L, lastMonth + minute, "Example Homes", TransactionCategory.RENT.name, false)
        try {
            for (zone in listOf("UTC", "America/New_York", "Asia/Tokyo", "Africa/Nairobi")) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone))
                val plan = readBudgetPlan(context)
                assertEquals(zone, 8_000_000L, plan.lastIncomeMinor)
                assertEquals(zone, 7_500_000L, plan.usualIncomeMinor)
                assertEquals(zone, mapOf(TransactionCategory.RENT.name to 2_400_000L), plan.firstShares())
            }
        } finally { TimeZone.setDefault(phone) }
    }
}
