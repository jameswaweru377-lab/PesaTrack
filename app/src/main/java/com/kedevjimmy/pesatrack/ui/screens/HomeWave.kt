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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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

internal enum class ManagerFace { HAPPY, WORRIED, EYES_CLOSED }

/** What the finance manager says. Fixed lines picked by the figures; he never praises a day when money is short. */
internal enum class ManagerLine(val words: Int, val face: ManagerFace) {
    HIDDEN(R.string.manager_hidden, ManagerFace.EYES_CLOSED),
    SHORT(R.string.manager_short, ManagerFace.WORRIED),
    NO_BALANCE(R.string.manager_balance, ManagerFace.HAPPY),
    PAYDAY_TODAY(R.string.manager_paid, ManagerFace.HAPPY),
    DAY_UNKNOWN(R.string.manager_unknown, ManagerFace.HAPPY),
    NOTHING_SPENT(R.string.manager_nothing, ManagerFace.HAPPY),
    SPENT(R.string.manager_spent, ManagerFace.HAPPY),
    UNDER(R.string.manager_under, ManagerFace.HAPPY),
    OVER(R.string.manager_over, ManagerFace.WORRIED)
}

private val UNDER_LINES = intArrayOf(R.string.manager_under, R.string.manager_under_2, R.string.manager_under_3)

/** One praise per Nairobi day, so it changes daily but not on every redraw. */
internal fun underLine(dayStartMs: Long): Int =
    UNDER_LINES[Math.floorMod(Math.floorDiv(dayStartMs + 3 * 3_600_000L, 86_400_000L), UNDER_LINES.size.toLong()).toInt()]

/** Today is held against the daily amount when there is a payday, and otherwise against a usual day this week. */
internal fun managerLine(data: HomeSafeHeroData, days: List<HomeDay>?, hidden: Boolean): ManagerLine {
    val today = days?.lastOrNull()?.spentMinor
    val limit = if (data.daysToPayday != null || data.moneyLeftMinor == 0L) data.dailyMinor ?: 0L
        else days?.let { homeUsualDay(it.dropLast(1)) }
    return when {
        hidden -> ManagerLine.HIDDEN
        data.short -> ManagerLine.SHORT
        data.moneyLeftMinor == null -> ManagerLine.NO_BALANCE
        data.daysToPayday == 0 -> ManagerLine.PAYDAY_TODAY
        today == null -> ManagerLine.DAY_UNKNOWN
        today == 0L -> ManagerLine.NOTHING_SPENT
        limit == null -> ManagerLine.SPENT
        today <= limit -> ManagerLine.UNDER
        else -> ManagerLine.OVER
    }
}

/** Money left and the manager's line over the waves, then the last seven days on their own card. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeMoneyHero(
    data: HomeSafeHeroData, days: List<HomeDay>?, daysFailed: Boolean, hidden: Boolean,
    onOpen: () -> Unit, onDay: (HomeDay) -> Unit
) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val corner = PesaDesignTokens.heroRadius
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = corner, bottomEnd = corner))
        .waveHeader(ribbons = true).padding(bottom = 16.dp)) {
        HomeMoneyLeft(data, hidden, onOpen)
        val line = managerLine(data, days, hidden)
        Row(Modifier.fillMaxWidth().padding(horizontal = PesaDesignTokens.screenHorizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ManagerHead(line.face)
            // While the days are still being read he only says what does not depend on today.
            if (line == ManagerLine.DAY_UNKNOWN && days == null && !daysFailed) Spacer(Modifier.weight(1f))
            else ManagerBubble(line, days?.lastOrNull()?.spentMinor, days?.lastOrNull()?.startMs ?: 0L, Modifier.weight(1f))
        }
    }
    HomeWeekCard(days, daysFailed, hidden, onDay)
}

/** What is left, per day, and anything that makes the figure less certain. Opens how it was worked out. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeMoneyLeft(data: HomeSafeHeroData, hidden: Boolean, onOpen: () -> Unit) {
    val ink = PesaDesignTokens.waveOnHeader
    val type = MaterialTheme.typography
    val money = { minor: Long -> if (hidden) HOME_MASK else KesMoneyFormat.amount(minor) }
    Column(Modifier.fillMaxWidth()
        .clickable(role = Role.Button, onClickLabel = stringResource(R.string.home_how), onClick = onOpen)
        .padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(top = 12.dp, bottom = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.home_safe_title), color = PesaDesignTokens.waveOnHeaderMuted, style = type.titleSmall)
            if (data.partial || data.partialShort) NoteButton(stringResource(R.string.note_partial_title), listOf(stringResource(
                if (data.partialShort) R.string.money_left_partial_short else R.string.money_left_partial)), warning = true)
        }
        Text(data.moneyLeftMinor?.let(money) ?: stringResource(R.string.money_left_unknown), color = ink,
            style = type.headlineLarge, fontWeight = FontWeight.ExtraBold)
        if (data.shortfallMinor != null) Text(stringResource(R.string.money_left_short, money(data.shortfallMinor)),
            Modifier.padding(top = 6.dp), color = ink, style = type.bodyMedium, fontWeight = FontWeight.SemiBold)
        else if (!data.partialShort && data.daysToPayday != null) FlowRow(Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (data.daysToPayday == 0) HomePill(stringResource(R.string.money_left_payday_today))
            else {
                data.perDayMinor?.let { HomePill(stringResource(R.string.home_pill_per_day, money(it))) }
                HomePill(pluralStringResource(R.plurals.home_days_to_payday, data.daysToPayday, data.daysToPayday))
            }
        }
    }
}

@Composable
private fun HomePill(text: String) = Text(text,
    Modifier.background(PesaDesignTokens.waveHeaderBar, CircleShape).padding(horizontal = 12.dp, vertical = 5.dp),
    color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.labelMedium)

/** The manager's head and shoulders, cut from his full drawing. */
@Composable
private fun ManagerHead(face: ManagerFace) =
    Box(Modifier.size(64.dp).clip(CircleShape).background(PesaDesignTokens.waveHeaderBar).clearAndSetSemantics {}) {
        Manager(face, Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).offset((-25).dp, (-1).dp), 96.dp)
    }

@Composable
private fun ManagerBubble(line: ManagerLine, todayMinor: Long?, dayStartMs: Long, modifier: Modifier) {
    val words = if (line == ManagerLine.UNDER) underLine(dayStartMs) else line.words
    val round = PesaDesignTokens.innerRadius
    Box(modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)
        .background(PesaDesignTokens.receiptPaper, RoundedCornerShape(4.dp, round, round, round))
        .padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
        // The line without a number ignores the extra argument.
        Text(stringResource(words, todayMinor?.let(KesMoneyFormat::number).orEmpty()), color = PesaDesignTokens.receiptInk,
            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
    }
}

/** The week's total and its bars together. */
@Composable
private fun HomeWeekCard(days: List<HomeDay>?, failed: Boolean, hidden: Boolean, onDay: (HomeDay) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val week = days?.let(::homeWeekSpent)
    Surface(Modifier.fillMaxWidth().padding(horizontal = PesaDesignTokens.screenHorizontalPadding),
        shape = RoundedCornerShape(PesaDesignTokens.cardRadius), color = scheme.surfaceVariant) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.home_week_spent), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                NoteButton(stringResource(R.string.note_bars_title), listOf(stringResource(
                    if (hidden) R.string.home_bars_hidden else R.string.home_bars_compare)), warning = false,
                    tint = scheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text(when {
                    days == null && !failed -> ""
                    week == null -> stringResource(R.string.money_left_unknown)
                    hidden -> HOME_MASK
                    else -> KesMoneyFormat.amount(week)
                }, color = scheme.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            }
            if (days != null) HomeBars(days, hidden, onDay)
            else if (!failed) Spacer(Modifier.height(96.dp))
            if (failed) Text(stringResource(R.string.home_days_unavailable), Modifier.padding(horizontal = 14.dp),
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Decoration: everything he says is written in the bubble. */
@Composable
internal fun Manager(face: ManagerFace, modifier: Modifier, width: Dp = 148.dp) =
    Box(modifier.size(width, width * (202f / 148f)).clearAndSetSemantics {}) {
        Image(painterResource(if (face == ManagerFace.WORRIED) R.drawable.home_manager_worried else R.drawable.home_manager), null, Modifier.fillMaxSize())
        if (face == ManagerFace.EYES_CLOSED) Image(painterResource(R.drawable.home_manager_eyes_closed), null, Modifier.fillMaxSize())
    }

/** Tap a bar for that day's payments. Only today's amount is written; large text makes the row slide. */
@Composable
private fun HomeBars(days: List<HomeDay>, hidden: Boolean, onDay: (HomeDay) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    val style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
    val last = days.last().spentMinor
    val amount = if (last == null) "?" else if (hidden) "•••" else KesMoneyFormat.number(last)
    val measurer = rememberTextMeasurer()
    val widest = with(LocalDensity.current) { measurer.measure(amount, style).size.width.toDp() } + 6.dp
    val today = stringResource(R.string.home_today)
    val peak = days.maxOf { it.spentMinor ?: 0L }.coerceAtLeast(1L)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        val slot = maxOf(maxWidth / days.size, widest, PesaDesignTokens.minimumTouchTarget)
        // A start past the end is pulled back to the end, so today is on screen first.
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(Int.MAX_VALUE)), verticalAlignment = Alignment.Bottom) {
            days.forEachIndexed { index, day ->
                val isToday = index == days.lastIndex
                val name = homeDayName(day.startMs, locale)
                val description = when {
                    day.spentMinor == null -> stringResource(R.string.home_day_unknown_desc, name)
                    hidden -> stringResource(R.string.home_day_hidden_desc, name)
                    else -> stringResource(R.string.home_day_desc, name, KesMoneyFormat.amount(day.spentMinor))
                }
                val share = if (hidden) 0.5f else ((day.spentMinor ?: 0L).toDouble() / peak).toFloat().coerceIn(0f, 1f)
                val color = if (isToday) scheme.primary else scheme.primary.copy(alpha = 0.55f)
                Column(Modifier.width(slot).clickable(role = Role.Button) { onDay(day) }
                    .clearAndSetSemantics { contentDescription = description },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    val written = if (isToday) amount else if (day.spentMinor == null) "?" else ""
                    Text(written, maxLines = 1, color = scheme.onSurface, style = style)
                    Canvas(Modifier.width(28.dp).padding(top = 4.dp).height(52.dp)) {
                        val height = (size.height * share).coerceAtLeast(4.dp.toPx())
                        drawRoundRect(color, Offset(0f, size.height - height), Size(size.width, height),
                            CornerRadius(PesaDesignTokens.barRadius.toPx()))
                    }
                    Text(if (isToday) today else homeDayName(day.startMs, locale, "EEE"), maxLines = 1,
                        color = if (isToday) scheme.primary else scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium)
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
