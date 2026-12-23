package com.kedevjimmy.pesatrack.ui.screens


/** Short screen label only; the full identifier is never shown in this list. */
internal fun compactAccountLabel(raw: String): String = raw
    .replace(Regex("(?i)(\\s+of)?\\s+Kenya(?=\\s*(?:\\(|$))"), "")
    .replace(Regex("\\(\\s*•+\\s*([^)]*)\\)")) { match ->
        val suffix = match.groupValues[1].trim()
        if (suffix.matches(Regex("[A-Za-z0-9]{1,4}"))) "··· ${suffix.takeLast(3)}"
        else ""
    }.trimEnd()

internal fun investmentCompanyName(label: String): String = when {
    label.equals("SCOM", true) || label.contains("Safaricom", true) -> "Safaricom"
    label.equals("KPLC", true) || label.contains("Kenya Power", true) -> "Kenya Power"
    label.equals("ZIIDI", true) || label.contains("Ziidi", true) -> "Ziidi Money Market Fund"
    label.equals("KCB", true) || label.contains("KCB Group", true) -> "KCB Group"
    else -> label
}

internal fun investmentTicker(label: String): String = when {
    label.equals("SCOM", true) || label.contains("Safaricom", true) -> "SCOM"
    label.equals("KPLC", true) || label.contains("Kenya Power", true) -> "KPLC"
    label.equals("ZIIDI", true) || label.contains("Ziidi", true) -> "ZIIDI"
    label.equals("KCB", true) || label.contains("KCB Group", true) -> "KCB"
    else -> "INV"
}
