package com.kedevjimmy.pesatrack.ingestion

import com.kedevjimmy.pesatrack.domain.ingestion.FinancialSmsSenderPolicy
import com.kedevjimmy.pesatrack.domain.model.KenyanBankDirectory
import com.kedevjimmy.pesatrack.domain.model.KesMoneyInput

/** A receipt is evidence about a merchant. It never authorizes a credit. */
internal data class PartnerReceipt(
    val code: String,
    val minor: Long,
    val till: String,
    val bank: String,
    val merchant: String?
) {
    val acknowledgement get() = merchant != null

    companion object {
        private const val MONEY = """(?:KES|KSHS?\.?)\s*((?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\.[0-9]{1,2})?)"""
        private val wallet = Regex(
            """^([A-Z0-9]{10})\s+Confirmed[.,]?\s*""" + MONEY +
                """\s+(?:sent|paid)\s+to\s+(.{1,80}?)\s+pay\s*bill\b.{0,45}?\s+for\s+account\s+([0-9]{4,20})\s+on\b""",
            RegexOption.IGNORE_CASE
        )
        private val receipt = Regex(
            """^Confirmed[.,:]?\s+Payment\s+of\s+""" + MONEY +
                """\s+to\s+(.{1,90}?)\s*,?\s+till\s+(?:number|no\.?|#)\s*:?\s*([0-9]{4,20})\s+has\s+been\s+received[.,]?\s+Ref(?:erence)?[.:# ]+([A-Z0-9]{10})(?=[\s.,]|$)""",
            RegexOption.IGNORE_CASE
        )

        fun parse(sender: String?, body: String): PartnerReceipt? {
            val text = body.trim().replace(Regex("\\s+"), " ")
            if (FinancialSmsSenderPolicy.normalize(sender) == "MPESA") {
                val (code, amount, provider, till) = wallet.find(text)?.destructured ?: return null
                val bank = KenyanBankDirectory.matchSender(provider)?.id ?: return null
                return PartnerReceipt(code.uppercase(), KesMoneyInput.parse(amount) ?: return null, till, bank, null)
            }
            val bank = KenyanBankDirectory.matchSender(sender)?.id ?: return null
            val (amount, merchant, till, code) = receipt.find(text)?.destructured ?: return null
            return PartnerReceipt(code.uppercase(), KesMoneyInput.parse(amount) ?: return null, till, bank, merchant.trim())
        }

        fun match(rows: List<PartnerReceipt>, postedMinor: Long): String? {
            val distinct = rows.distinct()
            val payment = distinct.singleOrNull { !it.acknowledgement } ?: return null
            val confirmation = distinct.singleOrNull { it.acknowledgement } ?: return null
            return confirmation.merchant?.takeIf {
                postedMinor > 0L && payment.minor == postedMinor && confirmation.copy(merchant = null) == payment
            }
        }
    }
}
