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
        private const val MONEY = """(?:KES|KSHS?)\.?\s*((?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\.[0-9]{1,2})?)"""
        private val wallet = Regex(
            """^([A-Z0-9]{10})\s+Confirmed[.,]?\s*""" + MONEY +
                """\s+(?:sent|paid)\s+to\s+(.{1,80}?)(?:\s+pay\s*bill\b.{0,45}?|\s+C2B)?\s+for\s+account\s+([0-9]{4,20})\s+on\b""",
            RegexOption.IGNORE_CASE
        )
        private val received = Regex(
            "^" + MONEY + """\s+sent\s+to\s+(.{1,40}?)\s+pay\s*bill\s+[0-9]{4,20}\s+for\s+account\s+.{1,90}?\s+has\s+been\s+received\b.{0,60}?\bM-?PESA\s+ref[.:# ]+[A-Z0-9]{10}(?=[\s.,]|$)""",
            RegexOption.IGNORE_CASE
        )
        private val receipt = Regex(
            """^Confirmed[.,:]?\s+Payment\s+of\s+""" + MONEY +
                """\s+to\s+(.{1,90}?)\s*,?\s+till\s+(?:number|no\.?|#)\s*:?\s*([0-9]{4,20})\s+has\s+been\s+received[.,]?\s+Ref(?:erence)?[.:# ]+([A-Z0-9]{10})(?=[\s.,]|$)""",
            RegexOption.IGNORE_CASE
        )

        private val paidToAccount = Regex(
            "^" + MONEY + """\s+paid\s+to\s+(.{1,90}?)\s+\(Acc\.?\s*([0-9]{4,20})\)\s+on\s+.{1,30}?\s+Ref[.:# ]+([A-Z0-9]{10})(?=[\s.,]|$)""",
            RegexOption.IGNORE_CASE
        )
        private val receivedInAccount = Regex(
            """^(?:Confirmed[.,]?\s+)?""" + MONEY +
                """\s+received\s+in\s+a/c\s+(.{1,90}?)\s+([0-9][0-9*]{3,19})\s+on\s+.{1,30}?\s+M-?PESA\s+ref[.:# ]+([A-Z0-9]{10})(?=[\s.,]|$)""",
            RegexOption.IGNORE_CASE
        )

        /** The bank a saved or written name such as "Equity Paybill Account for account" belongs to. */
        fun bankOf(name: String): String? = KenyanBankDirectory.matchSender(
            name.replace(Regex("""(?i)\s+(?:pay\s*bill|c2b|for\s+account)\b.*$"""), "")
        )?.id

        /** A bank may hide the middle of the account number, such as 123***4567. */
        private fun sameAccount(paid: String, stated: String): Boolean =
            if ('*' !in stated) paid == stated
            else paid.startsWith(stated.substringBefore('*')) && paid.endsWith(stated.substringAfterLast('*'))

        /**
         * The bank of the person who was paid says an M-Pesa payment arrived. M-Pesa reports the same payment
         * itself, so this is never money leaving the bank, and never a second payment.
         */
        fun confirmsWalletPayment(sender: String?, body: String): Boolean {
            val bank = KenyanBankDirectory.matchSender(sender)?.id ?: return false
            val provider = received.find(body.trim().replace(Regex("\\s+"), " "))?.groupValues?.get(2) ?: return false
            return KenyanBankDirectory.matchSender(provider)?.id == bank
        }

        fun parse(sender: String?, body: String): PartnerReceipt? {
            val text = body.trim().replace(Regex("\\s+"), " ")
            if (FinancialSmsSenderPolicy.normalize(sender) == "MPESA") {
                val (code, amount, provider, till) = wallet.find(text)?.destructured ?: return null
                val bank = bankOf(provider) ?: return null
                return PartnerReceipt(code.uppercase(), KesMoneyInput.parse(amount) ?: return null, till, bank, null)
            }
            val bank = KenyanBankDirectory.matchSender(sender)?.id ?: return null
            val (amount, merchant, till, code) = (receipt.find(text) ?: paidToAccount.find(text)
                ?: receivedInAccount.find(text))?.destructured ?: return null
            return PartnerReceipt(code.uppercase(), KesMoneyInput.parse(amount) ?: return null, till, bank, merchant.trim())
        }

        fun match(rows: List<PartnerReceipt>, postedMinor: Long): String? {
            val distinct = rows.distinct()
            val payment = distinct.singleOrNull { !it.acknowledgement } ?: return null
            val confirmation = distinct.singleOrNull { it.acknowledgement } ?: return null
            return confirmation.merchant?.takeIf {
                postedMinor > 0L && payment.minor == postedMinor && sameAccount(payment.till, confirmation.till) &&
                    confirmation.copy(merchant = null, till = payment.till) == payment
            }
        }
    }
}
