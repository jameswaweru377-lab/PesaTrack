package com.kedevjimmy.pesatrack.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KesMoneyInputTest {
    @Test fun acceptsPlainAndGroupedShillings() {
        assertEquals(150_000L, KesMoneyInput.parse("1500"))
        assertEquals(150_000L, KesMoneyInput.parse("1,500"))
        assertEquals(123_450L, KesMoneyInput.parse("1,234.5"))
        assertEquals(123_456L, KesMoneyInput.parse(" 1234.56 "))
        assertEquals(0L, KesMoneyInput.parse("0"))
        assertEquals(50L, KesMoneyInput.parse("0.50"))
    }

    @Test fun commasAreDisplayGroupingOnly() {
        // The amount field regroups digits on screen, so a stray comma the
        // person typed is not part of the value they see.
        assertEquals(12_300L, KesMoneyInput.parse("1,23"))
    }

    @Test fun rejectsInputThatUsedToBeSilentlyAcceptedOrRounded() {
        for (bad in listOf(
            "-500", "+500", "1e3", "1E3", "12.345", "1.005", "", " ", ".5", "5.",
            "1 000", "KES 100", "NaN", "Infinity", "0x10", "١٢٣", "1.2.3", ",", "100,"
        )) {
            assertNull(bad, KesMoneyInput.parse(bad))
        }
    }

    @Test fun rejectsAmountsTooLargeToStoreSafely() {
        assertEquals(99_999_999_999_999_999L, KesMoneyInput.parse("999999999999999.99"))
        assertNull(KesMoneyInput.parse("1000000000000000"))
        assertNull(KesMoneyInput.parse("92233720368547758.08"))
    }

    @Test fun signedVariantOnlyAddsALeadingMinus() {
        assertEquals(-50_000L, KesMoneyInput.parseSigned("-500"))
        assertEquals(50_000L, KesMoneyInput.parseSigned("500"))
        assertNull(KesMoneyInput.parseSigned("+500"))
        assertNull(KesMoneyInput.parseSigned("--500"))
        assertNull(KesMoneyInput.parseSigned("-1e3"))
    }

    @Test fun formatMessageGivesAnExampleRatherThanAZeroRule() {
        assertEquals(true, KesMoneyInput.FORMAT_MESSAGE.contains("1,500.50"))
        assertEquals(false, KesMoneyInput.FORMAT_MESSAGE.contains("zero"))
    }
}
