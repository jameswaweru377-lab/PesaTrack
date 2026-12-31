package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.model.MpesaService
import com.kedevjimmy.pesatrack.domain.model.MpesaTransactionType

private val accountSuffix = Regex("""\s+for\s+account(?=\s|$|:)""", RegexOption.IGNORE_CASE)
private val paymentTypes = setOf(MpesaTransactionType.PAY_BILL.name, MpesaTransactionType.SENT_MONEY.name)

internal fun paymentTitle(type: String, name: String?): String? {
    if (name == null || type !in paymentTypes) return name
    val marker = accountSuffix.find(name) ?: return name
    return name.take(marker.range.first).trim().ifBlank { name }
}

/** "Ziidi Trader - Equity shares sold", or the loan a repayment without a name went to. */
private fun StoredTransaction.joinedName(): String? {
    val about = evidenceLabel?.substringAfter(" • ", "")?.takeIf(String::isNotBlank) ?: return null
    val done = when (relationType) {
        TransactionStore.RELATION_INVESTMENT_SELL -> "sold"
        TransactionStore.RELATION_INVESTMENT_BUY -> "bought"
        TransactionStore.RELATION_DEBT_REPAYMENT -> return "$about repayment".takeIf { counterparty.isNullOrBlank() }
        else -> return null
    }
    val company = investmentCompanyName(about)
    val what = if (company.contains("fund", true)) "$company $done" else "$company shares $done"
    val through = MpesaService.namedIn(counterparty)?.title ?: paymentTitle(type, counterparty)
    return if (through.isNullOrBlank()) what else "$through - $what"
}

internal fun StoredTransaction.paymentDisplayName(): String? = joinedName() ?:
    evidenceLabel?.takeIf {
        evidenceSource == "verified_paybill_receipt" && evidenceConfidence == "HIGH" && it.isNotBlank()
    } ?: paymentTitle(type, counterparty)
