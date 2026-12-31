package com.kedevjimmy.pesatrack.ui.screens


/** Short screen label only; the full identifier is never shown in this list. */
internal fun compactAccountLabel(raw: String): String = raw
    .replace(Regex("(?i)(\\s+of)?\\s+Kenya(?=\\s*(?:\\(|$))"), "")
    .replace(Regex("\\(\\s*•+\\s*([^)]*)\\)")) { match ->
        val suffix = match.groupValues[1].trim()
        if (suffix.matches(Regex("[A-Za-z0-9]{1,4}"))) "··· ${suffix.takeLast(3)}"
        else ""
    }.trimEnd()

/** Short names on the Nairobi Securities Exchange. One that is missing is shown as the message wrote it. */
private val listedCompanies = mapOf(
    "SCOM" to "Safaricom", "KPLC" to "Kenya Power", "ZIIDI" to "Ziidi Money Market Fund", "KCB" to "KCB Group",
    "EQTY" to "Equity", "COOP" to "Co-op Bank", "ABSA" to "Absa", "SCBK" to "Standard Chartered", "SBIC" to "Stanbic",
    "NCBA" to "NCBA", "DTK" to "Diamond Trust", "IMH" to "I&M", "HFCK" to "HF Group", "KEGN" to "KenGen", "EABL" to "EABL",
    "BAT" to "BAT Kenya", "BRIT" to "Britam", "JUB" to "Jubilee", "CIC" to "CIC Insurance", "KNRE" to "Kenya Re",
    "CTUM" to "Centum", "NSE" to "Nairobi Securities Exchange", "NMG" to "Nation Media", "KQ" to "Kenya Airways",
    "TOTL" to "TotalEnergies", "CARB" to "Carbacid"
)
private val spokenNames = mapOf("Safaricom" to "SCOM", "Kenya Power" to "KPLC", "Ziidi" to "ZIIDI", "KCB Group" to "KCB")
private val shortName = Regex("[A-Z]{2,5}")

private fun listedAs(label: String): String? = label.trim().uppercase().takeIf(listedCompanies::containsKey)
    ?: spokenNames.entries.firstOrNull { label.contains(it.key, true) }?.value

internal fun investmentCompanyName(label: String): String = listedAs(label)?.let(listedCompanies::getValue) ?: label

internal fun investmentTicker(label: String): String = listedAs(label) ?: label.trim().takeIf(shortName::matches) ?: "INV"
