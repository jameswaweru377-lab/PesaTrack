package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.data.local.BalanceCheckRecord
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class AccountChecksTest {
    private val zone = TimeZone.getDefault()
    private val day = 86_400_000L
    /** 31 December 2026, 23:59 in Nairobi. */
    private val lastMinute = 1_798_750_740_000L

    @Before fun phoneOnAnotherZone() = TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    @After fun restore() = TimeZone.setDefault(zone)

    @Test fun aCheckIsFreshForThirtyKenyanDays() {
        assertEquals(CheckAge.NEVER, checkAge(null, lastMinute))
        assertEquals(CheckAge.FRESH, checkAge(lastMinute, lastMinute))
        assertEquals(CheckAge.FRESH, checkAge(lastMinute, lastMinute + 30 * day))
        assertEquals("One minute later it is the next day in Kenya", CheckAge.OLD, checkAge(lastMinute, lastMinute + 30 * day + 60_000L))
    }

    @Test fun onlyAShortfallIsMissing() {
        assertEquals(60_000L, BalanceCheckRecord(1, 4_760_000, 4_820_000).missingMinor)
        assertNull(BalanceCheckRecord(1, 4_820_000, 4_820_000).missingMinor)
        assertNull("More money is not a missing payment", BalanceCheckRecord(1, 4_880_000, 4_820_000).missingMinor)
        assertNull("Nothing to compare with", BalanceCheckRecord(1, 4_880_000, null).missingMinor)
        assertNull("Too large to trust", BalanceCheckRecord(1, Long.MIN_VALUE, 1).missingMinor)
    }
}
