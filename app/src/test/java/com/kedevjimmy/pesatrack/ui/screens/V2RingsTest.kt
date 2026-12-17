package com.kedevjimmy.pesatrack.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V2RingsTest {
    @Test
    fun ringArcNeverPassesAFullCircleButOverLimitIsStillFlagged() {
        assertNull(ringFraction(null))
        assertEquals(0f, ringFraction(0)!!, 0f)
        assertEquals(0.42f, ringFraction(42)!!, 0.0001f)
        assertEquals(1f, ringFraction(180)!!, 0f)
        assertFalse(ringOverLimit(100))
        assertTrue(ringOverLimit(101))
        assertFalse(ringOverLimit(null))
    }
}
