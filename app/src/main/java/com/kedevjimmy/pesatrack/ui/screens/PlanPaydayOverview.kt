package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.rules.SalaryForecastCommitment
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark

/** One dot for each day of a pay cycle. Day 0 is the day the salary came; payday itself has no dot. */
internal data class PaydayDots(val days: Int, val today: Int, val bills: Set<Int>)

/** No dots without a payday, or for a cycle too long to be a real one. */
internal fun paydayDots(startMs: Long?, nowMs: Long, paydayMs: Long?, bills: List<SalaryForecastCommitment>): PaydayDots? {
    if (startMs == null || paydayMs == null) return null
    val start = planDay(startMs)
    val days = planDay(paydayMs) - start
    val today = planDay(nowMs) - start
    if (days !in 1L..62L || today !in 0L..days) return null
    return PaydayDots(days.toInt(), today.toInt(),
        bills.mapNotNull { it.dueEpochMs }.map { planDay(it) - start }.filter { it in today until days }.map(Long::toInt).toSet())
}

internal enum class CyclePart(val label: Int) {
    SPENT(R.string.cycle_spent), SAVED(R.string.cycle_saved), FEES(R.string.cycle_fees), INVESTED(R.string.cycle_invested),
    REPAID(R.string.cycle_repaid), LENT(R.string.cycle_lent), LEFT(R.string.cycle_left)
}

/** [parts] add up to [totalMinor], unless more went out than came in: then [overMinor] is the difference. */
internal data class CycleMoney(val totalMinor: Long, val fromSavingsMinor: Long, val overMinor: Long, val parts: List<Pair<CyclePart, Long>>)

/** Where the money of one pay cycle went. Money taken back out of savings counts as money to use. */
internal fun cycleMoney(incomeMinor: Long, spentMinor: Long, feesMinor: Long, savedMinor: Long, investedMinor: Long,
    repaidMinor: Long, lentMinor: Long): CycleMoney? {
    val fromSavings = if (savedMinor < 0L) CheckedMoney.orNull { CheckedMoney.negate(savedMinor) } ?: return null else 0L
    val total = CheckedMoney.orNull { CheckedMoney.add(incomeMinor, fromSavings) } ?: return null
    val out = listOf(CyclePart.SPENT to spentMinor, CyclePart.SAVED to savedMinor.coerceAtLeast(0L), CyclePart.FEES to feesMinor,
        CyclePart.INVESTED to investedMinor, CyclePart.REPAID to repaidMinor, CyclePart.LENT to lentMinor)
    val left = CheckedMoney.orNull { CheckedMoney.subtract(total, CheckedMoney.sum(out.asSequence().map { it.second })) } ?: return null
    return CycleMoney(total, fromSavings, if (left < 0L) CheckedMoney.negate(left) else 0L,
        (out + (CyclePart.LEFT to left)).filter { it.second > 0L })
}

@Composable
private fun waitingColor(): Color = if (isWaveDark()) PesaDesignTokens.waveBarDark else PesaDesignTokens.waveBar

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PaydayDotGrid(dots: PaydayDots) {
    val scheme = MaterialTheme.colorScheme
    val described = stringResource(R.string.payday_dots_described, dots.today, dots.days - dots.today, dots.bills.size)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = described },
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            (0 until dots.days).chunked(10).forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { day ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(22.dp).background(when {
                                day in dots.bills -> PesaDesignTokens.waveSun
                                day < dots.today -> waitingColor()
                                day == dots.today -> scheme.background
                                else -> scheme.outlineVariant
                            }, CircleShape).then(if (day == dots.today) Modifier.border(3.dp, scheme.primary, CircleShape) else Modifier))
                        }
                    }
                    if (week.size < 10) Spacer(Modifier.weight((10 - week.size).toFloat()))
                }
            }
        }
        FlowRow(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            DotKey(R.string.payday_gone, waitingColor())
            DotKey(R.string.plan_road_today, scheme.background, scheme.primary)
            if (dots.bills.isNotEmpty()) DotKey(R.string.payday_bill_due, PesaDesignTokens.waveSun)
            DotKey(R.string.payday_to_go, scheme.outlineVariant)
        }
    }
}

@Composable
private fun DotKey(label: Int, color: Color, ring: Color? = null) = Row(verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.size(12.dp).background(color, CircleShape).then(if (ring != null) Modifier.border(2.dp, ring, CircleShape) else Modifier))
    Text(stringResource(label), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
}

@Composable
internal fun CycleMoneyBlock(money: CycleMoney) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val extra = if (isWaveDark()) PesaDesignTokens.wavePartsDark else PesaDesignTokens.waveParts
    val colors = mapOf(CyclePart.SPENT to scheme.primary, CyclePart.SAVED to extra[0], CyclePart.FEES to extra[1],
        CyclePart.INVESTED to planGood(), CyclePart.REPAID to extra[2], CyclePart.LENT to scheme.onSurfaceVariant,
        CyclePart.LEFT to waitingColor())
    Column {
        PlanPageHeading(stringResource(R.string.cycle_where, KesMoneyFormat.amount(money.totalMinor)))
        if (money.parts.isNotEmpty()) Row(Modifier.padding(vertical = 6.dp).fillMaxWidth().height(26.dp)
            .clip(RoundedCornerShape(PesaDesignTokens.heroRadius)).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            val all = money.parts.sumOf { it.second.toDouble() }
            money.parts.forEach { (part, minor) ->
                Box(Modifier.weight((minor / all).toFloat().coerceAtLeast(0.015f)).fillMaxHeight().background(colors.getValue(part)))
            }
        }
        money.parts.forEachIndexed { index, (part, minor) ->
            if (index > 0) HorizontalDivider(color = scheme.outlineVariant)
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 6.dp).semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(12.dp).background(colors.getValue(part), CircleShape))
                Text(stringResource(part.label), Modifier.weight(1f), color = scheme.onSurfaceVariant, style = type.bodyLarge)
                Text(KesMoneyFormat.number(minor), color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
            }
        }
        val notes = listOfNotNull(
            money.overMinor.takeIf { it > 0L }?.let { stringResource(R.string.cycle_over, KesMoneyFormat.amount(it)) },
            money.fromSavingsMinor.takeIf { it > 0L }?.let { stringResource(R.string.cycle_from_savings, KesMoneyFormat.amount(it)) },
            if (money.parts.any { it.first == CyclePart.LEFT }) stringResource(R.string.cycle_not_balance) else null)
        if (notes.isNotEmpty()) Text(notes.joinToString(" "), Modifier.padding(top = 6.dp), color = scheme.onSurfaceVariant, style = type.bodySmall)
    }
}
