package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens
import java.text.SimpleDateFormat
import java.util.Date

/** Greeting row from the approved v2 Home: initial avatar, date, "Habari, name", bell. */
@Composable
internal fun HomeGreetingHeader(
    name: String, unread: Int, onProfile: () -> Unit, onNotifications: () -> Unit
) {
    val p = homeColors()
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(locale) { SimpleDateFormat("EEE d MMM", locale).format(Date()) }
    val profile = stringResource(R.string.nav_profile)
    val mask = balanceMaskState()
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Image(painterResource(R.drawable.ic_pesatrack_home_mark), contentDescription = null,
            modifier = Modifier.size(25.dp))
        Column(Modifier.weight(1f)) {
            Text(date, color = p.muted, style = MaterialTheme.typography.labelLarge)
            Text(if (name.isBlank()) stringResource(R.string.home_greeting_plain)
                else stringResource(R.string.home_greeting, name.trim()),
                color = p.ink, style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = { mask.value = !mask.value }, modifier = Modifier.size(PesaDesignTokens.minimumTouchTarget)) {
            Icon(if (mask.value) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                stringResource(if (mask.value) R.string.hero_show_balances else R.string.hero_hide_balances))
        }
        Box(Modifier.size(PesaDesignTokens.minimumTouchTarget).clip(CircleShape)
            .clickable(onClickLabel = profile, role = Role.Button, onClick = onProfile)
            .semantics { contentDescription = profile },
            contentAlignment = Alignment.Center) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(PremiumVisualTokens.leaf),
                contentAlignment = Alignment.Center) {
                Text(name.trim().take(1).uppercase().ifEmpty { "P" },
                    color = PremiumVisualTokens.darkCanvas, fontWeight = FontWeight.ExtraBold,
                    style = MaterialTheme.typography.titleMedium)
            }
        }
        val bell = if (unread > 0) "Notifications, $unread unread" else "Notifications"
        Surface(Modifier.size(PesaDesignTokens.minimumTouchTarget)
            .clickable(onClickLabel = bell, role = Role.Button, onClick = onNotifications),
            shape = CircleShape, color = p.cream, border = BorderStroke(1.dp, p.outline)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.NotificationsNone, bell, Modifier.size(24.dp), tint = p.ink)
                if (unread > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 9.dp, end = 11.dp)
                    .size(9.dp).background(PremiumVisualTokens.leaf, CircleShape))
            }
        }
    }
}

/** Every figure here already exists in the pay-cycle snapshot; nothing is calculated for display. */
internal data class HomeSafeHeroData(
    val safeToSpend: String, val daysToPayday: Int, val perDay: String?, val billsAhead: String
)

/** v2 "Safe to spend" hero: amount, days-to-payday track and two small stat cards. */
@Composable
internal fun HomeSafeHero(
    data: HomeSafeHeroData, hidden: Boolean, onToggle: () -> Unit, onOpen: () -> Unit
) {
    val dark = MaterialTheme.colorScheme.background == PremiumVisualTokens.darkCanvas
    val heroBg = if (dark) PesaDesignTokens.emeraldHeroDark else PesaDesignTokens.emeraldHero
    val heroInk = if (dark) androidx.compose.ui.graphics.Color.White else PesaDesignTokens.emeraldHeroInk
    val mute = heroInk
    val heroChip = heroInk.copy(alpha = 0.11f)
    val mask = "••••••"
    Surface(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen),
        shape = RoundedCornerShape(PesaDesignTokens.heroRadius),
        color = heroBg, contentColor = heroInk) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.home_safe_title), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Surface(shape = RoundedCornerShape(PesaDesignTokens.chipRadius), color = heroChip) {
                    Text(if (data.daysToPayday == 1) stringResource(R.string.home_safe_one_day)
                        else stringResource(R.string.home_safe_days, data.daysToPayday),
                        Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
                }
                IconButton(onClick = onToggle) {
                    Icon(if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        stringResource(if (hidden) R.string.hero_show_balances else R.string.hero_hide_balances))
                }
            }
            Text(if (hidden) mask else data.safeToSpend, color = heroInk, maxLines = 1,
                style = MaterialTheme.typography.displayMedium)
            val segments = data.daysToPayday.coerceIn(1, 14)
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(segments) { i ->
                    Box(Modifier.weight(1f).height(8.dp).clip(CircleShape)
                        .background(if (i == 0) heroInk else heroChip))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.home_safe_today), color = mute,
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.home_safe_payday), color = mute,
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeroStat(Modifier.weight(1f), stringResource(R.string.home_safe_per_day),
                    if (hidden) mask else data.perDay ?: "—", heroChip, mute)
                HeroStat(Modifier.weight(1f), stringResource(R.string.home_safe_bills),
                    if (hidden) mask else data.billsAhead, heroChip, mute)
            }
        }
    }
}

@Composable
private fun HeroStat(modifier: Modifier, label: String, value: String,
    container: androidx.compose.ui.graphics.Color, mute: androidx.compose.ui.graphics.Color) {
    Column(modifier.clip(RoundedCornerShape(PesaDesignTokens.innerRadius)).background(container)
        .padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(label, color = mute, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        Text(value, maxLines = 1, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
    }
}

private data class HomeAction(val label: String, val icon: ImageVector, val badge: Int, val onClick: () -> Unit)

/** Four 64dp action tiles; Review carries the count of items waiting. */
@Composable
internal fun HomeQuickActions(
    pendingReview: Int?, onAdd: () -> Unit, onReview: () -> Unit,
    onBudgets: () -> Unit, onInsights: () -> Unit
) {
    val p = homeColors()
    val actions = listOf(
        HomeAction(stringResource(R.string.home_action_add), Icons.Outlined.Add, 0, onAdd),
        HomeAction(stringResource(R.string.home_action_review), Icons.Outlined.FactCheck, pendingReview ?: 0, onReview),
        HomeAction(stringResource(R.string.home_action_budgets), Icons.Outlined.PieChart, 0, onBudgets),
        HomeAction(stringResource(R.string.home_action_insights), Icons.Outlined.Assessment, 0, onInsights)
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        actions.forEach { a ->
            Column(Modifier.width(72.dp).clickable(role = Role.Button, onClick = a.onClick),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    Surface(Modifier.size(64.dp), shape = RoundedCornerShape(PesaDesignTokens.cardRadius), color = p.cream,
                        border = BorderStroke(1.dp, p.outline)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(a.icon, null, Modifier.size(26.dp), tint = p.ink)
                        }
                    }
                    if (a.badge > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp)
                        .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                        .background(PremiumVisualTokens.leaf, CircleShape),
                        contentAlignment = Alignment.Center) {
                        Text(if (a.badge > 9) "9+" else a.badge.toString(),
                            color = PremiumVisualTokens.darkCanvas, fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold)
                    }
                }
                Text(a.label, color = p.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

/** This-week bars above the next two things due so each card can use the full width. */
@Composable
internal fun HomeWeekAndUpcoming(
    weekValues: List<Long>, weekDayStarts: List<Long>, hidden: Boolean, format: (Long) -> String,
    upcoming: List<ReferenceUpcomingEntry>, onPlan: () -> Unit, onBills: () -> Unit, onSalary: () -> Unit
) {
    val p = homeColors()
    val showWeek = weekValues.any { it > 0L }
    val locale = LocalConfiguration.current.locales[0]
    val labels = remember(weekDayStarts, locale) {
        val day = SimpleDateFormat("EEEEE", locale)
        weekDayStarts.dropLast(1).map { day.format(Date(it)) }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (showWeek) Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(PesaDesignTokens.cardRadius),
            color = p.cream, border = BorderStroke(1.dp, p.outline)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.home_week_title), color = p.muted,
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text(if (hidden) "••••••" else format(weekValues.sum()), color = p.ink, maxLines = 1,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                WeekBars(weekValues, labels, weekValues.lastIndex,
                    stringResource(if (hidden) R.string.home_week_hidden_desc else R.string.home_week_desc),
                    hidden)
            }
        }
        Surface(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onPlan),
            shape = RoundedCornerShape(PesaDesignTokens.cardRadius), color = p.cream, border = BorderStroke(1.dp, p.outline)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.home_upcoming_title), color = p.muted,
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                if (upcoming.isEmpty()) Text(stringResource(R.string.home_upcoming_empty), color = p.muted,
                    style = MaterialTheme.typography.bodySmall)
                upcoming.take(2).forEach { item ->
                    val tile = categoryIconVisual(item.title)
                    Column(Modifier.clickable(onClick = if (item.isSalary) onSalary else onBills),
                        verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(36.dp).clip(RoundedCornerShape(PesaDesignTokens.iconRadius)).background(tile.container),
                                contentAlignment = Alignment.Center) {
                                Icon(tile.icon, null, Modifier.size(20.dp), tint = PremiumVisualTokens.darkCanvas)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(item.title, color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(item.whenText, color = p.muted, maxLines = 1,
                                    style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        Text(if (hidden) "••••" else item.amount, Modifier.padding(start = 46.dp), color = p.ink,
                            maxLines = 1, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun HomeMonthLedgerTiles(income: String?, outflow: String?, hidden: Boolean) {
    if (hidden) {
        Text(stringResource(R.string.phase2_amounts_hidden))
        return
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
        listOf(R.string.phase2_income to income, R.string.phase2_outflow to outflow).forEach { (label, value) ->
            Surface(Modifier.weight(1f), shape = RoundedCornerShape(PesaDesignTokens.cardRadius),
                color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(Modifier.padding(PesaDesignTokens.cardContentPadding)) {
                    Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
                    Text(value ?: stringResource(R.string.home_unavailable),
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun HomeCategoryDonut(categories: List<Pair<String, Long>>, hidden: Boolean) {
    if (hidden || categories.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val hues = listOf(scheme.primary, scheme.secondary, scheme.tertiary, scheme.outline)
    val total = categories.sumOf { it.second.toDouble() }
    if (total <= 0.0) return
    val heading = stringResource(R.string.phase2_month_categories)
    Surface(shape = RoundedCornerShape(PesaDesignTokens.cardRadius), color = scheme.surfaceVariant) {
        Column(Modifier.fillMaxWidth().padding(PesaDesignTokens.cardContentPadding),
            verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
            Text(heading, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.phase2_month_categories_note), style = MaterialTheme.typography.bodySmall)
            Canvas(Modifier.align(Alignment.CenterHorizontally).size(113.dp)
                .semantics { contentDescription = heading }) {
                var start = -90f
                categories.forEachIndexed { index, (_, value) ->
                    val sweep = (value.toDouble() / total * 360).toFloat()
                    drawArc(hues[index % hues.size], start, sweep, false, style = Stroke(width = 14.dp.toPx()))
                    start += sweep
                }
            }
            categories.forEachIndexed { index, (name, value) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.padding(top = 5.dp).size(10.dp).background(hues[index % hues.size], CircleShape))
                    Text(name, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat.amount(value))
                }
            }
        }
    }
}

@Composable
internal fun phaseTwoCanvasColor(): androidx.compose.ui.graphics.Color {
    val canvas = MaterialTheme.colorScheme.background
    return if (canvas == PremiumVisualTokens.darkCanvas) canvas else PesaDesignTokens.emeraldCanvas
}
