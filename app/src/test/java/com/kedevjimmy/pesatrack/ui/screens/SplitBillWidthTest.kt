package com.kedevjimmy.pesatrack.ui.screens

import org.junit.Assert.*
import org.junit.Test

class SplitBillWidthTest {
    @Test fun sharedPaymentsUseFullAvailableWidth() {
        assertFalse(usePlatformBillWidth(sharedBill = true))
    }

    @Test fun otherReceivableDialogsKeepExistingSizing() {
        assertTrue(usePlatformBillWidth(sharedBill = false))
    }
}
