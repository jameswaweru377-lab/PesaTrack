package com.kedevjimmy.pesatrack.ui.screens

import org.junit.Assert.*
import org.junit.Test

class CategoryArcTest {
    @Test fun proportionsPreserveTheEntireRing() {
        val parts = categoryFractions(listOf(75_000L, 25_000L))
        assertEquals(listOf(.75f, .25f), parts)
        assertEquals(listOf(.5f, .5f), categoryFractions(listOf(Long.MAX_VALUE, Long.MAX_VALUE)))
    }
    @Test fun invalidOrMissingDataDoesNotDrawACompleteChart() {
        assertTrue(categoryFractions(emptyList()).isEmpty())
        assertTrue(categoryFractions(listOf(0L)).isEmpty())
        assertTrue(categoryFractions(listOf(1L, -1L)).isEmpty())
    }
}
