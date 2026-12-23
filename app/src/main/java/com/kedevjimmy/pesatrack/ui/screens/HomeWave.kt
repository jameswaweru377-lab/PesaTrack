package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.CanonicalStoreLock
import com.kedevjimmy.pesatrack.data.local.DebtStore
import com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.WaveSheetEdge
import com.kedevjimmy.pesatrack.ui.theme.waveHeader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Reads its own seven days, so the first days of a month still show the end of the last one. */
internal fun readHomeDays(context: Context, nowMs: Long = System.currentTimeMillis()): List<HomeDay> {
    val starts = homeDayStarts(nowMs)
    return synchronized(CanonicalStoreLock.monitor) {
        val store = TransactionStore.get(context)
        val debts = DebtStore.get(context)
        val shares = PersonalReceivableStore(context).linkedShares()
        val rows = store.activitySnapshotBetween(
            starts.first(), starts.last(), nowMs, LedgerClock.zone, performMaintenance = false
        ).trustedTransactions
        homeDays(rows, starts, store::trustedRefundOriginal, { shares[it]?.lentMinor ?: 0L }, debts::sumFeesBetween)
    }
}

internal fun homeDayName(startMs: Long, locale: Locale, pattern: String = "EEEE d MMM"): String =
    SimpleDateFormat(pattern, locale).apply { timeZone = LedgerClock.zone }.format(Date(startMs))

/** Every figure here comes from MoneyLeftPolicy; nothing is calculated for display. Null is unknown. */
internal data class HomeSafeHeroData(
    val moneyLeftMinor: Long?, val daysToPayday: Int?, val perDayMinor: Long?,
    val shortfallMinor: Long?, val partial: Boolean, val partialShort: Boolean
) {
    val short: Boolean get() = shortfallMinor != null || partialShort
    /** On payday the whole amount is for today, so it is not a daily amount. */
    val dailyMinor: Long? get() = perDayMinor?.takeIf { it > 0L && !short && (daysToPayday ?: 0) > 0 }
}

internal const val HOME_MASK = "••••••"

internal enum class ShoshoFace { HAPPY, CALM, WORRIED, EYES_CLOSED }

/** What Shosho says. Fixed lines picked by the figures; she never praises a day when money is short. */
internal enum class ShoshoLine(val swahili: Int, val english: Int, val face: ShoshoFace) {
    HIDDEN(R.string.shosho_hidden, R.string.shosho_hidden_meaning, ShoshoFace.EYES_CLOSED),
    SHORT(R.string.shosho_short, R.string.shosho_short_meaning, ShoshoFace.WORRIED),
    NO_BALANCE(R.string.shosho_balance, R.string.shosho_balance_meaning, ShoshoFace.CALM),
    ASK_PAYDAY(R.string.shosho_payday, R.string.shosho_payday_meaning, ShoshoFace.CALM),
    PAYDAY_TODAY(R.string.shosho_paid, R.string.shosho_paid_meaning, ShoshoFace.HAPPY),
    DAY_UNKNOWN(R.string.shosho_unknown, R.string.shosho_unknown_meaning, ShoshoFace.CALM),
    NOTHING_SPENT(R.string.shosho_nothing, R.string.shosho_nothing_meaning, ShoshoFace.HAPPY),
    UNDER(R.string.shosho_under, R.string.shosho_under_meaning, ShoshoFace.HAPPY),
    OVER(R.string.shosho_over, R.string.shosho_over_meaning, ShoshoFace.CALM)
}

internal fun shoshoLine(data: HomeSafeHeroData, todayMinor: Long?, hidden: Boolean): ShoshoLine {
    val daily = data.dailyMinor
    return when {
        hidden -> ShoshoLine.HIDDEN
        data.short -> ShoshoLine.SHORT
        data.moneyLeftMinor == null -> ShoshoLine.NO_BALANCE
        data.daysToPayday == null -> ShoshoLine.ASK_PAYDAY
        data.daysToPayday == 0 -> ShoshoLine.PAYDAY_TODAY
        todayMinor == null -> ShoshoLine.DAY_UNKNOWN
        todayMinor == 0L -> ShoshoLine.NOTHING_SPENT
        daily != null && todayMinor <= daily -> ShoshoLine.UNDER
        else -> ShoshoLine.OVER
    }
}

/** Money left, Shosho, and one jar for each of the last seven days. */
@Composable
internal fun HomeMoneyHero(
    data: HomeSafeHeroData, days: List<HomeDay>?, daysFailed: Boolean, hidden: Boolean,
    onOpen: () -> Unit, onPayday: () -> Unit, onDay: (HomeDay) -> Unit
) = Box(Modifier.fillMaxWidth().waveHeader()) {
    // The ribbons stay beside the money, clear of the jars.
    Box(Modifier.fillMaxWidth().height(PesaDesignTokens.homeRibbonHeight).waveHeader(ribbons = true))
    Column(Modifier.fillMaxWidth()) {
        HomeMoneyLeft(data, hidden, onOpen)
        val large = LocalDensity.current.fontScale > 1.35f
        val today = days?.lastOrNull()?.spentMinor
        val line = shoshoLine(data, today, hidden)
        val bubble = @Composable {
            // While the days are still being read she only says what does not depend on today.
            if (line == ShoshoLine.DAY_UNKNOWN && days == null && !daysFailed) Spacer(Modifier.height(88.dp))
            else ShoshoBubble(line, today, onPayday)
        }
        Column(Modifier.fillMaxWidth().padding(start = PesaDesignTokens.screenHorizontalPadding, end = 8.dp)) {
            if (large) bubble()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    if (!large) bubble()
                    HomeWeekTotal(days, daysFailed, hidden)
                }
                // She stands behind the jars, so they cover the foot of her stool.
                Shosho(line.face, Modifier.offset(y = 26.dp))
            }
        }
        if (days != null) HomeJars(days, data.dailyMinor, hidden, onDay)
        else if (!daysFailed) Spacer(Modifier.height(150.dp))
        Text(when {
            daysFailed -> stringResource(R.string.home_days_unavailable)
            hidden -> stringResource(R.string.home_jars_hidden)
            data.dailyMinor != null -> stringResource(R.string.home_jars_line, KesMoneyFormat.number(data.dailyMinor!!))
            else -> stringResource(R.string.home_jars_compare)
        }, Modifier.padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(top = 10.dp, bottom = 18.dp),
            color = PesaDesignTokens.waveOnHeaderMuted, style = MaterialTheme.typography.bodySmall)
        WaveSheetEdge()
    }
}

/** What is left, per day, and anything that makes the figure less certain. Opens how it was worked out. */
@Composable
private fun HomeMoneyLeft(data: HomeSafeHeroData, hidden: Boolean, onOpen: () -> Unit) {
    val ink = PesaDesignTokens.waveOnHeader
    val type = MaterialTheme.typography
    val money = { minor: Long -> if (hidden) HOME_MASK else KesMoneyFormat.amount(minor) }
    // Small text stops before the brightest part of the ribbons.
    val beside = Modifier.fillMaxWidth(if (LocalDensity.current.fontScale > 1.35f) 1f else 0.8f)
    Column(Modifier.fillMaxWidth()
        .clickable(role = Role.Button, onClickLabel = stringResource(R.string.home_how), onClick = onOpen)
        .padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(top = 14.dp, bottom = 12.dp)) {
        Text(stringResource(R.string.home_safe_title), color = PesaDesignTokens.waveOnHeaderMuted, style = type.titleSmall)
        Text(data.moneyLeftMinor?.let(money) ?: stringResource(R.string.money_left_unknown), color = ink, style = type.displayLarge)
        listOfNotNull(
            when {
                data.shortfallMinor != null -> stringResource(R.string.money_left_short, money(data.shortfallMinor))
                data.partialShort -> stringResource(R.string.money_left_partial_short)
                data.daysToPayday == null -> stringResource(R.string.home_ask_payday)
                data.daysToPayday == 0 -> stringResource(R.string.money_left_payday_today)
                data.perDayMinor == null -> null
                data.daysToPayday == 1 -> stringResource(R.string.home_per_day, money(data.perDayMinor), stringResource(R.string.home_safe_one_day))
                else -> stringResource(R.string.home_per_day_until, money(data.perDayMinor))
            },
            if (data.partial && !data.partialShort) stringResource(R.string.money_left_partial) else null
        ).forEach { Text(it, beside.padding(top = 4.dp), color = ink, style = type.bodyMedium, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun ShoshoBubble(line: ShoshoLine, todayMinor: Long?, onPayday: () -> Unit) {
    val paper = PesaDesignTokens.receiptPaper
    val large = LocalDensity.current.fontScale > 1.35f
    val today = todayMinor?.let(KesMoneyFormat::number).orEmpty()
    val tap = if (line != ShoshoLine.ASK_PAYDAY) Modifier else Modifier.clickable(role = Role.Button, onClick = onPayday)
    Column(Modifier.fillMaxWidth().padding(end = if (large) 8.dp else 22.dp).heightIn(min = PesaDesignTokens.minimumTouchTarget)
        .drawBehind {
            drawRoundRect(paper, cornerRadius = CornerRadius(PesaDesignTokens.heroRadius.toPx() * .75f))
            if (!large) drawPath(Path().apply {
                moveTo(size.width - 10.dp.toPx(), size.height - 38.dp.toPx())
                lineTo(size.width + 20.dp.toPx(), size.height - 24.dp.toPx())
                lineTo(size.width - 10.dp.toPx(), size.height - 16.dp.toPx())
                close()
            }, paper)
        }.then(tap).padding(horizontal = 16.dp, vertical = 12.dp).semantics(mergeDescendants = true) {}) {
        // The line without a number ignores the extra argument.
        Text(stringResource(line.swahili, today), color = PesaDesignTokens.receiptInk,
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Text(stringResource(line.english, today), Modifier.padding(top = 2.dp), color = PesaDesignTokens.receiptMuted,
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun HomeWeekTotal(days: List<HomeDay>?, failed: Boolean, hidden: Boolean) {
    val week = days?.let(::homeWeekSpent)
    Column(Modifier.padding(top = 12.dp, bottom = 18.dp).semantics(mergeDescendants = true) {}) {
        Text(when {
            days == null && !failed -> ""
            week == null -> stringResource(R.string.money_left_unknown)
            hidden -> HOME_MASK
            else -> KesMoneyFormat.amount(week)
        }, color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
        Text(stringResource(R.string.home_week_spent), color = PesaDesignTokens.waveOnHeaderMuted, style = MaterialTheme.typography.bodySmall)
    }
}

/** Decoration: everything she says is written in the bubble. Her face is drawn on a 104 by 148 board. */
@Composable
internal fun Shosho(face: ShoshoFace, modifier: Modifier, width: Dp = 104.dp) =
    Box(modifier.size(width, width * (148f / 104f)).clearAndSetSemantics {}) {
        Image(painterResource(R.drawable.home_shosho), null, Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) {
            val unit = size.width / 104f
            fun line(data: String, width: Float, color: androidx.compose.ui.graphics.Color) = scale(unit, unit, Offset.Zero) {
                drawPath(PathParser().parsePathString(data).toPath(), color, style = Stroke(width, cap = StrokeCap.Round))
            }
            val eye = PesaDesignTokens.receiptInk
            if (face == ShoshoFace.EYES_CLOSED) line("M39,37q4,4 8,0M57,37q4,4 8,0", 2.2f, eye)
            else listOf(43f, 61f).forEach { drawCircle(eye, 2.2f * unit, Offset(it * unit, 37 * unit)) }
            line(when (face) {
                ShoshoFace.WORRIED -> "M45,51q7,-6 14,0"
                ShoshoFace.CALM -> "M46,49h12"
                else -> "M44,48q8,7 16,0"
            }, 2.4f, PesaDesignTokens.waveOnHeader)
        }
    }

/** One jerrican on a 48 by 66 board, and the water that runs over it. */
private const val CAN = "M5,14q0,-5 5,-5h9l3,-6h10q4,0 4,4v5q5,1 5,6v43q0,5 -5,5H10q-5,0 -5,-5z"
private const val SPILL = "M1,62q-5,-24 6,-52M45,62q5,-24 -5,-50"
private const val CAN_WIDTH = 48f
private const val CAN_BASE = 62f
private const val CAN_HOLDS = 48f

/** Tap a jar for that day's payments. The jars share the width; long amounts or large text make the row slide. */
@Composable
private fun HomeJars(days: List<HomeDay>, dailyMinor: Long?, hidden: Boolean, onDay: (HomeDay) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val jars = remember(days, dailyMinor, hidden) { homeJars(days.map { it.spentMinor }, dailyMinor, hidden) }
    val style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
    val amounts = days.map { day -> if (day.spentMinor == null) "?" else if (hidden) "•••" else KesMoneyFormat.number(day.spentMinor) }
    val measurer = rememberTextMeasurer()
    val widest = with(LocalDensity.current) { amounts.maxOf { measurer.measure(it, style).size.width }.toDp() } + 6.dp
    val today = stringResource(R.string.home_today)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val slot = maxOf(maxWidth / days.size, widest, PesaDesignTokens.minimumTouchTarget)
        // A start past the end is pulled back to the end, so today is on screen first.
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(Int.MAX_VALUE)).drawWithContent {
            val base = 66.dp.toPx()
            drawRect(PesaDesignTokens.streetGround, Offset(0f, base), Size(size.width, size.height - base))
            drawRect(PesaDesignTokens.streetKerb, Offset(0f, base - 1.dp.toPx()), Size(size.width, 4.dp.toPx()))
            drawContent()
            if (dailyMinor != null && !hidden) {
                val line = (CAN_BASE - CAN_HOLDS / 2).dp.toPx()
                drawLine(PesaDesignTokens.waveOnHeader, Offset(6.dp.toPx(), line), Offset(size.width - 6.dp.toPx(), line), 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx())))
            }
        }) {
            days.forEachIndexed { index, day ->
                val isToday = index == days.lastIndex
                val name = homeDayName(day.startMs, locale)
                val description = when {
                    day.spentMinor == null -> stringResource(R.string.home_day_unknown_desc, name)
                    hidden -> stringResource(R.string.home_day_hidden_desc, name)
                    else -> stringResource(R.string.home_day_desc, name, KesMoneyFormat.amount(day.spentMinor))
                }
                Column(Modifier.width(slot).clickable(role = Role.Button) { onDay(day) }
                    .clearAndSetSemantics { contentDescription = description }.padding(bottom = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Box {
                        if (index == HEN_ON) Image(painterResource(R.drawable.home_hen), null,
                            Modifier.align(Alignment.TopCenter).offset(x = (-6).dp, y = (-27).dp).size(34.dp, 35.dp))
                        Jerrican(jars[index], isToday)
                    }
                    Text(amounts[index], Modifier.padding(top = 8.dp), color = PesaDesignTokens.waveOnHeader, maxLines = 1, style = style)
                    Text(if (isToday) today else homeDayName(day.startMs, locale, "EEE"), maxLines = 1,
                        color = if (isToday) PesaDesignTokens.waveSun else PesaDesignTokens.waveOnHeaderMuted,
                        style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

private const val HEN_ON = 4

@Composable
private fun Jerrican(jar: HomeJar, today: Boolean) {
    val can = remember { PathParser().parsePathString(CAN).toPath() }
    val spill = remember { PathParser().parsePathString(SPILL).toPath() }
    Canvas(Modifier.size(48.dp, 66.dp)) {
        scale(size.width / CAN_WIDTH, size.width / CAN_WIDTH, Offset.Zero) {
            drawPath(can, PesaDesignTokens.waveSun)
            // A day with spending always shows a little water.
            val water = if (jar.fill > 0f) (CAN_HOLDS * jar.fill).coerceAtLeast(3f) else 0f
            if (water > 0f) clipPath(can) {
                drawRect(if (today) PesaDesignTokens.towerLight else PesaDesignTokens.homeWater,
                    Offset(0f, CAN_BASE - water), Size(CAN_WIDTH, water + 4f))
            }
            drawPath(can, if (today) PesaDesignTokens.waveOnHeader else PesaDesignTokens.waveCoinEdge, style = Stroke(if (today) 3f else 2f))
            drawLine(PesaDesignTokens.waveCoinEdge, Offset(12f, 16f), Offset(22f, 16f), 3f, StrokeCap.Round)
            if (jar.spills) {
                drawPath(spill, PesaDesignTokens.homeSplash, style = Stroke(4f, cap = StrokeCap.Round))
                listOf(Triple(10f, -5f, 3f), Triple(22f, -9f, 3.5f), Triple(40f, -6f, 2.5f)).forEach { (x, y, radius) ->
                    drawCircle(PesaDesignTokens.homeSplash, radius, Offset(x, y))
                }
            }
        }
    }
}

/** A Swahili saying with its meaning under it. One per page, never beside a warning. */
@Composable
internal fun SwahiliSaying(saying: Int, meaning: Int, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.padding(PesaDesignTokens.cardContentPadding)) {
            Text(stringResource(saying), color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(meaning), Modifier.padding(top = 2.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Lets one list item reach both screen edges past the list's [side] padding. */
internal fun Modifier.edgeToEdge(side: Dp): Modifier = layout { measurable, constraints ->
    val extra = side.roundToPx()
    val width = constraints.maxWidth + 2 * extra
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}
