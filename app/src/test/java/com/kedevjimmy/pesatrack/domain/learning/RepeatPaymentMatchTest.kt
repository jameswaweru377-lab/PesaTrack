package com.kedevjimmy.pesatrack.domain.learning

import org.junit.Assert.*
import org.junit.Test

class RepeatPaymentMatchTest {
    @Test fun invisibleWordSpacingMatchesTheIdentityGraph() {
        assertTrue(RememberedCategoryMatchPolicy.matches("Sample Cafe", null, "SAMPLE\u200BCAFE", null))
        assertFalse(RememberedCategoryMatchPolicy.matches("Sample Cafe", null, "SampleCafe", null))
        assertFalse(RememberedCategoryMatchPolicy.matches("Sample Cafe", null, "Sample Cafe Annex", null))
    }

    @Test fun maskedNumbersCannotBecomeAnExactNameOnlyMatch() {
        assertFalse(RememberedCategoryMatchPolicy.matches("Sample Cafe", "07***111", "Sample Cafe", "07***222"))
        assertFalse(RememberedCategoryMatchPolicy.matches("Sample Cafe", null, "Sample Cafe", "07***222"))
    }
}
