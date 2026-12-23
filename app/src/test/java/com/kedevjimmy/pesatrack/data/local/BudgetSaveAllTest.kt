package com.kedevjimmy.pesatrack.data.local

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.kedevjimmy.pesatrack.domain.everyday.BudgetCadence
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.ingestion.resetIngestionStores
import com.kedevjimmy.pesatrack.ui.screens.readBudgetPlan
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
}
