package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.SalaryReceipt
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark

/** Decoration: the text above it says the days, and the bills are listed below. */
@Composable
internal fun PlanRoadScene(road: PlanRoad, signText: Int = R.string.plan_road_sign) {
    val matatu = painterResource(R.drawable.plan_matatu)
    val icons = road.pins.map { rememberVectorPainter(categoryIconVisual(planBillFriendlyName(it.label)).icon) }
    val measurer = rememberTextMeasurer()
    val sign = stringResource(signText)
    val bold = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold)
    Canvas(Modifier.fillMaxWidth().aspectRatio(390f / 121f)) {
        val unit = size.width / 390f
        fun at(x: Float, y: Float) = Offset(x * unit, y * unit)
        fun write(text: String, height: Float, color: Color, centre: Offset) {
            val textSize = (height * unit).toSp()
            val laid = measurer.measure(text, bold.copy(fontSize = textSize, lineHeight = textSize))
            drawText(laid, color, centre - Offset(laid.size.width / 2f, laid.size.height / 2f))
        }
        val pole = PesaDesignTokens.waveOnHeaderMuted
        drawPath(Path().apply {
            moveTo(0f, 97 * unit)
            cubicTo(50 * unit, 82 * unit, 90 * unit, 90 * unit, 140 * unit, 86 * unit)
            cubicTo(190 * unit, 82 * unit, 250 * unit, 76 * unit, 300 * unit, 86 * unit)
            cubicTo(350 * unit, 96 * unit, 360 * unit, 90 * unit, 390 * unit, 84 * unit)
            lineTo(390 * unit, 97 * unit)
            close()
        }, Color.White.copy(alpha = .07f))
        listOf(22f to 17f, 186f to 13f).forEach { (x, half) ->
            drawLine(PesaDesignTokens.waveTrunk, at(x, 97f), at(x, 81f), 3 * unit)
            drawOval(PesaDesignTokens.waveTree, at(x - half, 72f), Size(2 * half * unit, 12 * unit))
        }
        drawRect(PesaDesignTokens.waveRoad, at(0f, 97f), Size(size.width, 24 * unit))
        drawLine(PesaDesignTokens.waveBar.copy(alpha = .7f), at(0f, 109f), at(390f, 109f), 2 * unit,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14 * unit, 12 * unit)))
        road.pins.forEachIndexed { index, pin ->
            drawLine(pole, at(pin.x, pin.y), at(pin.x, 97f), 2 * unit)
            drawCircle(Color.White, 13 * unit, at(pin.x, pin.y))
            paint(icons[index], at(pin.x - 8, pin.y - 8), Size(16 * unit, 16 * unit), PesaDesignTokens.waveHeader)
        }
        if (road.hasPayday) {
            drawLine(Color.White, at(PLAN_ROAD_FLAG, 97f), at(PLAN_ROAD_FLAG, 30f), 3 * unit, StrokeCap.Round)
            drawPath(Path().apply {
                moveTo(PLAN_ROAD_FLAG * unit, 31 * unit)
                listOf(380f to 31f, 374f to 39f, 380f to 47f, PLAN_ROAD_FLAG to 47f).forEach { (x, y) -> lineTo(x * unit, y * unit) }
                close()
            }, PesaDesignTokens.waveSun)
        } else {
            drawLine(pole, at(340f, 97f), at(340f, 60f), 3 * unit)
            drawCircle(PesaDesignTokens.waveSun, 17 * unit, at(340f, 48f))
            write("?", 20f, PesaDesignTokens.waveHeader, at(340f, 48f))
        }
        // The front of the matatu, not its light, stands at today.
        paint(matatu, at(road.front - 99, 48f), Size(146 * unit, 62 * unit))
        write(sign, 8f, PesaDesignTokens.waveSun, at(road.front - 55, 55f))
    }
}

private fun DrawScope.paint(painter: Painter, topLeft: Offset, area: Size, tint: Color? = null) =
    translate(topLeft.x, topLeft.y) {
        with(painter) { draw(area, colorFilter = tint?.let { ColorFilter.tint(it) }) }
    }

/** A null figure could not be read; it never stands for zero. */
internal data class PlanTiles(
    val budget: PlanBudgetPace? = null, val budgetSpent: List<Long> = emptyList(), val hasBudgets: Boolean = false,
    val goalSaved: Long? = null, val goalTarget: Long? = null, val hasGoals: Boolean = false,
    val debts: PlanDebts? = null, val salaries: List<SalaryReceipt>? = null
)

/** Budgets, savings goals, debts and salary. Each tile opens its page. */
@Composable
internal fun PlanWaveTiles(
    data: PlanTiles, hidden: Boolean, onBudgets: () -> Unit, onGoals: () -> Unit, onDebts: () -> Unit, onSalary: () -> Unit
) {
    val unknown = stringResource(R.string.money_left_unknown)
    val number = { minor: Long -> if (hidden) PLAN_MASK else KesMoneyFormat.number(minor) }
    val budgetText = when {
        data.budget == null -> if (data.hasBudgets) unknown else stringResource(R.string.plan_budgets_none)
        data.budget.overLimit -> stringResource(R.string.plan_over, number(data.budget.spent - data.budget.limit))
        else -> stringResource(R.string.plan_left, number(data.budget.limit - data.budget.spent))
    }
    val goalText = when {
        !data.hasGoals -> stringResource(R.string.plan_goals_none)
        data.goalSaved == null -> unknown
        else -> stringResource(R.string.plan_saved, number(data.goalSaved))
    }
    val debts = data.debts
    val debtText = if (debts == null) unknown else when (debts.state) {
        PlanDebtState.OWED -> stringResource(if (debts.estimated) R.string.plan_owed_about else R.string.plan_owed, number(debts.owedMinor))
        PlanDebtState.UNSURE -> stringResource(R.string.plan_owed_unsure)
        PlanDebtState.CLEAR -> stringResource(R.string.plan_owed_clear)
        PlanDebtState.NONE -> stringResource(R.string.plan_owed_none)
    }
    val salary = data.salaries?.firstOrNull()
    val salaryText = when {
        data.salaries == null -> unknown
        salary == null -> stringResource(R.string.plan_salary_none)
        else -> stringResource(R.string.plan_salary_on, number(salary.amountMinor), planDate(salary.receivedAtEpochMs, "d MMM"))
    }
    val jar = if (hidden || data.goalSaved == null || data.goalTarget == null) 0f
        else ringFraction(planProgressPercent(data.goalSaved, data.goalTarget)) ?: 0f
    val owing = debts?.state == PlanDebtState.OWED || debts?.state == PlanDebtState.UNSURE
    val tiles = listOf<@Composable (Modifier) -> Unit>(
        { PlanTile(R.string.plan_budgets, budgetText, onBudgets, it) {
            BudgetBar(if (hidden) emptyList() else data.budgetSpent, data.budget?.limit ?: 0L)
        } },
        { PlanTile(R.string.plan_goals, goalText, onGoals, it) { SavingsJar(jar) } },
        { PlanTile(R.string.plan_debts, debtText, onDebts, it) {
            Icon(Icons.Rounded.SwapHoriz, null, Modifier.size(38.dp), tint = if (owing) MaterialTheme.colorScheme.primary else quiet())
        } },
        { PlanTile(R.string.plan_salary, salaryText, onSalary, it) {
            SalaryBars(if (hidden) emptyList() else data.salaries.orEmpty().take(6).reversed().map { receipt -> receipt.amountMinor })
        } }
    )
    Column(verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        tiles.chunked(if (planLargeText()) 1 else 2).forEach { line ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
                line.forEach { tile -> tile(Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

@Composable
private fun PlanTile(name: Int, detail: String, onOpen: () -> Unit, modifier: Modifier, picture: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(onClick = onOpen, modifier = modifier.heightIn(min = 112.dp), shape = MaterialTheme.shapes.medium, color = scheme.surfaceVariant) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
            Box(Modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.CenterStart) { picture() }
            Column {
                Text(stringResource(name), color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(detail, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun quiet(): Color = if (isWaveDark()) PesaDesignTokens.waveBarDark else PesaDesignTokens.waveBar

/** One piece per budget, measured against the whole limit. Past the limit the pieces fill the bar. */
@Composable
private fun BudgetBar(spent: List<Long>, limit: Long) {
    val colors = listOf(MaterialTheme.colorScheme.primary) +
        if (isWaveDark()) PesaDesignTokens.wavePartsDark else PesaDesignTokens.waveParts
    val total = maxOf(limit.toDouble(), spent.sumOf { it.toDouble() })
    val shares = if (total <= 0.0) emptyList() else spent.map { (it / total).toFloat() }.filter { it > 0.01f }
    Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(PesaDesignTokens.barRadius)).background(quiet().copy(alpha = .5f)),
        horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        shares.forEachIndexed { index, share -> Box(Modifier.weight(share).fillMaxHeight().background(colors[index % colors.size])) }
        val rest = 1f - shares.sum()
        if (rest > 0.01f) Spacer(Modifier.weight(rest))
    }
}

/** Fills as the goals do. Drawn on a 48 by 58 board. */
@Composable
internal fun SavingsJar(share: Float, modifier: Modifier = Modifier.size(width = 36.dp, height = 44.dp)) {
    val glass = MaterialTheme.colorScheme.onSurfaceVariant
    val inside = MaterialTheme.colorScheme.background
    val fill = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        val unit = size.width / 48f
        val body = Path().apply {
            moveTo(8 * unit, 14 * unit)
            lineTo(40 * unit, 14 * unit)
            cubicTo(43 * unit, 17 * unit, 44 * unit, 20 * unit, 44 * unit, 24 * unit)
            lineTo(44 * unit, 48 * unit)
            cubicTo(44 * unit, 52 * unit, 41 * unit, 55 * unit, 37 * unit, 55 * unit)
            lineTo(11 * unit, 55 * unit)
            cubicTo(7 * unit, 55 * unit, 4 * unit, 52 * unit, 4 * unit, 48 * unit)
            lineTo(4 * unit, 24 * unit)
            cubicTo(4 * unit, 20 * unit, 5 * unit, 17 * unit, 8 * unit, 14 * unit)
            close()
        }
        drawPath(body, inside)
        if (share > 0f) clipPath(body) {
            val level = 48f - 32f * share
            drawRect(fill, Offset(0f, level * unit), size)
            listOf(14f to 4f, 27f to 2f, 36f to 6f).forEach { (x, down) ->
                val centre = Offset(x * unit, (level + down) * unit)
                drawCircle(PesaDesignTokens.waveSun, 4 * unit, centre)
                drawCircle(PesaDesignTokens.waveCoinEdge, 4 * unit, centre, style = Stroke(unit))
            }
        }
        drawPath(body, glass, style = Stroke(2 * unit))
        drawRoundRect(glass, Offset(7 * unit, 5 * unit), Size(34 * unit, 9 * unit), CornerRadius(3 * unit))
    }
}

/** The last six salaries, oldest first. */
@Composable
private fun SalaryBars(amounts: List<Long>) {
    val largest = amounts.maxOrNull()?.takeIf { it > 0L }
    val now = MaterialTheme.colorScheme.primary
    val before = quiet()
    val heights = List(6 - amounts.size) { 0f } + amounts.map { if (largest == null) 0f else it.toFloat() / largest }
    Row(Modifier.width(110.dp).fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
        heights.forEachIndexed { index, share ->
            Spacer(Modifier.weight(1f).fillMaxHeight(share.coerceIn(0.18f, 1f))
                .background(if (index == 5 && amounts.isNotEmpty()) now else before, RoundedCornerShape(PesaDesignTokens.barRadius)))
        }
    }
}
