package com.kedevjimmy.pesatrack.documents

/** Plain words for the reader's fixed refusal codes. The code stays visible so a problem can be reported without the PDF. */
internal object MpesaPdfRefusal {
    private val code = Regex("[a-z_]{1,64}")

    fun explain(reason: String): String {
        val why = when (reason) {
            "physical_seven_column_table_not_unique", "official_statement_summary_not_unique" ->
                "We could not find the M-Pesa tables in this PDF. Choose the full statement Safaricom sent you."
            "detailed_totals_mismatch_official_summary" ->
                "The payments we read do not add up to the totals printed on the paper."
            "wallet_chain_ambiguous_or_disconnected", "wallet_endpoint_net_mismatch", "timestamp_internal_balance",
            "timestamp_block_limit", "timestamp_candidate_limit", "informational_balance_mismatch" ->
                "The balances on this paper do not follow from one payment to the next."
            "local_review_timeout", "source_row_limit", "unsupported_document_page_count" ->
                "This statement is too long to read at once. Ask for a shorter period."
            else -> "There is something on this paper we could not read."
        }
        val shown = reason.takeIf { it.matches(code) } ?: "unknown"
        return "$why Nothing was saved. (Code: $shown)"
    }
}
