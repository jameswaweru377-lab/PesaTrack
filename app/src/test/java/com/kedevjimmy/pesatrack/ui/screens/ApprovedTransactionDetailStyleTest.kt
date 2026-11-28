package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApprovedTransactionDetailStyleTest {
    @Test fun groceryAndFruitCategoriesUseApprovedIllustration() {
        assertTrue(isGroceryHeroCategory("GROCERIES", "Groceries"))
        assertTrue(isGroceryHeroCategory("custom-fruit", "Fruits"))
        assertTrue(isGroceryHeroCategory("custom-produce", "Fruits and vegetables"))
    }

    @Test fun everyBuiltInCategoryHasItsOwnArtwork() {
        val categories = TransactionCategory.entries.filter { it.name != "LUNCH" }
        val art = categories.map { transactionHeroResource(it.name, it.name) }
        assertEquals(categories.size, art.distinct().size)
        assertEquals(R.drawable.transaction_hero_transfer, transactionHeroResource("TRANSFER", "Transfer"))
        assertEquals(R.drawable.transaction_grocery_hero, transactionHeroResource("custom", "Fruits"))
        assertEquals(R.drawable.transaction_hero_other, transactionHeroResource("custom", "Other expense"))
    }

    @Test fun unrelatedTransactionsDoNotShowGroceryArt() {
        assertFalse(isGroceryHeroCategory("TRANSPORT", "Transport"))
        assertFalse(isGroceryHeroCategory("EATING_OUT", "Eating out"))
        assertFalse(isGroceryHeroCategory("OTHER", "Other"))
    }
}
