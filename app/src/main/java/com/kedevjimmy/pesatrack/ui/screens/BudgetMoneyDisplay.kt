package com.kedevjimmy.pesatrack.ui.screens


/**
 * Budget display only: preserve exact cents from the integer-minor-unit ledger.
 * This does not alter budget limits or spending calculations.
 */
internal fun formatBudgetMoney(minor: Long): String = com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat.amount(minor)
