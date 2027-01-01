package com.kedevjimmy.pesatrack.domain.model

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * The single display format for Kenyan shilling amounts on every screen,
 * notification and report.
 *
 * - Whole shillings show no decimals: `KES 1,500`.
 * - Any cents show exactly two places, never rounded away: `KES 1,234.50`.
 * - Negatives put the minus sign (U+2212, as in Activity's day rows) first: `−KES 50`.
 * - Separators are fixed (comma thousands, dot decimals) whatever the phone language.
 * - No floating point: the value goes from minor units straight to BigDecimal.
 *
 * Editable text-field values are not display text and keep their own plain form.
 */
object KesMoneyFormat {
    /** The one minus sign for displayed money; screen readers say "minus". */
    const val MINUS = "\u2212"

    fun amount(minor: Long): String = amount(BigInteger.valueOf(minor))

    /** For differences of two Long amounts, which can exceed the Long range. */
    fun amount(minor: BigInteger): String =
        (if (minor.signum() < 0) "${MINUS}KES " else "KES ") + number(minor).removePrefix(MINUS)

    /**
     * Always two decimal places (`KES 51,057.00`). Only for a column of parts
     * that must visibly add up to a total; everything else uses [amount].
     */
    fun amountWithCents(minor: Long): String =
        (if (minor < 0L) "${MINUS}KES " else "KES ") +
            format(BigDecimal(BigInteger.valueOf(minor), 2), "#,##0.00").removePrefix(MINUS)

    /** The amount with a leading `+` when positive, for movements and adjustments. */
    fun signed(minor: Long): String = signed(BigInteger.valueOf(minor))

    fun signed(minor: BigInteger): String =
        if (minor.signum() > 0) "+" + amount(minor) else amount(minor)

    /** Number only, without the currency, for compact chart labels. */
    fun number(minor: Long): String = number(BigInteger.valueOf(minor))

    /**
     * Rounded for the top of a chart bar only: `540`, `14.2K`, `1.5M`. The exact
     * amount must be given beside it or to a screen reader.
     */
    fun short(minor: Long): String {
        val shillings = BigDecimal(BigInteger.valueOf(minor), 2)
        val size = shillings.abs()
        val (by, mark) = when {
            size < BigDecimal("999.5") -> 0 to ""
            size < BigDecimal("999950") -> 3 to "K"
            else -> 6 to "M"
        }
        return format(shillings.movePointLeft(by).setScale(if (by == 0) 0 else 1, RoundingMode.HALF_UP), "#,##0.#") + mark
    }

    private fun number(minor: BigInteger): String =
        format(BigDecimal(minor, 2), if (minor.mod(HUNDRED).signum() == 0) "#,##0" else "#,##0.00")

    private fun format(shillings: BigDecimal, pattern: String): String =
        DecimalFormat(pattern, DecimalFormatSymbols(Locale.ENGLISH).apply { minusSign = MINUS[0] })
            .format(shillings)

    private val HUNDRED = BigInteger.valueOf(100L)
}
