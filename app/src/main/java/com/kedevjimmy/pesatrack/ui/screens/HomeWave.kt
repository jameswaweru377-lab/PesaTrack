package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.CanonicalStoreLock
import com.kedevjimmy.pesatrack.data.local.DebtStore
import com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.rules.ExpectedPayWindow
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import com.kedevjimmy.pesatrack.domain.rules.SalaryStage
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

/** Spent since the month and the year began. Null is unknown. */
internal data class HomeSpent(val monthMinor: Long?, val yearMinor: Long?)

/** The same totals Activity gives for this month and this year. */
internal fun readHomeSpent(context: Context, nowMs: Long = System.currentTimeMillis()): HomeSpent {
    val store = TransactionStore.get(context)
    fun total(period: ActivityTickerPeriod) = activityTickerRange(period, nowMs, LedgerClock.zone).let { range ->
        activityTickerMoneyOut(store.activitySnapshotBetween(range.startEpochMs, range.endEpochMsExclusive, nowMs, LedgerClock.zone, performMaintenance = false).summary)
    }
    return HomeSpent(total(ActivityTickerPeriod.MONTH), total(ActivityTickerPeriod.YEAR))
}

internal fun homeDayName(startMs: Long, locale: Locale, pattern: String = "EEEE d MMM"): String =
    SimpleDateFormat(pattern, locale).apply { timeZone = LedgerClock.zone }.format(Date(startMs))

/** Every figure here comes from MoneyLeftPolicy; nothing is calculated for display. Null is unknown. */
internal data class HomeSafeHeroData(
    val moneyLeftMinor: Long?, val daysToPayday: Int?, val perDayMinor: Long?,
    val shortfallMinor: Long?, val partial: Boolean, val partialShort: Boolean,
    /** One confirmed day, or the usual days. */
    val payday: ExpectedPayWindow? = null, val stage: SalaryStage? = null,
    /** Set when money is counted by month. */
    val daysLeftInMonth: Int? = null
) {
    val short: Boolean get() = shortfallMinor != null || partialShort
    /** The salary may come any day now, so the days left are only a guess. */
    val anyDay: Boolean get() = stage == SalaryStage.DUE && daysLeftInMonth == null
    /** On payday the whole amount is for today, so it is not a daily amount. */
    val dailyMinor: Long? get() = perDayMinor?.takeIf { it > 0L && !short && !anyDay && (daysToPayday ?: daysLeftInMonth ?: 0) > 0 }
}

/** Whole days until the usual days begin, 0 once they have. Null for one confirmed day, which is counted down already, and when it is late. */
internal fun daysToUsualPayday(window: ExpectedPayWindow, stage: SalaryStage?, nowMs: Long): Int? =
    if (stage == SalaryStage.LATE || planDay(window.startEpochMs) == planDay(window.endEpochMs)) null
    else (planDay(window.startEpochMs) - planDay(nowMs)).toInt().coerceAtLeast(0)

internal const val HOME_MASK = "••••••"

internal enum class ManagerFace { HAPPY, WORRIED, EYES_CLOSED }

/** How the figures stand. It only picks the manager's face. */
internal enum class ManagerLine(val face: ManagerFace) {
    HIDDEN(ManagerFace.EYES_CLOSED),
    SHORT(ManagerFace.WORRIED),
    NO_BALANCE(ManagerFace.HAPPY),
    PAYDAY_TODAY(ManagerFace.HAPPY),
    DAY_UNKNOWN(ManagerFace.HAPPY),
    NOTHING_SPENT(ManagerFace.HAPPY),
    SPENT(ManagerFace.HAPPY),
    UNDER(ManagerFace.HAPPY),
    OVER(ManagerFace.WORRIED)
}

/** Today is held against the daily amount when there is a payday, and otherwise against a usual day this week. */
internal fun managerLine(data: HomeSafeHeroData, days: List<HomeDay>?, hidden: Boolean): ManagerLine {
    val today = days?.lastOrNull()?.spentMinor
    val limit = if (data.dailyMinor != null || data.daysToPayday != null && !data.anyDay || data.moneyLeftMinor == 0L) data.dailyMinor ?: 0L
        else days?.let { homeUsualDay(it.dropLast(1)) }
    return when {
        hidden -> ManagerLine.HIDDEN
        data.short -> ManagerLine.SHORT
        data.moneyLeftMinor == null -> ManagerLine.NO_BALANCE
        data.daysToPayday == 0 && !data.anyDay -> ManagerLine.PAYDAY_TODAY
        today == null -> ManagerLine.DAY_UNKNOWN
        today == 0L -> ManagerLine.NOTHING_SPENT
        limit == null -> ManagerLine.SPENT
        today <= limit -> ManagerLine.UNDER
        else -> ManagerLine.OVER
    }
}

/** Money left and what was spent over faint waves, then the [actions]. */
@Composable
internal fun HomeMoneyHero(
    data: HomeSafeHeroData, days: List<HomeDay>?, daysFailed: Boolean, spent: HomeSpent?, hidden: Boolean,
    onOpen: () -> Unit, hasSalary: Boolean = false, onSalary: () -> Unit = {},
    question: (@Composable () -> Unit)? = null, actions: @Composable () -> Unit = {}
) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val corner = PesaDesignTokens.heroRadius
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = corner, bottomEnd = corner))
        .waveHeader(ribbons = true, strength = 0.35f)) {
        HomeMoneyLeft(data, hidden, onOpen, hasSalary, onSalary)
        question?.let { Box(Modifier.padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 18.dp)) { it() } }
        if (days != null || daysFailed) SpentCards(days, spent, hidden)
    }
    Box(Modifier.padding(horizontal = PesaDesignTokens.screenHorizontalPadding)) { actions() }
}

/** What is left, per day, and anything that makes the figure less certain. Opens how it was worked out. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeMoneyLeft(data: HomeSafeHeroData, hidden: Boolean, onOpen: () -> Unit, hasSalary: Boolean, onSalary: () -> Unit) {
    val ink = PesaDesignTokens.waveOnHeader
    val type = MaterialTheme.typography
    val money = { minor: Long -> if (hidden) HOME_MASK else KesMoneyFormat.amount(minor) }
    Column(Modifier.fillMaxWidth()
        .clickable(role = Role.Button, onClickLabel = stringResource(R.string.home_how), onClick = onOpen)
        .padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 18.dp)) {
        Row(Modifier.heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.home_safe_title), color = PesaDesignTokens.waveOnHeaderMuted, style = type.titleSmall)
            if (data.partial || data.partialShort) NoteButton(stringResource(R.string.note_partial_title), listOf(stringResource(
                if (data.partialShort) R.string.money_left_partial_short else R.string.money_left_partial)), warning = true,
                modifier = Modifier.height(28.dp).wrapContentSize(unbounded = true))
            if (data.partial || data.partialShort) Text(stringResource(R.string.home_balance_doubt), color = PesaDesignTokens.waveOnHeaderMuted,
                style = type.bodySmall)
        }
        Text(data.moneyLeftMinor?.let(money) ?: stringResource(R.string.money_left_unknown), color = ink,
            style = type.headlineLarge, fontWeight = FontWeight.ExtraBold)
        if (data.shortfallMinor != null) Text(stringResource(R.string.money_left_short, money(data.shortfallMinor)),
            Modifier.padding(top = 6.dp), color = ink, style = type.bodyMedium, fontWeight = FontWeight.SemiBold)
        else if (!data.partialShort && (data.daysToPayday != null || data.daysLeftInMonth != null || data.stage == SalaryStage.LATE))
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HomePills(data, money)
            }
        // Without a confirmed payday there is no daily amount to give.
        else if (!data.partialShort) Box(Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)
            .clickable(role = Role.Button, onClick = onSalary), contentAlignment = Alignment.CenterStart) {
            HomePill(stringResource(if (hasSalary) R.string.home_confirm_payday else R.string.home_add_salary))
        }
    }
}

/** How much a day, and until when. Nothing a day is said once the salary could come any day, or is late. */
@Composable
private fun HomePills(data: HomeSafeHeroData, money: (Long) -> String) {
    val payday = data.payday
    val days = data.daysToPayday
    when {
        data.daysLeftInMonth != null -> {
            data.perDayMinor?.let { HomePill(stringResource(R.string.home_pill_per_day, money(it))) }
            HomePill(pluralStringResource(R.plurals.home_days_left_month, data.daysLeftInMonth, data.daysLeftInMonth))
        }
        data.stage == SalaryStage.LATE -> HomePill(stringResource(R.string.salary_late))
        data.stage == SalaryStage.DUE -> HomePill(stringResource(R.string.salary_any_day))
        payday != null && planDay(payday.startEpochMs) != planDay(payday.endEpochMs) -> {
            data.perDayMinor?.let { HomePill(stringResource(R.string.home_pill_about, money(it))) }
        }
        days == 0 -> HomePill(stringResource(R.string.money_left_payday_today))
        days != null -> {
            data.perDayMinor?.let { HomePill(stringResource(R.string.home_pill_per_day, money(it))) }
            HomePill(pluralStringResource(R.plurals.home_days_to_payday, days, days))
        }
    }
}

/** Asked from the first payday until a salary is recorded or the person says not yet. */
@Composable
internal fun HomeSalaryQuestion(onYes: () -> Unit, onNotYet: () -> Unit) =
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, PesaDesignTokens.waveOnHeader, PesaDesignTokens.waveHeader) {
        FlowRow(Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.salary_ask), Modifier.padding(end = 8.dp), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onYes, Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget), shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.buttonColors(PesaDesignTokens.waveHeader, PesaDesignTokens.waveOnHeader)) {
                    Text(stringResource(R.string.salary_yes), fontWeight = FontWeight.Bold)
                }
                TextButton(onNotYet, Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget),
                    colors = ButtonDefaults.textButtonColors(contentColor = PesaDesignTokens.waveHeader)) {
                    Text(stringResource(R.string.salary_not_yet), fontWeight = FontWeight.Bold)
                }
            }
        }
    }

@Composable
private fun HomePill(text: String) = Text(text,
    Modifier.background(PesaDesignTokens.waveHeaderBar, CircleShape).padding(horizontal = 12.dp, vertical = 5.dp),
    color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.labelMedium)

/** What went out today and this week, and since the month and the year began. [spent] is null until it has been read. */
@Composable
private fun SpentCards(days: List<HomeDay>?, spent: HomeSpent?, hidden: Boolean) {
    val unknown = stringResource(R.string.money_left_unknown)
    val shown = { minor: Long? -> if (minor == null) unknown else if (hidden) HOME_MASK else KesMoneyFormat.number(minor) }
    val later = { minor: Long? -> if (spent == null) "…" else shown(minor) }
    val space = Modifier.fillMaxWidth().padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 18.dp)
    val recent = @Composable { modifier: Modifier ->
        SpentCard(modifier, R.string.home_spent_today to shown(days?.lastOrNull()?.spentMinor), R.string.home_spent_week to shown(days?.let(::homeWeekSpent)))
    }
    val longer = @Composable { modifier: Modifier ->
        SpentCard(modifier, R.string.home_spent_month to later(spent?.monthMinor), R.string.home_spent_year to later(spent?.yearMinor))
    }
    if (planLargeText()) Column(space, Arrangement.spacedBy(10.dp)) { recent(Modifier.fillMaxWidth()); longer(Modifier.fillMaxWidth()) }
    else Row(space.height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) {
        recent(Modifier.weight(1f).fillMaxHeight()); longer(Modifier.weight(1f).fillMaxHeight())
    }
}

@Composable
private fun SpentCard(modifier: Modifier, first: Pair<Int, String>, second: Pair<Int, String>) =
    Column(modifier.background(PesaDesignTokens.thought, RoundedCornerShape(PesaDesignTokens.chipRadius))
        .semantics(mergeDescendants = true) {}.padding(horizontal = 12.dp, vertical = 10.dp)) {
        SpentLine(stringResource(first.first, first.second), first.second)
        HorizontalDivider(Modifier.padding(vertical = 6.dp), color = PesaDesignTokens.thoughtLine)
        SpentLine(stringResource(second.first, second.second), second.second)
    }

/** [line] with its [amount] written larger. */
@Composable
private fun SpentLine(line: String, amount: String) {
    val big = MaterialTheme.typography.titleMedium.toSpanStyle().copy(fontWeight = FontWeight.ExtraBold)
    Text(buildAnnotatedString {
        append(line)
        val at = line.indexOf(amount)
        if (at >= 0) addStyle(big, at, at + amount.length)
    }, color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.bodySmall)
}

/** Decoration: the figure beside him says the same. */
@Composable
internal fun Manager(face: ManagerFace, modifier: Modifier, width: Dp = 148.dp) =
    Box(modifier.size(width, width * (202f / 148f)).clearAndSetSemantics {}) {
        Image(painterResource(if (face == ManagerFace.WORRIED) R.drawable.home_manager_worried else R.drawable.home_manager), null, Modifier.fillMaxSize())
        if (face == ManagerFace.EYES_CLOSED) Image(painterResource(R.drawable.home_manager_eyes_closed), null, Modifier.fillMaxSize())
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
