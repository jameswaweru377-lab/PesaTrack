package com.kedevjimmy.pesatrack.domain.interpretation

/** Tells a money message that nothing could read from one that was rightly left alone. */
object SkippedMessagePolicy {
    private val done = Regex("""^\s*([A-Z0-9]{10})\s+Confirmed\b""", RegexOption.IGNORE_CASE)
    private val balance = Regex("""\bM-?PESA\s+(?:account\s+)?balance\s+is\s+(?:Ksh|KES)\.?\s*([0-9,]+(?:\.[0-9]{1,2})?)""", RegexOption.IGNORE_CASE)
    private val understoodElsewhere = setOf(FinancialSemanticIntent.FAILED_ACTION, FinancialSemanticIntent.INVESTMENT_ORDER,
        FinancialSemanticIntent.INVESTMENT_EXECUTED)

    /** What little could be read, or null when the message was read, failed, is only waiting, or carries no money. */
    fun unread(sender: String, body: String): FinancialMessageInterpretation? {
        // The full reader is slow, and an inbox is mostly chats and adverts, so the quick questions come first.
        val code = code(body)
        val message = FinancialMessageNormalizer.normalize(title = sender, body = body)
        if (code == null && !UnsupportedFinancialCandidatePolicy.shouldTrack(FinancialMessageRelevanceGate.assess(message))) return null
        if (TaughtFailure.isIn(body)) return null
        val reading = FinancialMessageInterpreter.interpret(sender, body)
        if (reading.events.isNotEmpty()) return null
        val meaning = reading.semanticAssessment ?: FinancialSemanticAnalyzer.analyze(message)
        if (meaning.investment != null || meaning.role == FinancialSemanticRole.PENDING_ACTION || meaning.intents.any { it in understoodElsewhere }) return null
        // M-Pesa starts only what has happened with a code and "Confirmed"; other senders need stronger signs.
        if (code == null && (reading.blocksLegacyTransactionParsing || meaning.role !in setOf(FinancialSemanticRole.NEW_EVENT, FinancialSemanticRole.NEEDS_REVIEW))) return null
        return reading.copy(transactionCode = reading.transactionCode ?: code)
    }

    /** The code M-Pesa starts a finished payment with. */
    fun code(body: String): String? = done.find(body)?.groupValues?.get(1)?.uppercase()

    fun mpesaBalance(sender: String, body: String): Long? {
        if (!sender.replace("-", "").equals("MPESA", ignoreCase = true)) return null
        return balance.find(body)?.groupValues?.get(1)?.replace(",", "")?.toBigDecimalOrNull()?.movePointRight(2)?.toLong()
    }
}
