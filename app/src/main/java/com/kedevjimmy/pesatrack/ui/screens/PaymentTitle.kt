package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.domain.model.MpesaTransactionType

private val accountSuffix = Regex("""\s+for\s+account(?=\s|$|:)""", RegexOption.IGNORE_CASE)
private val paymentTypes = setOf(MpesaTransactionType.PAY_BILL.name, MpesaTransactionType.SENT_MONEY.name)

internal fun paymentTitle(type: String, name: String?): String? {
    if (name == null || type !in paymentTypes) return name
    val marker = accountSuffix.find(name) ?: return name
    return name.take(marker.range.first).trim().ifBlank { name }
}

internal fun StoredTransaction.paymentDisplayName(): String? =
    evidenceLabel?.takeIf {
        evidenceSource == "verified_paybill_receipt" && evidenceConfidence == "HIGH" && it.isNotBlank()
    } ?: paymentTitle(type, counterparty)
