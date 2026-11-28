package com.kedevjimmy.pesatrack.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApprovedTransactionDetailStyleTest {
    @Test fun groceryAndFruitCategoriesUseApprovedIllustration() {
        assertTrue(isGroceryHeroCategory("GROCERIES", "Groceries"))
        assertTrue(isGroceryHeroCategory("custom-fruit", "Fruits"))
        assertTrue(isGroceryHeroCategory("custom-produce", "Fruits and vegetables"))
    }

    @Test fun unrelatedTransactionsDoNotShowGroceryArt() {
        assertFalse(isGroceryHeroCategory("TRANSPORT", "Transport"))
        assertFalse(isGroceryHeroCategory("EATING_OUT", "Eating out"))
        assertFalse(isGroceryHeroCategory("OTHER", "Other"))
    }
}
