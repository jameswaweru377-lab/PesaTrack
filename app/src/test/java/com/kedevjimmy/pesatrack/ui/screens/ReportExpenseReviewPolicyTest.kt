package com.kedevjimmy.pesatrack.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class ReportExpenseReviewPolicyTest {
    @Test fun `largest review contains only eligible real expense legs and stable ties`() {
        val rows = listOf(
            row(7, 500), row(6, 800), row(3, 800),
            row(2, 900).copy(isExpense = false),
            row(9, 900).copy(isRefund = true),
            row(8, 950).copy(hasAllocations = true),
            row(5, 0)
        )
        assertEquals(listOf(3L, 6L, 7L), reportLargestExpenses(rows).map { it.id })
    }

    @Test fun `uncategorized review never silently includes Other or excluded money`() {
        val rows = listOf(
            row(1, 500).copy(category = "UNCATEGORIZED"),
            row(2, 900),
            row(3, 950).copy(category = "UNCATEGORIZED", isRefund = true),
            row(4, 300).copy(category = "UNCATEGORIZED")
        )
        assertEquals(listOf(1L, 4L), reportUncategorizedExpenses(rows).map { it.id })
        assertEquals(listOf(2L, 1L, 4L), reportBroadCategoryExpenses(rows).map { it.id })
    }

    @Test fun `payments share an answer only when they are surely the same payee`() {
        fun unsorted(id: Long, amount: Long, name: String?, phone: String? = null) =
            row(id, amount).copy(category = "UNCATEGORIZED", counterparty = name, phone = phone, type = "BUY_GOODS")
        val payees = unsortedPayees(listOf(
            unsorted(1, 300, "Sample Shop"), unsorted(2, 400, " SAMPLE  shop"),
            unsorted(3, 600, "Jirani", "0712345678"), unsorted(4, 100, "Jirani", "0798765432"),
            unsorted(5, 90, null), unsorted(6, 80, null),
            row(7, 5000)
        ))
        assertEquals(listOf(700L, 600L, 100L, 90L, 80L), payees.map { it.totalMinor })
        assertEquals(listOf(2L, 1L), payees.first().payments.map { it.id })
        assertEquals(listOf("Jirani", "Jirani", null, null), payees.drop(1).map { it.name })
        assertEquals("BUY_GOODS", payees.first().type)
    }

    private fun row(id: Long, amount: Long) = ReportReviewCandidate(
        id = id,
        counterparty = "Invented merchant",
        amountMinor = amount,
        category = "OTHER",
        isExpense = true,
        isRefund = false,
        hasAllocations = false
    )
}
