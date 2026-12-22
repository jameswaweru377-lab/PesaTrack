package com.kedevjimmy.pesatrack.domain.interpretation

import com.kedevjimmy.pesatrack.domain.model.KesMoneyInput

/** Turns the words a person tapped in an example message into the exact text of each field. */
object TeachMarks {
    private val word = Regex("\\S+")
    private val figure = Regex(TaughtMessageField.AMOUNT.pattern)
    private const val EDGES = ".,;:!?()[]\"'"

    fun words(body: String): List<IntRange> = word.findAll(body).map { it.range }.toList()

    /** Null when a field's words are apart or do not hold exactly one figure, so nothing is chosen for the person. */
    fun spans(body: String, marks: Map<Int, TaughtMessageField>): List<TaughtFieldSpan>? {
        val words = words(body)
        return marks.entries.groupBy({ it.value }, { it.key }).map { (field, at) ->
            val first = at.min()
            val last = at.max()
            if (last - first + 1 != at.size || first < 0 || last > words.lastIndex) return null
            span(field, body, words[first].first, words[last].last + 1) ?: return null
        }
    }

    /** Only figures the engine can already name. Who was paid is never guessed. */
    fun guess(sender: String, body: String): Map<Int, TaughtMessageField> {
        val amounts = TaughtMessages.assess(sender, body).amounts
        val figures = words(body).mapIndexedNotNull { index, at ->
            span(TaughtMessageField.AMOUNT, body, at.first, at.last + 1)
                ?.takeIf { TaughtMessages.isMarkedShillings(it, body) }
                ?.let { KesMoneyInput.parse(body.substring(it.start, it.endExclusive)) }?.let { index to it }
        }
        fun only(role: SemanticAmountRole): Int? = amounts.filter { it.role == role }.singleOrNull()
            ?.let { fact -> figures.filter { it.second == fact.amountMinor }.singleOrNull()?.first }
        val amount = if (amounts.any { it.role == SemanticAmountRole.PRIMARY }) only(SemanticAmountRole.PRIMARY)
            else only(SemanticAmountRole.UNKNOWN)
        return listOfNotNull(
            amount?.let { it to TaughtMessageField.AMOUNT },
            only(SemanticAmountRole.BALANCE)?.let { it to TaughtMessageField.BALANCE },
            only(SemanticAmountRole.FEE)?.let { it to TaughtMessageField.FEE }
        ).toMap()
    }

    private fun span(field: TaughtMessageField, body: String, start: Int, end: Int): TaughtFieldSpan? {
        var from = start
        var until = end
        if (field == TaughtMessageField.PARTY || field == TaughtMessageField.REFERENCE) {
            while (from < until && body[from] in EDGES) from++
            while (until > from && body[until - 1] in EDGES) until--
        } else {
            val found = figure.findAll(body.substring(start, end)).singleOrNull() ?: return null
            from = start + found.range.first
            until = from + found.value.trimEnd(',').length
        }
        return if (from < until) TaughtFieldSpan(field, from, until) else null
    }
}
