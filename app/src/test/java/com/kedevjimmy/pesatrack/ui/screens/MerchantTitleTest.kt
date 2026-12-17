package com.kedevjimmy.pesatrack.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class MerchantTitleTest {
    @Test fun trailingProviderWordsAreNotPartOfTheShopName() {
        assertEquals("Sample Trading Limited", merchantTitle("Sample Trading Limited for account", true))
        assertEquals("Sample School", merchantTitle("Sample School FOR\u00a0ACCOUNT Repair order", true))
        assertEquals("Acacia Paybill Account", merchantTitle("Acacia Paybill Account for account", true))
    }

    @Test fun unrelatedNamesAndNonPaymentsAreUnchanged() {
        listOf("Tools for Accountants", "For Account", "Sample Account Services").forEach {
            assertEquals(it, merchantTitle(it, true))
        }
        assertEquals("Fund for Account A", merchantTitle("Fund for Account A", false))
    }
}
