package com.kedevjimmy.pesatrack.domain.interpretation

import com.kedevjimmy.pesatrack.domain.ingestion.FinancialSmsSenderPolicy
import com.kedevjimmy.pesatrack.domain.messagepack.MessageParseProvenance
import com.kedevjimmy.pesatrack.domain.messagepack.MessageParseRoute
import com.kedevjimmy.pesatrack.domain.model.AccountType

/** The exact characters a person pointed at in the example message. */
data class TaughtFieldSpan(val field: TaughtMessageField, val start: Int, val endExclusive: Int)

enum class TeachRefusal {
    SENDER_NEEDED, ACCOUNT_NEEDED, AMOUNT_NEEDED, PARTY_NEEDED, FIELD_NOT_CLEAR, OTHER_CURRENCY,
    TOO_FEW_WORDS, NOT_A_SIMPLE_PAYMENT, ALREADY_UNDERSTOOD
}

sealed interface TeachResult {
    data class Ready(val format: TaughtMessageFormat, val reading: TaughtReading) : TeachResult
    data class Refused(val reason: TeachRefusal) : TeachResult
}

/**
 * Message shapes learned from one example. They only fill gaps: a message the built-in
 * engine already turns into an event, or knows is not a payment, is never re-read here.
 */
object TaughtMessages {
    /** Supplied by the app at start-up; the domain layer does no storage of its own. */
    @Volatile var source: () -> List<TaughtMessageFormat> = { emptyList() }

    private val ownAccountTypes = setOf(AccountType.MOBILE_WALLET, AccountType.BANK, AccountType.SAVINGS)
    private val moneyFields = setOf(TaughtMessageField.AMOUNT, TaughtMessageField.BALANCE, TaughtMessageField.FEE)
    private val otherMeanings = setOf(
        FinancialSemanticIntent.FAILED_ACTION, FinancialSemanticIntent.REVERSAL, FinancialSemanticIntent.REFUND,
        FinancialSemanticIntent.LOAN_DISBURSEMENT, FinancialSemanticIntent.LOAN_REPAYMENT,
        FinancialSemanticIntent.INVESTMENT_ORDER, FinancialSemanticIntent.INVESTMENT_EXECUTED
    )
    private val shillingsBefore = Regex("(?i)(?<![A-Z])(?:KES|KSHS?)[\\s.:]*$")
    private val shillingsAfter = Regex("(?i)^\\s*(?:KES|KSHS?)(?![A-Z])")
    private val shillings = Regex("(?i)(?<![A-Z])(?:KES|KSHS?)[\\s.:]*[0-9]|[0-9]\\s*(?:KES|KSHS?)(?![A-Z])")
    private val accountBefore = Regex("(?i)(?<![A-Z])(?:a/?c|acct?|account|akaunti|customer|member|meter|policy)(?![A-Z])[^A-Z0-9]*(?:(?:no|number|namba|id)(?![A-Z])[^A-Z0-9]*)?$")

    /** [accountType] is the person's answer to "Is this your account?"; there is no lesson without a yes. */
    fun teach(
        sender: String, body: String, kind: TaughtMessageKind, accountType: AccountType, spans: List<TaughtFieldSpan>
    ): TeachResult {
        fun no(reason: TeachRefusal) = TeachResult.Refused(reason)
        if (FinancialSmsSenderPolicy.normalize(sender).isEmpty()) return no(TeachRefusal.SENDER_NEEDED)
        if (accountType !in ownAccountTypes || account(sender, accountType) == null) return no(TeachRefusal.ACCOUNT_NEEDED)
        if (spans.none { it.field == TaughtMessageField.AMOUNT }) return no(TeachRefusal.AMOUNT_NEEDED)
        if (spans.none { it.field == TaughtMessageField.PARTY }) return no(TeachRefusal.PARTY_NEEDED)
        val ordered = spans.sortedBy { it.start }
        if (spans.distinctBy { it.field }.size != spans.size || ordered.any { !isClear(it, body) } ||
            ordered.zipWithNext().any { (a, b) -> a.endExclusive > b.start || body.substring(a.endExclusive, b.start).isBlank() }
        ) return no(TeachRefusal.FIELD_NOT_CLEAR)
        if (spans.any { it.field in moneyFields && !isMarkedShillings(it, body) }) return no(TeachRefusal.OTHER_CURRENCY)

        val known = FinancialMessageInterpreter.interpret(sender, body)
        if (known.events.isNotEmpty()) return no(TeachRefusal.ALREADY_UNDERSTOOD)
        if (!mayBeSimplePayment(known, assess(sender, body), body)) return no(TeachRefusal.NOT_A_SIMPLE_PAYMENT)

        val parts = parts(ordered, body)
        if (parts.filterIsInstance<TaughtPart.Words>().sumOf { TaughtWording.fixedWordCount(it.text) } < 2) {
            return no(TeachRefusal.TOO_FEW_WORDS)
        }
        val format = TaughtMessageFormat(sender.trim(), kind, accountType, parts)
        val reading = format.read(sender, body) ?: return no(TeachRefusal.FIELD_NOT_CLEAR)
        // The preview must be exactly what the person pointed at.
        val party = ordered.first { it.field == TaughtMessageField.PARTY }
        if (reading.party != body.substring(party.start, party.endExclusive)) return no(TeachRefusal.FIELD_NOT_CLEAR)
        return TeachResult.Ready(format, reading)
    }

    /** A message about shillings that nothing here reads yet and that a lesson could teach. */
    fun isUnread(sender: String?, body: String): Boolean {
        if (sender == null || body.length > TaughtMessageFormat.MAX_BODY || !shillings.containsMatchIn(body) ||
            account(sender, AccountType.BANK) == null) return false
        val known = FinancialMessageInterpreter.interpret(sender, body)
        return known.events.isEmpty() && mayBeSimplePayment(known, assess(sender, body), body)
    }

    /** True when a lesson can read this message, even if its words mean nothing to the built-in engine. */
    fun matches(sender: String?, body: String): Boolean = source().any { it.read(sender, body) != null }

    fun wasTaught(interpretation: FinancialMessageInterpretation): Boolean =
        interpretation.parseProvenance.templateId?.startsWith(TaughtMessageFormat.ID_PREFIX) == true

    internal fun fillGap(sender: String?, body: String, builtIn: FinancialMessageInterpretation): FinancialMessageInterpretation {
        if (builtIn.events.isNotEmpty()) return builtIn
        val matches = source().mapNotNull { format -> format.read(sender, body)?.let { format to it } }
        // Two lessons that disagree are uncertain, so nothing is recorded.
        val (format, reading) = matches.distinctBy { (format, reading) -> Triple(format.kind, format.accountType, reading) }
            .singleOrNull() ?: return builtIn
        val assessment = assess(sender, body)
        if (!mayBeSimplePayment(builtIn, assessment, body)) return builtIn
        val account = account(format.sender, format.accountType) ?: return builtIn
        val high = InterpretationConfidence.HIGH
        val event = when (format.kind) {
            TaughtMessageKind.MONEY_OUT -> PaymentEventFact(
                amountMinor = reading.amountMinor, source = account, counterparty = reading.party,
                counterpartyPhone = null, routeHint = PaymentRouteHint.MERCHANT, feeMinor = reading.feeMinor, confidence = high
            )
            TaughtMessageKind.MONEY_IN -> ReceiptEventFact(
                amountMinor = reading.amountMinor, destination = account, counterparty = reading.party,
                counterpartyPhone = null, feeMinor = reading.feeMinor, confidence = high
            )
        }
        return builtIn.copy(
            transactionCode = reading.reference,
            // The received time is used: a date alone would lose the time of day.
            occurredAtText = null,
            balances = listOfNotNull(reading.balanceMinor?.let { BalanceObservationFact(account, it, high) }),
            events = listOf(event),
            // Only the code the person pointed at may join this message to another record.
            semanticAssessment = assessment.copy(references = listOfNotNull(reading.reference?.let { code ->
                val at = body.indexOf(code, ignoreCase = true).coerceAtLeast(0)
                SemanticReferenceFact(code, "taught", MessageSpan(at, at + code.length))
            })),
            parseProvenance = MessageParseProvenance(
                route = MessageParseRoute.TEMPLATE, templateId = format.id, templateRevision = 1,
                eventKind = event.kind.name, reason = "Matched a message format taught on this phone."
            )
        )
    }

    /** The account the person confirmed as theirs, or null when the sender is a lender. */
    fun account(sender: String, accountType: AccountType): FinancialAccountReference? {
        val account = FinancialProviderRegistry.resolveMessageSourceAccount(sender) ?: return null
        if (account.nature == FinancialAccountNature.LIABILITY) return null
        if (account.providerKey == null && FinancialProviderRegistry.knownLiabilityInContext(sender, sender, "") != null) return null
        return account.copy(
            accountTypeHint = if (account.providerKey == null) accountType else account.accountTypeHint,
            ownershipHint = AccountOwnershipHint.USER_OWNED,
            nature = FinancialAccountNature.ASSET
        )
    }

    internal fun assess(sender: String?, body: String) =
        FinancialSemanticAnalyzer.analyze(FinancialMessageNormalizer.normalize(title = sender, body = body))

    private fun mayBeSimplePayment(builtIn: FinancialMessageInterpretation, assessment: FinancialSemanticAssessment, body: String) =
        !TaughtFailure.isIn(body) && !builtIn.blocksLegacyTransactionParsing && assessment.investment == null &&
            assessment.role != FinancialSemanticRole.PENDING_ACTION && assessment.intents.none { it in otherMeanings }

    private fun isClear(span: TaughtFieldSpan, body: String): Boolean {
        if (span.start !in 0 until span.endExclusive || span.endExclusive > body.length) return false
        val text = body.substring(span.start, span.endExclusive)
        if (text != text.trim() || !Regex(span.field.pattern).matches(text)) return false
        return when (span.field) {
            TaughtMessageField.PARTY -> TaughtParty.isName(text)
            TaughtMessageField.REFERENCE -> isPaymentCode(text) && !accountBefore.containsMatchIn(body.substring(0, span.start)) && isWhole(span, body) { it.isLetterOrDigit() }
            else -> isWhole(span, body) { it.isDigit() } && body.getOrNull(span.start - 1) != '-'
        }
    }

    /** False when only part of a longer number or code was selected, such as 250.00 out of 1,250.00. */
    private fun isWhole(span: TaughtFieldSpan, body: String, same: (Char) -> Boolean): Boolean {
        fun joins(near: Int, beyond: Int): Boolean {
            val next = body.getOrNull(near) ?: return false
            return same(next) || next in ".," && body.getOrNull(beyond)?.isDigit() == true
        }
        return !joins(span.start - 1, span.start - 2) && !joins(span.endExclusive, span.endExclusive + 1)
    }

    /**
     * A code that repeats would make a later payment look already recorded, so account, customer and
     * phone numbers are refused. All-digit codes look the same as those and stay unmarked.
     */
    private fun isPaymentCode(text: String): Boolean =
        text.any(Char::isLetter) && (text.any(Char::isDigit) || text.all(Char::isUpperCase))

    /** "Sh" alone, "TSh", "USh", points and unmarked numbers are uncertain, so they cannot be taught. */
    internal fun isMarkedShillings(span: TaughtFieldSpan, body: String): Boolean =
        shillingsBefore.containsMatchIn(body.substring(0, span.start)) ||
            shillingsAfter.containsMatchIn(body.substring(span.endExclusive))

    private fun parts(ordered: List<TaughtFieldSpan>, body: String): List<TaughtPart> = buildList {
        var at = 0
        fun words(text: String) { if (text.isNotEmpty()) add(TaughtPart.Words(TaughtWording.mask(text))) }
        ordered.forEachIndexed { index, span ->
            words(body.substring(at, span.start).let { if (index == 0) it.trimStart() else it })
            add(TaughtPart.Field(span.field))
            at = span.endExclusive
        }
        words(body.substring(at).trimEnd())
    }
}
