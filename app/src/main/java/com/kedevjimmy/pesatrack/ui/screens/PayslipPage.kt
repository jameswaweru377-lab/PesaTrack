package com.kedevjimmy.pesatrack.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.SalaryReceipt
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.model.SmartRule
import com.kedevjimmy.pesatrack.domain.payroll.*
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark

/** The deductions of a payslip by kind, largest first. Null when the saved figures do not add up. */
internal fun payslipParts(draft: PayrollDraft): List<Pair<PayrollLineType, Long>>? =
    runCatching { PayrollJournalPolicy.validate(draft) }.getOrNull()?.employeeByType?.toList()?.sortedByDescending { it.second }

/** What each kind of deduction took in the payslip's year, up to its month. Null when one month cannot be added. */
internal fun payslipYear(records: List<PayrollRecord>, upTo: PayrollRecord): List<Pair<PayrollLineType, Long>>? {
    val year = upTo.draft.period.take(4)
    val parts = records.filter { it.draft.period.take(4) == year && it.draft.period <= upTo.draft.period }
        .flatMap { payslipParts(it.draft) ?: return null }
    return parts.groupBy({ it.first }, { it.second }).map { (type, amounts) ->
        type to (CheckedMoney.orNull { CheckedMoney.sum(amounts.asSequence()) } ?: return null)
    }.sortedByDescending { it.second }
}

@Composable
private fun PayrollLineType.label(): String = when (this) {
    PayrollLineType.TAX -> stringResource(R.string.payslip_tax)
    PayrollLineType.HEALTH -> stringResource(R.string.payslip_health)
    PayrollLineType.HOUSING_LEVY -> stringResource(R.string.payslip_housing)
    PayrollLineType.STUDENT_LOAN -> stringResource(R.string.payslip_student)
    PayrollLineType.ROUNDING_ADJUSTMENT -> stringResource(R.string.payslip_rounding)
    PayrollLineType.OTHER -> stringResource(R.string.payslip_other)
    else -> title
}

/** One payslip beside the salary that came in. Reading it changes no money. */
@Composable
internal fun PayslipPage(
    records: List<PayrollRecord>, receipts: List<SalaryReceipt>, rule: SmartRule?, startId: String?, busy: Boolean, error: String?, message: String?,
    onBack: () -> Unit, onImport: () -> Unit, onManual: () -> Unit, onEdit: (PayrollRecord) -> Unit, padding: PaddingValues
) {
    val sorted = remember(records) { records.sortedWith(compareBy({ it.draft.period }, { it.createdAtEpochMs })) }
    var selectedId by rememberSaveable { mutableStateOf(startId) }
    var wholeYear by rememberSaveable { mutableStateOf(false) }
    val at = sorted.indexOfFirst { it.id == selectedId }.takeIf { it >= 0 } ?: sorted.lastIndex
    val shown = sorted.getOrNull(at)
    val draft = shown?.draft
    val head = if (draft == null) PlanPageHead(stringResource(R.string.payslip_after),
        stringResource(if (busy) R.string.payday_loading else R.string.home_not_set), "")
        else PlanPageHead(stringResource(R.string.payslip_after), KesMoneyFormat.amount(draft.netMinor),
            stringResource(R.string.payslip_before, KesMoneyFormat.amount(draft.grossMinor)))
    WavePage(stringResource(R.string.salary_payslip), head, padding, onBack, null, {}, "paycheck-analysis-page",
        barActions = {
            if (shown != null) IconButton({ onEdit(shown) }, enabled = !busy) {
                Icon(Icons.Rounded.Edit, stringResource(R.string.payslip_edit), tint = PesaDesignTokens.waveOnHeader)
            }
        },
        above = if (draft == null) null else ({
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(payslipMonth(draft.period), color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold)
                    // Two employers can pay in one month.
                    if (sorted.count { it.draft.period == draft.period } > 1) Text(draft.employer, color = PesaDesignTokens.waveOnHeaderMuted,
                        style = MaterialTheme.typography.bodySmall)
                }
                MonthArrow(false, at > 0) { selectedId = sorted[at - 1].id }
                MonthArrow(true, at < sorted.lastIndex) { selectedId = sorted[at + 1].id }
            }
        })) {
        if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
        message?.let { item { Text(it, color = MaterialTheme.colorScheme.primary) } }
        if (shown == null || draft == null) {
            if (!busy) item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.payslip_none), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.payslip_none_line), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            item { PayslipCheck(draft.netMinor, payslipReceipt(shown, receipts, rule)) }
            item {
                PlanPageHeading(stringResource(R.string.payslip_where))
                val parts = payslipParts(draft)
                if (parts == null) Text(stringResource(R.string.payslip_wrong), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else PayslipParts(draft.netMinor, parts)
            }
            val year = payslipYear(sorted, shown)
            if (!year.isNullOrEmpty()) item {
                val name = draft.period.take(4)
                PlanPageHeading(stringResource(R.string.payslip_year)) {
                    if (year.size > 2) TextButton({ wholeYear = !wholeYear }) {
                        Text(stringResource(if (wholeYear) R.string.home_month_less else R.string.rpt_see_all))
                    }
                }
                if (wholeYear) SalaryBox {
                    year.forEachIndexed { index, (type, amount) ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        PartRow(null, type.label(), amount)
                    }
                } else YearTiles(year.take(2), name)
            }
        }
        item {
            val canRead = Build.VERSION.SDK_INT >= 35
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) {
                    if (canRead) Button(onImport, Modifier.weight(1f).fillMaxHeight().heightIn(min = 54.dp).testTag("paycheck-import"), !busy,
                        MaterialTheme.shapes.medium) { Text(stringResource(R.string.payslip_add_pdf), fontWeight = FontWeight.Bold) }
                    SoftButton(stringResource(R.string.payslip_type), Modifier.weight(1f).fillMaxHeight().testTag("paycheck-manual"), !busy, onManual)
                }
                Text(stringResource(if (canRead) R.string.payslip_private else R.string.payslip_old_phone),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun MonthArrow(next: Boolean, enabled: Boolean, onClick: () -> Unit) = IconButton(onClick, enabled = enabled) {
    Icon(if (next) Icons.AutoMirrored.Rounded.KeyboardArrowRight else Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
        stringResource(if (next) R.string.payslip_next else R.string.payslip_previous),
        tint = PesaDesignTokens.waveOnHeader.copy(alpha = if (enabled) 1f else 0.4f))
}

/** What the payslip says beside what came in. */
@Composable
private fun PayslipCheck(netMinor: Long, received: SalaryReceipt?) {
    val scheme = MaterialTheme.colorScheme
    val gap = received?.let { CheckedMoney.orNull { CheckedMoney.subtract(it.amountMinor, netMinor) } }
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, scheme.surfaceVariant) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val sides = @Composable { modifier: Modifier ->
                CheckSide(R.string.payslip_says, KesMoneyFormat.number(netMinor), modifier)
                CheckSide(R.string.payslip_received, received?.let { KesMoneyFormat.number(it.amountMinor) }
                    ?: stringResource(R.string.payslip_not_yet), modifier)
            }
            if (planLargeText()) sides(Modifier.fillMaxWidth()) else Row { sides(Modifier.weight(1f)) }
            val cameIn = received?.let { stringResource(R.string.payslip_came, planDate(it.receivedAtEpochMs, "EEE d MMMM")) }
            if (gap == 0L && cameIn != null) GoodLine(stringResource(R.string.payslip_match) + " " + cameIn)
            else Text(if (cameIn == null) stringResource(R.string.payslip_none_line_found) else payslipGap(gap) + ". " + cameIn,
                color = scheme.onSurface, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun CheckSide(label: Int, value: String, modifier: Modifier) = Column(modifier.semantics(mergeDescendants = true) {}) {
    Text(stringResource(label), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    Text(value, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
}

/** What is kept and every deduction. Together they are the pay before deductions. */
@Composable
private fun PayslipParts(netMinor: Long, parts: List<Pair<PayrollLineType, Long>>) {
    val palette = if (isWaveDark()) PesaDesignTokens.wavePartsDark else PesaDesignTokens.waveParts
    // The largest few each have their own colour. Small ones after that share grey.
    val own = palette + MaterialTheme.colorScheme.primary
    val rest = MaterialTheme.colorScheme.onSurfaceVariant
    val colors = parts.indices.map { own.getOrElse(it) { rest } }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth().height(16.dp).clip(MaterialTheme.shapes.small), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            (listOf(netMinor to planGood()) + parts.mapIndexed { index, part -> part.second to colors[index] }).forEach { (amount, color) ->
                if (amount > 0L) Box(Modifier.weight(amount.toFloat()).fillMaxHeight().background(color))
            }
        }
        SalaryBox {
            PartRow(planGood(), stringResource(R.string.payslip_keep), netMinor)
            parts.forEachIndexed { index, (type, amount) ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                PartRow(colors[index], type.label(), amount)
            }
        }
    }
}

@Composable
private fun PartRow(color: Color?, name: String, amountMinor: Long) = Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 6.dp)
    .semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    if (color != null) Box(Modifier.size(12.dp).background(color, MaterialTheme.shapes.extraSmall))
    Text(name, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge)
    Text(KesMoneyFormat.number(amountMinor), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold)
}

@Composable
private fun YearTiles(parts: List<Pair<PayrollLineType, Long>>, year: String) {
    val tiles = @Composable { modifier: Modifier ->
        parts.forEach { (type, amount) ->
            Surface(modifier, MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceVariant) {
                Column(Modifier.padding(14.dp)) {
                    Text(stringResource(R.string.payslip_in_year, type.label(), year), color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                    Text(KesMoneyFormat.number(amount), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
    if (planLargeText()) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { tiles(Modifier.fillMaxWidth()) }
    else Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) { tiles(Modifier.weight(1f).fillMaxHeight()) }
}
