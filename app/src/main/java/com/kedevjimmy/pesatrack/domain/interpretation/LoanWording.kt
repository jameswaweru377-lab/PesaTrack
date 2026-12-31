package com.kedevjimmy.pesatrack.domain.interpretation

/**
 * What any lender says happened, in any order of words. The word loan proves nothing by itself: one sentence must
 * hold one amount, say money moved, and not be a promise, a reminder, a refusal or an offer.
 */
internal object LoanWording {
    class Stated(val amount: MatchGroup, val name: MatchGroup?)

    private const val DEBT = """(?:loan|debt)"""
    private val any = RegexOption.IGNORE_CASE
    private val amount = Regex("""KES\s*([0-9][0-9,]*(?:\.\d{1,2})?)""", any)
    private val sentence = Regex("""(?:[^.!?]|[.!?](?!\s|$))+""")
    private val notDone = Regex(
        """\b(?:not|never|cannot|will|would|to\s+be|if|once|when|unless|until|may|can|could|fail(?:ed|s)?|unsuccessful|insufficient|""" +
            """declined|rejected|cancell?ed|reversed|overdue|pending|processing|due|qualif\w+|eligible|apply|offer\w*|up\s+to|limit|""" +
            """remind\w*|tomorrow|please|pay\s+now|get\s+a|repay)\b|n['’]t\b""", any)
    private val debt = Regex("""\b$DEBT\b""", any)
    private val approved = Regex("""\b$DEBT\b.*\bapproved\b""", any)
    private val handedOver = Regex("""\b(?:sent|transferred|credited|deposited|disbursed)\s+(?:in)?to\s+your\b""", any)
    private val disbursed = Regex("""\bdisbursed\b""", any)
    private val taken = Regex("""\byou\s+(?:have\s+)?(?:(?:received|taken)\s+(?:a|an|your)\s+(?:[\w'’-]+\s+){0,4}$DEBT|borrowed)\b""", any)
    private val repaid = Regex("""\b(?:repaid|repaying)\b""", any)
    private val paid = Regex("""\b(?:repaid|repaying|paid|received|successful(?:ly)?|processed|completed|deducted|debited|recovered)\b""", any)
    private val towardsDebt = Regex(
        """\b$DEBT\s+(?:re)?payment\b|\b(?:towards|for|of|off)\s+(?:your|the)\s+(?:[\w'’-]+\s+){0,4}$DEBT\b""", any)
    /** "Loan of KES 500 is paid" gives the size of the loan, not what was paid. */
    private val sizeOfDebt = Regex("""\b$DEBT(?:\s+of)?\s*$""", any)
    private val product = Regex(
        """\byour\s+((?:(?!(?:outstanding|current|existing|previous|active|new|mobile|personal|loan|debt)\b)[A-Za-z][\w&'’-]*\s+){1,3}loan)\b""", any)
    private val balance = Regex(
        """\b(?:$DEBT\s+(?:outstanding\s+)?|outstanding\s+(?:$DEBT\s+)?)balance\s*(?:is\s+now|is|:)?\s*KES\s*([0-9][0-9,]*(?:\.\d{1,2})?)""", any)

    fun received(body: String): Stated? = find(body) { said, before ->
        !towardsDebt.containsMatchIn(said) && (taken.containsMatchIn(said) ||
            handedOver.containsMatchIn(said) && (debt.containsMatchIn(said) || approved.containsMatchIn(before)) ||
            disbursed.containsMatchIn(said) && debt.containsMatchIn(body))
    }

    fun repaid(body: String): Stated? = find(body, sizeCounts = false) { said, _ ->
        repaid.containsMatchIn(said) && debt.containsMatchIn(body) || paid.containsMatchIn(said) && towardsDebt.containsMatchIn(said)
    }

    /** What is still owed, when the message is already known to be about a loan. */
    fun owed(body: String): MatchGroup? = balance.find(body)?.groups?.get(1)

    /** True when the sentence at [index] tells of something that has not happened. */
    fun isNotDone(body: String, index: Int): Boolean =
        sentence.findAll(body).firstOrNull { index in it.range }?.let { notDone.containsMatchIn(it.value) } == true

    fun saysHandedOver(body: String): Boolean =
        sentence.findAll(body).any { (handedOver.containsMatchIn(it.value) || disbursed.containsMatchIn(it.value)) && !notDone.containsMatchIn(it.value) }

    private fun find(body: String, sizeCounts: Boolean = true, says: (String, String) -> Boolean): Stated? {
        var before = ""
        for (part in sentence.findAll(body)) {
            val said = part.value
            val money = amount.findAll(body, part.range.first).takeWhile { it.range.last <= part.range.last }.toList()
            if (money.size == 1 && !notDone.containsMatchIn(said) && says(said, before) &&
                (sizeCounts || !sizeOfDebt.containsMatchIn(body.substring(part.range.first, money.single().range.first)))) {
                val name = product.find(body, part.range.first)?.takeIf { it.range.last <= part.range.last }
                return Stated(money.single().groups[1]!!, name?.groups?.get(1))
            }
            before = said
        }
        return null
    }
}
