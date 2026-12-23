package com.kedevjimmy.pesatrack.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BudgetPlanTest {
    @Test fun whatIsLeftFollowsEveryShare() {
        assertEquals(900_000L, leftToShare(8_200_000L, mapOf("a" to 2_400_000L, "b" to 4_900_000L)))
        assertEquals(-100L, leftToShare(1_000L, mapOf("a" to 1_100L)))
        assertNull(leftToShare(1_000L, mapOf("a" to Long.MAX_VALUE, "b" to 1L)))
    }

    @Test fun aSliderStopsOnRoundFiguresAndNeverRemovesALimit() {
        assertEquals(50_000L, shareStep(8_200_000L))
        assertEquals(10_000L, shareStep(1_500_000L))
        assertEquals(2_200_000L, roundShare(2_218_400L, 50_000L, false))
        assertEquals(0L, roundShare(900L, 50_000L, false))
        assertEquals("Taking a limit away is done on Budgets, not by sliding", 50_000L, roundShare(0L, 50_000L, true))
    }

    @Test fun keysTypeWholeShillings() {
        assertEquals(8_200_000L, listOf("8", "2", "000").fold(0L, ::typeShillings))
        assertEquals(0L, typeShillings(0L, "000"))
        assertEquals(0L, typeShillings(500L, ERASE))
        assertEquals("Cents from last month go away once a key is pressed", 82_000_100L, typeShillings(8_200_050L, "1"))
        assertEquals(820_000L, typeShillings(8_200_000L, ERASE))
        assertEquals(99_999_999_900L, typeShillings(99_999_999_900L, "9"))
    }

    @Test fun slidersStartFromTheLimitThenLastMonth() {
        val start = BudgetPlanStart(null, null, listOf(BudgetPlanGroup("a", "A", 300L, 500L), BudgetPlanGroup("b", "B", 300L, null), BudgetPlanGroup("c", "C", 0L, null)), emptyList())
        assertEquals(mapOf("a" to 500L, "b" to 300L), start.firstShares())
    }
}
