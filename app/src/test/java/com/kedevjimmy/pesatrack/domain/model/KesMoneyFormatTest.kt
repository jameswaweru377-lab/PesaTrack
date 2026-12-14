package com.kedevjimmy.pesatrack.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class KesMoneyFormatTest {
    @Test fun wholeShillingsHaveNoDecimals() {
        assertEquals("KES 0", KesMoneyFormat.amount(0L))
        assertEquals("KES 1,500", KesMoneyFormat.amount(150_000L))
        assertEquals("KES 2,000", KesMoneyFormat.amount(200_000L))
    }

    @Test fun centsAlwaysShowTwoPlacesAndAreNeverRounded() {
        assertEquals("KES 0.01", KesMoneyFormat.amount(1L))
        assertEquals("KES 0.50", KesMoneyFormat.amount(50L))
        assertEquals("KES 1,234.50", KesMoneyFormat.amount(123_450L))
        assertEquals("KES 1,234.56", KesMoneyFormat.amount(123_456L))
        assertEquals("KES 1,234.99", KesMoneyFormat.amount(123_499L))
    }

    @Test fun negativesUseOneSignStyle() {
        assertEquals("−KES 50", KesMoneyFormat.amount(-5_000L))
        assertEquals("−KES 0.50", KesMoneyFormat.amount(-50L))
        assertEquals("−0.50", KesMoneyFormat.number(-50L))
    }

    @Test fun signedAddsPlusOnlyForPositiveAmounts() {
        assertEquals("+KES 1,000", KesMoneyFormat.signed(100_000L))
        assertEquals("−KES 1,000", KesMoneyFormat.signed(-100_000L))
        assertEquals("KES 0", KesMoneyFormat.signed(0L))
    }

    @Test fun phoneLanguageDoesNotChangeSeparators() {
        val saved = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.FRANCE)
            assertEquals("KES 1,234,567.89", KesMoneyFormat.amount(123_456_789L))
        } finally {
            java.util.Locale.setDefault(saved)
        }
    }

    @Test fun extremeValuesStayExact() {
        assertEquals("KES 92,233,720,368,547,758.07", KesMoneyFormat.amount(Long.MAX_VALUE))
        assertEquals("−KES 92,233,720,368,547,758.08", KesMoneyFormat.amount(Long.MIN_VALUE))
    }

    @Test fun subtotalModeAlwaysShowsCents() {
        assertEquals("KES 51,057.00", KesMoneyFormat.amountWithCents(5_105_700L))
        assertEquals("−KES 0.50", KesMoneyFormat.amountWithCents(-50L))
    }

    @Test fun differencesBeyondLongRangeStayExact() {
        val delta = java.math.BigInteger.valueOf(Long.MAX_VALUE).add(java.math.BigInteger.ONE)
        assertEquals("+KES 92,233,720,368,547,758.08", KesMoneyFormat.signed(delta))
        assertEquals("−KES 92,233,720,368,547,758.08", KesMoneyFormat.amount(delta.negate()))
    }
}
