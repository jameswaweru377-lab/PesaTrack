package com.kedevjimmy.pesatrack.domain.model

/**
 * The single rule for reading a shilling amount a person typed into minor units.
 *
 * Accepted: ASCII digits, an optional `.` with one or two decimal places, and
 * commas anywhere in the whole-shilling part (amount fields regroup digits on
 * screen, so commas are display grouping and are ignored).
 *
 * Rejected, rather than guessed: signs, exponents (`1e3`), spaces inside the
 * number, currency words, more than two decimal places (never rounded), a bare
 * `.5` or `5.`, and more than 15 whole-shilling digits.
 *
 * Statement and SMS parsing have their own evidence parsers; this is for people.
 */
object KesMoneyInput {
    private const val MAX_WHOLE_DIGITS = 15

    /** Shown when typed text is not an amount at all, as opposed to a zero or negative amount. */
    const val FORMAT_MESSAGE = "Enter the amount in digits, like 1500 or 1,500.50."
    private val pattern = Regex("""([0-9](?:[0-9,]*[0-9])?)(?:\.([0-9]{1,2}))?""")

    /** A non-negative amount, or null when the text is not a clear amount. */
    fun parse(text: String): Long? {
        val match = pattern.matchEntire(text.trim()) ?: return null
        val whole = match.groupValues[1].replace(",", "").trimStart('0').ifEmpty { "0" }
        if (whole.length > MAX_WHOLE_DIGITS) return null
        val cents = match.groupValues[2].padEnd(2, '0')
        return whole.toLong() * 100L + cents.toLong()
    }

    /** Like [parse], but a single leading `-` is allowed (for example an overdrawn balance). */
    fun parseSigned(text: String): Long? {
        val trimmed = text.trim()
        return if (trimmed.startsWith("-")) parse(trimmed.substring(1))?.let { -it } else parse(trimmed)
    }
}
