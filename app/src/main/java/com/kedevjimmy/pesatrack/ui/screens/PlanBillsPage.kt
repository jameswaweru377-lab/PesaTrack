package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import com.kedevjimmy.pesatrack.domain.rules.SalaryForecastCommitment
import com.kedevjimmy.pesatrack.planning.BillCadence
import com.kedevjimmy.pesatrack.planning.ScheduledBill
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import java.util.Calendar

internal data class BillLine(val key: String, val ruleId: String, val name: String, val amountMinor: Long, val dueMs: Long?)

/** What is still to pay. [totalMinor] is null when the amounts cannot be added up. */
internal data class BillsToPay(val lines: List<BillLine>, val totalMinor: Long?, val count: Int, val beforePayday: Boolean)

/**
 * [due] is the list Plan takes off money left, so both pages show the same bills and the same total.
 * This month's bills that fall after payday follow it, but are not part of its total.
 */
internal fun billsToPay(due: List<SalaryForecastCommitment>?, month: List<ScheduledBill>, beforePayday: Boolean): BillsToPay {
    val unpaid = month.filter { it.dueThisMonth && it.remainingMinor > 0L }.map {
        BillLine(it.rule.id, it.rule.id, it.rule.displayLabel ?: it.rule.name, it.remainingMinor, it.nextDueEpochMs)
    }
    val first = due?.map { BillLine(it.id, it.id.substringBeforeLast(':'), it.label, it.amountMinor, it.dueEpochMs) } ?: unpaid
    val known = first.map { it.ruleId }.toSet()
    val later = if (due == null) emptyList() else unpaid.filter { it.ruleId !in known }
    return BillsToPay(first + later, CheckedMoney.orNull { CheckedMoney.sum(first.asSequence().map { it.amountMinor }) },
        first.size, beforePayday && due != null)
}

internal enum class BillMark { DUE, PAID }

/** Which days of the month have a bill. A day with one bill paid and another unpaid is still due. */
internal fun billMarks(bills: List<ScheduledBill>, year: Int, month: Int): Map<Int, BillMark> {
    val calendar = Calendar.getInstance(LedgerClock.zone).apply { clear(); set(year, month, 1, 12, 0) }
    val last = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstWeekday = calendar.get(Calendar.DAY_OF_WEEK)
    val marks = mutableMapOf<Int, BillMark>()
    bills.forEach { bill ->
        val days = if (bill.cadence == BillCadence.WEEKLY) {
            val weekday = bill.dueDayOfWeek ?: return@forEach
            (1 + (weekday - firstWeekday + 7) % 7)..last step 7
        } else (bill.dueDay ?: return@forEach).coerceIn(1, last).let { it..it step 1 }
        val each = bill.rule.plannedAmountMinor ?: 0L
        val paid = when {
            bill.remainingMinor <= 0L -> Int.MAX_VALUE
            each > 0L -> (bill.paidMinor / each).toInt()
            else -> 0
        }
        days.forEachIndexed { index, day ->
            val mark = if (index < paid) BillMark.PAID else BillMark.DUE
            if (marks[day] != BillMark.DUE) marks[day] = mark
        }
    }
    return marks
}

@Composable
internal fun billsHead(toPay: BillsToPay, paidCount: Int, monthMs: Long, loaded: Boolean): PlanPageHead {
    val label = if (toPay.beforePayday) stringResource(R.string.bills_before_payday)
        else stringResource(R.string.bills_left_in, planDate(monthMs, "MMMM"))
    if (!loaded) return PlanPageHead(label, stringResource(R.string.money_left_unknown), "")
    val paid = if (paidCount > 0) stringResource(R.string.bills_already_paid, paidCount) else null
    val line = when {
        toPay.count > 0 -> listOfNotNull(pluralStringResource(R.plurals.bills_to_go, toPay.count, toPay.count), paid).joinToString(", ")
        paidCount > 0 -> stringResource(R.string.bills_all_paid)
        else -> stringResource(R.string.bills_none_line)
    }
    return PlanPageHead(label, toPay.totalMinor?.let(KesMoneyFormat::amount) ?: stringResource(R.string.money_left_unknown), line)
}

/** The month at a glance. The month's name opens the next few months. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BillsMonth(months: List<Long>, shown: Int, todayMs: Long, bills: List<ScheduledBill>, onMonth: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    var choosing by remember { mutableStateOf(false) }
    val month = Calendar.getInstance(LedgerClock.zone).apply { timeInMillis = months[shown]; set(Calendar.DAY_OF_MONTH, 1) }
    val marks = billMarks(bills, month.get(Calendar.YEAR), month.get(Calendar.MONTH))
    val today = if (shown == 0) Calendar.getInstance(LedgerClock.zone).apply { timeInMillis = todayMs }.get(Calendar.DAY_OF_MONTH) else null
    val blanks = (month.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7
    Column(Modifier.fillMaxWidth()) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            Box {
                TextButton({ choosing = true }, contentPadding = PaddingValues(0.dp)) {
                    Text(planDate(months[shown], "MMMM"), color = scheme.onSurface, style = type.titleMedium, fontWeight = FontWeight.Bold)
                    Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.bills_choose_month), tint = scheme.primary)
                }
                DropdownMenu(choosing, { choosing = false }) {
                    months.forEachIndexed { index, at ->
                        DropdownMenuItem({ Text(planDate(at, "MMMM yyyy")) }, { choosing = false; onMonth(index) },
                            trailingIcon = if (index == shown) ({ Icon(Icons.Rounded.Check, null) }) else null)
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                BillKey(R.string.bills_due) { Box(Modifier.size(11.dp).background(scheme.primary, CircleShape)) }
                BillKey(R.string.plan_bill_paid) { Icon(Icons.Rounded.Check, null, Modifier.size(15.dp), tint = planGood()) }
                BillKey(R.string.plan_road_today) { Box(Modifier.size(11.dp).border(2.dp, scheme.primary, CircleShape)) }
            }
        }
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
            // 2 January 2023 was a Monday.
            (0..6).forEach { day ->
                Text(planDate(1_672_650_000_000L + day * 86_400_000L, "EEE").take(1), Modifier.weight(1f), textAlign = TextAlign.Center,
                    color = scheme.onSurfaceVariant, style = type.labelMedium)
            }
        }
        (List<Int?>(blanks) { null } + (1..month.getActualMaximum(Calendar.DAY_OF_MONTH))).chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day -> BillDay(day, day?.let(marks::get), day != null && day == today, Modifier.weight(1f)) }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun BillKey(label: Int, mark: @Composable () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    mark()
    Text(stringResource(label), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun BillDay(day: Int?, mark: BillMark?, today: Boolean, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val spoken = listOfNotNull(day?.toString(), if (today) stringResource(R.string.plan_road_today) else null, when (mark) {
        BillMark.DUE -> stringResource(R.string.bills_due)
        BillMark.PAID -> stringResource(R.string.plan_bill_paid)
        null -> null
    }).joinToString(", ")
    Box(modifier.heightIn(min = 40.dp).semantics(mergeDescendants = true) {}, contentAlignment = Alignment.Center) {
        if (day != null) Box(Modifier.sizeIn(minWidth = 36.dp, minHeight = 36.dp)
            .border(2.dp, if (today) scheme.primary else Color.Transparent, CircleShape).padding(if (today) 4.dp else 0.dp)
            .background(if (mark == BillMark.DUE) scheme.primary else Color.Transparent, CircleShape)
            .clearAndSetSemantics { contentDescription = spoken }, contentAlignment = Alignment.Center) {
            Text(day.toString(), style = MaterialTheme.typography.bodyMedium, color = when {
                mark == BillMark.DUE -> scheme.onPrimary
                mark == BillMark.PAID -> planGood()
                today -> scheme.primary
                else -> scheme.onSurface
            }, fontWeight = if (mark != null || today) FontWeight.Bold else FontWeight.Normal)
            if (mark == BillMark.PAID) Icon(Icons.Rounded.Check, null, Modifier.align(Alignment.BottomEnd).size(12.dp), tint = planGood())
        }
    }
}

/** A section title inside a Plan page. A control sits beside it, or under it when the text is large. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlanPageHeading(title: String, beside: @Composable () -> Unit = {}) = FlowRow(Modifier.fillMaxWidth()
    .heightIn(min = PesaDesignTokens.minimumTouchTarget), horizontalArrangement = Arrangement.SpaceBetween,
    itemVerticalAlignment = Alignment.CenterVertically) {
    Text(title, Modifier.padding(vertical = 12.dp).semantics { heading() }, color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    beside()
}
