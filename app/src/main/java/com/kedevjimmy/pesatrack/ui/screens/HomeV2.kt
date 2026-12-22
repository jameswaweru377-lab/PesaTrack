package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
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

/** "Habari, name" with the amount switch and the bell, on the navy header. */
@Composable
internal fun HomeGreetingHeader(name: String, unread: Int, onNotifications: () -> Unit) {
    val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f
    val ink = PesaDesignTokens.waveOnHeader
    val mask = balanceMaskState()
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (name.isBlank()) stringResource(R.string.home_greeting_plain) else stringResource(R.string.home_greeting, name.trim()),
            Modifier.weight(1f), color = ink, style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold, maxLines = if (large) 3 else 1, overflow = TextOverflow.Ellipsis)
        IconButton(onClick = { mask.value = !mask.value }, modifier = Modifier.size(PesaDesignTokens.minimumTouchTarget)) {
            Icon(if (mask.value) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                stringResource(if (mask.value) R.string.hero_show_balances else R.string.hero_hide_balances), tint = ink)
        }
        val bell = if (unread > 0) "Notifications, $unread unread" else "Notifications"
        Box(Modifier.size(PesaDesignTokens.minimumTouchTarget).clip(CircleShape)
            .clickable(onClickLabel = bell, role = Role.Button, onClick = onNotifications),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.NotificationsNone, bell, Modifier.size(24.dp), tint = ink)
            if (unread > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 9.dp, end = 11.dp)
                .size(9.dp).background(PesaDesignTokens.waveHeaderBarNow, CircleShape))
        }
    }
}

private data class HomeAction(val label: String, val icon: ImageVector, val badge: Int, val onClick: () -> Unit)

/** Four round actions; Review carries the count of items waiting. */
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
    if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f) {
        Column(verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
            actions.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
                    pair.forEach { action ->
                        Surface(onClick = action.onClick, modifier = Modifier.weight(1f).heightIn(min = PesaDesignTokens.minimumTouchTarget),
                            shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
                            Column(Modifier.padding(PesaDesignTokens.compactGap), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(action.icon, null)
                                Text(action.label, style = MaterialTheme.typography.labelLarge,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                if (action.badge > 0) Text(action.badge.toString(), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        actions.forEach { a ->
            Column(Modifier.width(72.dp).clickable(role = Role.Button, onClick = a.onClick),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    Surface(Modifier.size(PesaDesignTokens.homeActionSize), shape = CircleShape, color = p.cream) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(a.icon, null, Modifier.size(24.dp), tint = p.coffee)
                        }
                    }
                    if (a.badge > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp)
                        .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                        .background(p.coffee, CircleShape),
                        contentAlignment = Alignment.Center) {
                        Text(if (a.badge > 9) "9+" else a.badge.toString(),
                            color = MaterialTheme.colorScheme.onPrimary, fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold)
                    }
                }
                Text(a.label, color = p.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

/** The next two things due. */
@Composable
internal fun HomeUpcoming(
    hidden: Boolean, upcoming: List<ReferenceUpcomingEntry>,
    onPlan: () -> Unit, onBills: () -> Unit, onSalary: () -> Unit
) {
    val p = homeColors()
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

@Composable
internal fun HomeMonthLedgerTiles(income: String?, outflow: String?, hidden: Boolean) {
    if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
            EmeraldHomeFlowTile(Modifier.fillMaxWidth(), R.string.phase2_income, income, hidden, true)
            EmeraldHomeFlowTile(Modifier.fillMaxWidth(), R.string.phase2_outflow, outflow, hidden, false)
        }
    } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
        EmeraldHomeFlowTile(Modifier.weight(1f), R.string.phase2_income, income, hidden, true)
        EmeraldHomeFlowTile(Modifier.weight(1f), R.string.phase2_outflow, outflow, hidden, false)
    }
}

@Composable
private fun EmeraldHomeFlowTile(modifier: Modifier, label: Int, amount: String?, hidden: Boolean, incoming: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background == PremiumVisualTokens.darkCanvas
    val tint = if (!incoming) scheme.onSurface else if (dark) PremiumVisualTokens.darkMoneyIn else PremiumVisualTokens.moneyIn
    Surface(modifier, shape = MaterialTheme.shapes.medium, color = scheme.surface,
        border = BorderStroke(PesaDesignTokens.cardOutlineWidth, scheme.outlineVariant)) {
        Column(Modifier.padding(PesaDesignTokens.cardContentPadding), verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
            Row(horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = scheme.surfaceVariant) {
                    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                        Icon(if (incoming) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward, null,
                            tint = tint, modifier = Modifier.size(16.dp))
                    }
                }
                Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            }
            Text(if (hidden) stringResource(R.string.phase2_amounts_hidden) else amount ?: stringResource(R.string.home_unavailable),
                style = MaterialTheme.typography.titleLarge, color = tint, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun HomeCategoryDonut(categories: List<Pair<String, Long>>, hidden: Boolean) {
    if (hidden || categories.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val hues = listOf(scheme.primary, PesaDesignTokens.waveHeaderBarNow, scheme.tertiary,
        if (scheme.background == PremiumVisualTokens.darkCanvas) PesaDesignTokens.waveBarDark else PesaDesignTokens.waveBar)
    // The proportions below are chart geometry over the canonical category values, not money totals.
    val total = categories.sumOf { it.second.toDouble() }
    if (total <= 0.0) return
    val heading = stringResource(R.string.phase2_month_categories)
    Surface(shape = MaterialTheme.shapes.medium, color = scheme.surface,
        border = BorderStroke(PesaDesignTokens.cardOutlineWidth, scheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(PesaDesignTokens.cardContentPadding),
            verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
            Text(heading, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val stacked = maxWidth < 280.dp || LocalConfiguration.current.fontScale > 1.25f
                if (stacked) Column(horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
                    EmeraldHomeDonutChart(categories, hues, total, heading)
                    EmeraldHomeDonutLegend(categories, hues, Modifier.fillMaxWidth())
                } else Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
                    EmeraldHomeDonutChart(categories, hues, total, heading)
                    EmeraldHomeDonutLegend(categories, hues, Modifier.weight(1f))
                }
            }
            Text(stringResource(R.string.phase2_month_categories_note), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EmeraldHomeDonutChart(categories: List<Pair<String, Long>>,
    hues: List<androidx.compose.ui.graphics.Color>, chartWeight: Double, heading: String) {
    Canvas(Modifier.size(112.dp).semantics { contentDescription = heading }) {
        var start = -90f
        categories.forEachIndexed { index, (_, value) ->
            val sweep = (value.toDouble() / chartWeight * 360).toFloat()
            drawArc(hues[index % hues.size], start, sweep, false, style = Stroke(width = 14.dp.toPx()))
            start += sweep
        }
    }
}

@Composable
private fun EmeraldHomeDonutLegend(categories: List<Pair<String, Long>>, hues: List<androidx.compose.ui.graphics.Color>, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
        categories.forEachIndexed { index, (name, value) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(hues[index % hues.size], CircleShape))
                Column(Modifier.weight(1f)) {
                    Text(name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    Text(com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat.amount(value), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun phaseTwoCanvasColor(): androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.background
