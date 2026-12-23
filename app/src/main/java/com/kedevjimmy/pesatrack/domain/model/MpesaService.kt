package com.kedevjimmy.pesatrack.domain.model

/** What a service does with money. Only [MONEY] holds any, so only [MONEY] can ever add to a total. */
enum class MpesaServiceKind { MONEY, SHARES, DEBT, HELPER }

/**
 * The services a person opens from the M-Pesa menu. [id] is saved, so it never changes.
 * Pochi is kept with savings so that business money is not offered as money to spend.
 */
enum class MpesaService(val id: String, val title: String, val kind: MpesaServiceKind, val providerKeys: List<String> = emptyList()) {
    ZIIDI("ziidi", "Ziidi", MpesaServiceKind.MONEY, listOf("SAFARICOM_ZIIDI")),
    ZIIDI_SHARIAH("ziidi_shariah", "Ziidi Shariah", MpesaServiceKind.MONEY, listOf("SAFARICOM_ZIIDI_SHARIAH")),
    MSHWARI("mshwari", "M-Shwari", MpesaServiceKind.MONEY, listOf("NCBA_MSHWARI_SAVINGS", "NCBA_MSHWARI_LOCK_SAVINGS")),
    KCB_MPESA("kcb_mpesa", "KCB M-Pesa", MpesaServiceKind.MONEY, listOf("KCB_MPESA_SAVINGS")),
    POCHI("pochi", "Pochi la Biashara", MpesaServiceKind.MONEY, listOf("SAFARICOM_POCHI")),
    MALI("mali", "Mali", MpesaServiceKind.MONEY, listOf("SAFARICOM_MALI")),
    ZIIDI_TRADER("ziidi_trader", "Ziidi Trader", MpesaServiceKind.SHARES),
    FULIZA("fuliza", "Fuliza", MpesaServiceKind.DEBT, listOf("SAFARICOM_FULIZA")),
    FARAJA("faraja", "Faraja", MpesaServiceKind.DEBT, listOf("SAFARICOM_FARAJA")),
    RATIBA("ratiba", "Ratiba", MpesaServiceKind.HELPER),
    SHIRIKI_PAY("shiriki_pay", "Shiriki Pay", MpesaServiceKind.HELPER),
    MPESA_GO("mpesa_go", "M-Pesa Go", MpesaServiceKind.HELPER),
    TUNZA_MAPATO("tunza_mapato", "Tunza Mapato", MpesaServiceKind.HELPER);

    companion object {
        fun byId(id: String?): MpesaService? = entries.firstOrNull { it.id == id }

        /** The service an account with this name belongs to. A whole name for the short ones: "Mali" is not "Malindi". */
        fun holding(accountName: String): MpesaService? = when {
            accountName.contains(MSHWARI.title, true) -> MSHWARI
            accountName.contains(KCB_MPESA.title, true) -> KCB_MPESA
            else -> entries.firstOrNull { it.kind == MpesaServiceKind.MONEY && it.title.equals(accountName.trim(), true) }
        }

        private val ziidi = Regex("\\bziidi\\b(?:\\s+(shariah|trader)\\b)?", RegexOption.IGNORE_CASE)

        /**
         * The service a payment names, to ask about and never to decide on. Only Ziidi's names are clear enough:
         * a payment to "Pochi la Biashara" is usually to somebody else's.
         */
        fun namedIn(counterparty: String?): MpesaService? {
            val found = counterparty?.let(ziidi::find) ?: return null
            return when (found.groupValues[1].lowercase()) {
                "shariah" -> ZIIDI_SHARIAH
                "trader" -> ZIIDI_TRADER
                else -> ZIIDI
            }
        }
    }
}
