package com.kedevjimmy.pesatrack.domain.interpretation

/**
 * Cash taken from, or given to, an agent, worded as an instruction rather than as money that moved:
 * "Withdraw Ksh500.00 from 123456 - Example Agent New M-PESA balance is ..." and
 * "Give Ksh500.00 cash to Example Agent New M-PESA balance is ...".
 *
 * An instruction alone proves nothing, so a confirmation before it and the wallet's new balance after it are
 * both required. The time may run into the verb ("8:15 AMWithdraw") and the full stop before "New" is often missing.
 */
internal object AgentCashGrammar {
    private const val AMOUNT = """(?:Ksh|KES)\s*([0-9,]+(?:\.\d{1,2})?)"""
    private const val WALLET_BALANCE = """New\s+([A-Za-z][A-Za-z0-9-]*)\s+balance\s+is\s*$AMOUNT"""
    private const val DATE_AND_TIME = """on\s+\d{1,2}[/-]\d{1,2}[/-]\d{2,4}\s+(?:at\s+)?\d{1,2}:\d{2}(?::\d{2})?\s*(?:[AP]M)?"""
    // Only the date may stand between: "Your request to withdraw ... was cancelled" moved nothing.
    private const val CONFIRMED = """^\s*[A-Z0-9]{10}\s+Confirmed\b[\s.]*(?:$DATE_AND_TIME)?[\s.]*"""
    private val options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)

    private val withdrawal = Regex("""${CONFIRMED}Withdraw\s+$AMOUNT\s+from\s+(?:\d+\s*-\s*)?(.{1,120}?)[\s.]+$WALLET_BALANCE""", options)
    private val deposit = Regex("""${CONFIRMED}Give\s+$AMOUNT\s+cash\s+to\s+(?:\d+\s*-\s*)?(.{1,120}?)[\s.]+$WALLET_BALANCE""", options)
    private val walletBalance = Regex(WALLET_BALANCE, options)

    /** Only for a message that [withdrawal] or [deposit] read: the wallet and its balance, never the agent's name. */
    fun balance(body: String): MatchResult? = walletBalance.find(body)

    fun withdrawal(body: String): CashMovementCandidate? = read(withdrawal, CashMovementCandidateKind.WITHDRAWAL, WITHDRAWAL_RULE, body)

    fun deposit(body: String): CashMovementCandidate? = read(deposit, CashMovementCandidateKind.DEPOSIT, DEPOSIT_RULE, body)

    fun wasRead(movements: List<CashMovementCandidate>): Boolean = movements.any { it.ruleId == WITHDRAWAL_RULE || it.ruleId == DEPOSIT_RULE }

    private fun read(grammar: Regex, kind: CashMovementCandidateKind, ruleId: String, body: String): CashMovementCandidate? {
        val match = grammar.find(body) ?: return null
        val (amount, agent, wallet) = (1..3).map { match.groups[it] ?: return null }
        val amountMinor = MessagePackCandidateBridge.amountToMinor(amount.value)?.takeIf { it > 0L } ?: return null
        return CashMovementCandidate(
            kind = kind,
            amountMinor = amountMinor,
            amountSpan = amount.range.span(),
            accountLabel = wallet.value,
            accountSpan = wallet.range.span(),
            counterpartyLabel = agent.value.trim(),
            counterpartySpan = agent.range.span(),
            ruleId = ruleId
        )
    }

    private fun IntRange.span() = MessageSpan(first, last + 1)

    private const val WITHDRAWAL_RULE = "cash.agent_withdrawal"
    private const val DEPOSIT_RULE = "cash.agent_deposit"
}
