package com.kedevjimmy.pesatrack.domain.evidence

import com.kedevjimmy.pesatrack.domain.interpretation.CashDepositEventFact
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialMessageInterpreter
import com.kedevjimmy.pesatrack.domain.interpretation.FinancialMovementDirectionHint
import com.kedevjimmy.pesatrack.domain.interpretation.PaymentEventFact
import com.kedevjimmy.pesatrack.domain.interpretation.ReceiptEventFact
import com.kedevjimmy.pesatrack.domain.interpretation.TransferEventFact
import com.kedevjimmy.pesatrack.domain.interpretation.UnresolvedFinancialEventFact

/** One invented message: who sent it, how many minutes into the story it arrived, and its words. */
internal data class Sms(val sender: String, val minute: Int, val body: String)

/** [pairs] are the positions of the two messages of each real transfer. No pairs means none may be suggested. */
internal data class TransferStory(val name: String, val messages: List<Sms>, val pairs: Set<Pair<Int, Int>>)

/**
 * Invented messages only: every name, number, code and balance here is made up.
 * The stories run through the real message reader, so a reading mistake costs a point too.
 */
internal object OwnTransferCorpus {
    const val OWNER = "Amina Wanjiru Otieno"
    const val PHONE = "0700000001"
    private const val MINUTE = 60_000L
    private const val START = 1_790_600_000_000L

    val accountOf = mapOf("MPESA" to "account-mpesa", "KCB" to "kcb", "EquityBank" to "equity",
        "NCBA" to "ncba", "CoopBank" to "coop", "AIRTELMONEY" to "airtel")
    val accounts = listOf(OwnAccount("account-mpesa", "M-Pesa", PHONE), OwnAccount("kcb", "KCB"), OwnAccount("equity", "Equity Bank"),
        OwnAccount("ncba", "NCBA"), OwnAccount("coop", "Co-operative Bank"), OwnAccount("airtel", "Airtel Money", "0730000001"))
    private val typeOf = mapOf("account-mpesa" to "MOBILE_WALLET", "airtel" to "MOBILE_WALLET")

    private fun mpesaSent(code: String, amount: String, to: String, minute: Int) = Sms("MPESA", minute,
        "$code Confirmed. Ksh$amount sent to $to on 28/9/26 at 9:54 PM New M-PESA balance is Ksh2,500.00. Transaction cost, Ksh34.00.")
    private fun mpesaGot(code: String, amount: String, from: String, minute: Int) = Sms("MPESA", minute,
        "$code Confirmed.You have received Ksh$amount from $from on 28/9/26 at 10:02 PM New M-PESA balance is Ksh5,500.00.")
    private fun real(name: String, vararg messages: Sms) = TransferStory(name, messages.toList(), setOf(0 to 1))
    private fun none(name: String, vararg messages: Sms) = TransferStory(name, messages.toList(), emptySet())

    val transfers = listOf(
        real("bank quotes the M-PESA code",
            mpesaSent("TST12ABC40", "5,000.00", "KCB Paybill AC for account 1234567890", 0),
            Sms("KCB", 2, "KES 5,000.00 received from AMINA WANJIRU OTIENO on 28/09/2026 at 09:56 PM. M-PESA Ref: TST12ABC40. Your KCB account balance is KES 9,000.00")),
        real("account credited, code quoted, no name",
            mpesaSent("TST12ABC41", "2,000.00", "Equity Paybill Account for account 001234", 0),
            Sms("EquityBank", 1, "Your account 0123***789 has been credited with KES 2,000.00 on 28/09/2026. Ref. TST12ABC41.")),
        real("bank quotes the code after via",
            mpesaSent("TST12ABC42", "1,500.00", "CO-OPERATIVE BANK for account 0110000000", 0),
            Sms("CoopBank", 3, "KES 1,500.00 deposited to your account ending 1234 by AMINA W. OTIENO via MPESA Ref TST12ABC42.")),
        real("bank to M-PESA with both references",
            Sms("KCB", 0, "KES 3,000.00 sent to 0700000001 AMINA WANJIRU OTIENO from your account. Ref FT26272ABCDE. M-PESA Ref TST12ABC43. Balance KES 6,000.00"),
            mpesaGot("TST12ABC43", "3,000.00", "KCB BANK 501901", 1)),
        real("the code matches a day late",
            mpesaSent("TST12ABC44", "7,000.00", "KCB Paybill AC for account 1234567890", 0),
            Sms("KCB", 1440, "KES 7,000.00 received from AMINA WANJIRU OTIENO. M-PESA Ref: TST12ABC44.")),
        real("no code, bank names the owner in full",
            mpesaSent("TST12ABC45", "4,000.00", "KCB Paybill AC for account 1234567890", 0),
            Sms("KCB", 4, "KES 4,000.00 received from AMINA WANJIRU OTIENO on 28/09/2026 at 09:58 PM.")),
        real("no code, first and last name",
            mpesaSent("TST12ABC46", "4,100.00", "KCB Paybill AC for account 1234567890", 0),
            Sms("KCB", 4, "KES 4,100.00 received from AMINA OTIENO on 28/09/2026 at 09:58 PM.")),
        real("no code, first and second name",
            mpesaSent("TST12ABC47", "4,200.00", "KCB Paybill AC for account 1234567890", 0),
            Sms("KCB", 4, "KES 4,200.00 received from AMINA WANJIRU on 28/09/2026 at 09:58 PM.")),
        real("no code, first name only",
            mpesaSent("TST12ABC48", "4,300.00", "KCB Paybill AC for account 1234567890", 0),
            Sms("KCB", 4, "KES 4,300.00 received from AMINA on 28/09/2026 at 09:58 PM.")),
        real("no code, last name with initials",
            mpesaSent("TST12ABC49", "4,400.00", "KCB Paybill AC for account 1234567890", 0),
            Sms("KCB", 4, "KES 4,400.00 received from A W OTIENO on 28/09/2026 at 09:58 PM.")),
        real("no code, name cut short by the bank",
            mpesaSent("TST12ABC50", "4,500.00", "KCB Paybill AC for account 1234567890", 0),
            Sms("KCB", 4, "KES 4,500.00 received from AMINA WANJIRU OTI on 28/09/2026 at 09:58 PM.")),
        real("no code and no name, minutes apart",
            mpesaSent("TST12ABC51", "6,250.00", "KCB Paybill AC for account 1234567890", 0),
            Sms("KCB", 2, "Your account 123***890 has been credited with KES 6,250.00 on 28/09/2026.")),
        real("bank to own number, only the bank named",
            Sms("KCB", 0, "KES 3,300.00 sent to AMINA OTIENO 0700000001 on 28/09/2026."),
            mpesaGot("TST12ABC52", "3,300.00", "KCB BANK 501901", 1)),
        real("bank to bank, same reference in both",
            Sms("NCBA", 0, "Dear customer, KES 2,000.00 has been transferred from your account 12**45 to KCB account 123****890 via PESALINK. Ref NCB0099887. Balance KES 1,000.00"),
            Sms("KCB", 1, "You have received KES 2,000.00 from AMINA WANJIRU OTIENO NCBA via PESALINK Ref NCB0099887. Balance KES 11,000.00")),
        real("bank to bank, names only",
            Sms("EquityBank", 0, "KES 2,600.00 sent to AMINA WANJIRU OTIENO on 28/09/2026."),
            Sms("KCB", 6, "KES 2,600.00 received from AMINA OTIENO on 28/09/2026.")),
        real("messages arrive in the wrong order",
            mpesaSent("TST12ABC54", "8,000.00", "KCB Paybill AC for account 1234567890", 3),
            Sms("KCB", 0, "KES 8,000.00 received from AMINA WANJIRU OTIENO on 28/09/2026.")),
        TransferStory("the same amount moved twice", listOf(
            mpesaSent("TST12ABC55", "1,000.00", "KCB Paybill AC for account 1234567890", 0),
            Sms("KCB", 1, "KES 1,000.00 received from AMINA OTIENO on 28/09/2026 at 09:55 PM."),
            mpesaSent("TST12ABC56", "1,000.00", "KCB Paybill AC for account 1234567890", 10),
            Sms("KCB", 11, "KES 1,000.00 received from AMINA OTIENO on 28/09/2026 at 10:05 PM.")), setOf(0 to 1, 2 to 3)),
        TransferStory("codes settle which of two equal amounts is which", listOf(
            mpesaSent("TST12ABC57", "1,200.00", "KCB Paybill AC for account 1234567890", 0),
            mpesaSent("TST12ABC58", "1,200.00", "KCB Paybill AC for account 1234567890", 1),
            Sms("KCB", 5, "KES 1,200.00 received from AMINA OTIENO. M-PESA Ref: TST12ABC58.")), setOf(1 to 2)),
        TransferStory("a friend sends the same amount at the same time", listOf(
            mpesaSent("TST12ABC59", "2,200.00", "KCB Paybill AC for account 1234567890", 0),
            Sms("KCB", 2, "KES 2,200.00 received from JOHN KAMAU on 28/09/2026."),
            Sms("KCB", 3, "KES 2,200.00 received from AMINA OTIENO on 28/09/2026.")), setOf(0 to 2))
    )

    /** Real transfers the app cannot see yet, kept in the score so the gap stays visible. */
    val notReadYet = listOf(
        // Airtel Money is not a provider the message reader knows, so its message makes no money row.
        real("wallet to wallet",
            mpesaSent("TST12ABC53", "700.00", "AMINA OTIENO 0730000001", 0),
            Sms("AIRTELMONEY", 1, "You have received KES 700.00 from AMINA OTIENO 0700000001. Balance KES 900.00."))
    )

    val notTransfers = listOf(
        none("paid a shop, friend sent the same amount",
            mpesaSent("TST12ABD40", "1,000.00", "SAMPLE SHOP", 0),
            Sms("KCB", 2, "KES 1,000.00 received from JOHN KAMAU on 28/09/2026.")),
        none("paid someone else's KCB account, friend sent the same amount",
            mpesaSent("TST12ABD41", "5,000.00", "KCB Paybill AC for account 9999999999", 0),
            Sms("KCB", 2, "KES 5,000.00 received from JOHN KAMAU on 28/09/2026.")),
        none("different amounts",
            mpesaSent("TST12ABD42", "5,000.00", "KCB Paybill AC for account 1234567890", 0),
            Sms("KCB", 2, "KES 4,999.00 received from AMINA WANJIRU OTIENO on 28/09/2026.")),
        none("bank quotes a different M-PESA code",
            mpesaSent("TST12ABD43", "5,000.00", "KCB Paybill AC for account 1234567890", 0),
            Sms("KCB", 2, "KES 5,000.00 received from AMINA WANJIRU OTIENO. M-PESA Ref: TST12ABX99.")),
        none("a relative with the same last name",
            mpesaSent("TST12ABD44", "3,000.00", "SAMPLE SHOP", 0),
            Sms("KCB", 2, "KES 3,000.00 received from PETER OTIENO on 28/09/2026.")),
        none("a relative sharing two names, bank not named",
            mpesaSent("TST12ABD45", "3,000.00", "SAMPLE SHOP", 0),
            Sms("KCB", 2, "KES 3,000.00 received from AMINA ACHIENG OTIENO on 28/09/2026.")),
        none("sent to another person's number",
            mpesaSent("TST12ABD46", "2,500.00", "JOHN KAMAU 0711111111", 0),
            Sms("KCB", 1, "Your account 123***890 has been credited with KES 2,500.00 on 28/09/2026.")),
        none("someone else's phone sent it to the bank",
            mpesaSent("TST12ABD47", "2,500.00", "KCB Paybill AC for account 9999999999", 0),
            Sms("KCB", 1, "You have received KES 2,500.00 from JOHN KAMAU 0711111111 on 28/09/2026.")),
        none("own money arrives hours before anything was sent",
            mpesaSent("TST12ABD48", "2,700.00", "KCB Paybill AC for account 1234567890", 200),
            Sms("KCB", 0, "KES 2,700.00 received from AMINA WANJIRU OTIENO on 28/09/2026.")),
        none("same amount next day with only a bank name",
            mpesaSent("TST12ABD49", "2,800.00", "KCB Paybill AC for account 1234567890", 0),
            Sms("KCB", 1300, "Your account 123***890 has been credited with KES 2,800.00 on 29/09/2026.")),
        none("two sent, one arrived, nothing tells them apart",
            mpesaSent("TST12ABD50", "1,000.00", "KCB Paybill AC for account 1234567890", 0),
            mpesaSent("TST12ABD51", "1,000.00", "KCB Paybill AC for account 1234567890", 1),
            Sms("KCB", 3, "KES 1,000.00 received from AMINA OTIENO on 28/09/2026.")),
        none("a failed transfer",
            Sms("KCB", 0, "KES 3,000.00 sent to 0700000001 AMINA OTIENO failed. Ref FT26272ABCDX."),
            mpesaGot("TST12ABD52", "3,000.00", "JOHN KAMAU 0711111111", 1)),
        none("salary the same day as rent",
            mpesaSent("TST12ABD53", "20,000.00", "SAMPLE LANDLORD 0722222222", 0),
            Sms("KCB", 5, "Your account 123***890 has been credited with KES 20,000.00 from SAMPLE EMPLOYER LTD on 28/09/2026.")),
        none("two payments out",
            mpesaSent("TST12ABD54", "900.00", "KCB Paybill AC for account 1234567890", 0),
            Sms("KCB", 1, "KES 900.00 sent to SAMPLE SHOP on 28/09/2026."))
    )

    /** The positions of the messages the engine would ask about. */
    fun found(story: TransferStory, reversed: Boolean = false): Set<Pair<Int, Int>> {
        val rows = story.messages.mapIndexedNotNull(::observe)
        return OwnedTransferReviewPolicy.candidates(if (reversed) rows.reversed() else rows,
            accounts.associate { it.id to 1L }, OWNER, accounts)
            .map { (it.source.id - 1).toInt() to (it.destination.id - 1).toInt() }.toSet()
    }

    /** What the ledger would hold after reading each message, or null when no money row would be made. */
    fun observe(index: Int, sms: Sms): TransferReviewObservation? {
        val account = accountOf.getValue(sms.sender)
        val read = FinancialMessageInterpreter.interpret(sms.sender, sms.body)
        val event = read.events.singleOrNull() ?: return null
        fun row(direction: String, amount: Long, fee: Long, name: String?, phone: String?) = TransferReviewObservation(
            id = index + 1L, accountId = account, accountType = typeOf[account] ?: "BANK", direction = direction,
            amountMinor = amount, feeMinor = fee, currency = "KES", epochMs = START + sms.minute * MINUTE,
            references = read.semanticAssessment?.references.orEmpty().map { it.value }.toSet() + setOfNotNull(read.transactionCode),
            name = name, phone = phone, snapshotHash = "row-$index", primaryReference = read.transactionCode)
        return when (event) {
            is PaymentEventFact -> row("EXPENSE", event.amountMinor, event.feeMinor, event.counterparty, event.counterpartyPhone)
            is ReceiptEventFact -> row("INCOME", event.amountMinor, event.feeMinor, event.counterparty, event.counterpartyPhone)
            is UnresolvedFinancialEventFact -> when (event.directionHint) {
                FinancialMovementDirectionHint.OUTGOING -> row("EXPENSE", event.amountMinor, event.feeMinor, null, null)
                FinancialMovementDirectionHint.INCOMING -> row("INCOME", event.amountMinor, event.feeMinor, null, null)
                null -> null
            }
            is TransferEventFact, is CashDepositEventFact -> null
            else -> null
        }
    }
}
