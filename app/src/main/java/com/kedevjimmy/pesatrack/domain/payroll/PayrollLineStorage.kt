package com.kedevjimmy.pesatrack.domain.payroll

/**
 * The saved table allows only the first kinds of payslip line, so a housing levy, HELB or rounding line could not be
 * saved at all. Those are kept as OTHER with a label that names the kind, and read back by that label. The table, old
 * records and backups stay as they are.
 */
internal object PayrollLineStorage {
    private val named = setOf(PayrollLineType.HOUSING_LEVY, PayrollLineType.STUDENT_LOAN, PayrollLineType.ROUNDING_ADJUSTMENT)

    private fun kind(label: String): PayrollLineType? = named.firstOrNull { label.startsWith(it.title + ":") }
        ?: PayslipFieldReview.knownType(label)?.takeIf { it in named }

    fun encode(draft: PayrollDraft) = draft.copy(lines = draft.lines.map { line ->
        if (line.type !in named) line
        else line.copy(type = PayrollLineType.OTHER,
            label = if (kind(line.label) == line.type) line.label else "${line.type.title}: ${line.label}".take(160).trim())
    })

    fun decode(draft: PayrollDraft) = draft.copy(lines = draft.lines.map { line ->
        if (line.type == PayrollLineType.OTHER) line.copy(type = kind(line.label) ?: PayrollLineType.OTHER) else line
    })
}
