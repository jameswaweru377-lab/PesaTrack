package com.kedevjimmy.pesatrack.domain.interpretation

import java.util.Locale

/** The shop in the text a card payment carries: "PAYPAL *SAMPLE SHOP 555-0100000 US" is Sample Shop's payment. */
internal object CardMerchantName {
    private val spaces = Regex("""\s+""")
    private val phoneOrOrder = Regex("""\s+\+?\d[\d-]{5,}\d\b.*$""")
    private val country = Regex("""\s+([A-Za-z]{2})$""")
    private val maker = Regex("""\s+by\s+.+$""", RegexOption.IGNORE_CASE)

    fun of(descriptor: String): String {
        val text = descriptor.trim().replace(spaces, " ")
        val place = country.find(text)?.takeIf { it.groupValues[1].uppercase(Locale.ROOT) in Locale.getISOCountries() }
        var name = text.replace(phoneOrOrder, "").let { if (it == text && place != null) text.take(place.range.first) else it }
        // What follows the star is the shop, unless it is only an order number.
        name.substringAfter('*', "").trim().takeIf { it.length > 2 && it.none(Char::isDigit) }?.let { name = it }
        // App stores name the app and then its maker, which M-Pesa cuts short.
        if (text.startsWith("Google", true)) name = name.replace(maker, "").let { if (it == name) it else it.replaceFirst(Regex("^Google ", RegexOption.IGNORE_CASE), "") }
        return name.trim().takeIf { it.count(Char::isLetter) > 1 } ?: text
    }
}
