package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.DebtAccountSnapshot
import com.kedevjimmy.pesatrack.data.local.DebtBalanceQuality
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

/** What is owed where a balance is known, and how many lenders have none. Null means there is no figure to give. */
internal data class DebtTotals(val knownMinor: Long?, val lenders: Int, val unsure: Int, val estimated: Boolean)

/** A zero nobody confirmed is not "nothing owed", so it counts as unsure. */
internal fun debtTotals(open: List<DebtAccountSnapshot>): DebtTotals {
    val (unsure, known) = open.partition { hasUnknownDebtBalance(it) || it.outstandingMinor <= 0L }
    return DebtTotals(if (known.isEmpty()) null else CheckedMoney.orNull { CheckedMoney.sum(known.asSequence().map { it.outstandingMinor }) },
        known.size, unsure.size, known.any { it.balanceQuality == DebtBalanceQuality.ESTIMATED })
}

@Composable
internal fun debtsHead(open: List<DebtAccountSnapshot>, anySettled: Boolean, loaded: Boolean): PlanPageHead {
    val owe = stringResource(R.string.debts_you_owe)
    if (!loaded) return PlanPageHead(owe, stringResource(R.string.debts_not_read), "")
    if (open.isEmpty()) return if (anySettled) PlanPageHead(owe, KesMoneyFormat.amount(0L), stringResource(R.string.debts_all_finished))
        else PlanPageHead(owe, stringResource(R.string.debts_none_found), stringResource(R.string.debts_from_messages))
    val totals = debtTotals(open)
    val known = totals.knownMinor ?: return PlanPageHead(owe, stringResource(R.string.debts_unsure), stringResource(R.string.debts_unsure_line))
    val line = listOfNotNull(pluralStringResource(R.plurals.debts_lenders, totals.lenders, totals.lenders),
        if (totals.unsure > 0) pluralStringResource(R.plurals.debts_more_unsure, totals.unsure, totals.unsure) else null,
        if (totals.estimated) stringResource(R.string.debts_estimated) else null).joinToString(" ")
    return PlanPageHead(owe, KesMoneyFormat.amount(known), line)
}

@Composable
internal fun DebtLenderRow(debt: DebtAccountSnapshot, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val unknown = hasUnknownDebtBalance(debt)
    val lastPaid = debt.lastRepaymentMinor
    val lastPaidAt = debt.lastRepaymentAtEpochMs
    val seenAt = debt.observedAtEpochMs
    val detail = when {
        unknown -> stringResource(R.string.debts_balance_unknown)
        debt.needsSettlementConfirmation -> stringResource(R.string.debts_maybe_finished)
        lastPaid != null && lastPaidAt != null -> stringResource(R.string.debts_last_paid, KesMoneyFormat.number(lastPaid), planDate(lastPaidAt, "d MMMM"))
        seenAt != null -> stringResource(R.string.debts_updated, planDate(seenAt, "d MMMM"))
        else -> stringResource(R.string.debts_estimated)
    }
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen)
        .heightIn(min = PesaDesignTokens.bottomBarHeight).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        AccountProviderMark(debt.name)
        Column(Modifier.weight(1f)) {
            Text(debt.name, color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
            Text(detail, color = scheme.onSurfaceVariant, style = type.bodySmall)
        }
        Text(if (unknown || debt.needsSettlementConfirmation) stringResource(R.string.debts_check) else KesMoneyFormat.number(debt.outstandingMinor),
            color = if (unknown || debt.needsSettlementConfirmation) scheme.primary else scheme.onSurface,
            style = type.titleSmall, fontWeight = FontWeight.Bold)
    }
}

/** The stamp is only for a debt a message or the owner confirmed as settled. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FinishedDebtCard(debt: DebtAccountSnapshot, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val paid = debt.lastRepaymentMinor
    val paidAt = debt.lastRepaymentAtEpochMs
    Surface(onClick = onOpen, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = scheme.surfaceVariant) {
        FlowRow(Modifier.padding(horizontal = 18.dp, vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).widthIn(min = 160.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(debt.name, color = scheme.onSurface, style = type.titleMedium, fontWeight = FontWeight.Bold)
                Text(if (paid != null && paidAt != null)
                    stringResource(R.string.debts_nothing_owed_after, KesMoneyFormat.number(paid), planDate(paidAt, "d MMMM"))
                    else stringResource(R.string.debts_nothing_owed), color = scheme.onSurfaceVariant, style = type.bodyMedium)
            }
            Text(stringResource(R.string.debts_stamp), Modifier.padding(4.dp).rotate(-9f)
                .border(3.dp, planGood(), MaterialTheme.shapes.extraSmall).padding(horizontal = 10.dp, vertical = 5.dp),
                color = planGood(), style = type.titleSmall, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
        }
    }
}
