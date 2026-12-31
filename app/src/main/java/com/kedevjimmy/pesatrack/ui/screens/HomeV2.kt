package com.kedevjimmy.pesatrack.ui.screens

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

/** "Habari, name" with the amount switch and the bell, on the navy header. */
@Composable
internal fun HomeGreetingHeader(name: String, unread: Int, home: SlimHome, onNotifications: () -> Unit) {
    val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f
    val ink = PesaDesignTokens.waveOnHeader
    val mask = balanceMaskState()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SlimTitle(home.progress, stringResource(R.string.home_safe_title), home.figure, home.toTop, home.face) {
            Text(if (name.isBlank()) stringResource(R.string.home_greeting_plain) else stringResource(R.string.home_greeting, name.trim()),
                color = ink, style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold, maxLines = if (large) 3 else 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = { mask.value = !mask.value }, modifier = Modifier.size(PesaDesignTokens.minimumTouchTarget).slimButton(home.progress)) {
            Icon(if (mask.value) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                stringResource(if (mask.value) R.string.hero_show_balances else R.string.hero_hide_balances), tint = ink)
        }
        val bell = if (unread > 0) "Notifications, $unread unread" else "Notifications"
        Box(Modifier.size(PesaDesignTokens.minimumTouchTarget).slimButton(home.progress).clip(CircleShape)
            .clickable(onClickLabel = bell, role = Role.Button, onClick = onNotifications),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.NotificationsNone, bell, Modifier.size(24.dp), tint = ink)
            if (unread > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 9.dp, end = 11.dp)
                .size(9.dp).background(PesaDesignTokens.waveHeaderBarNow, CircleShape))
        }
    }
}

private data class HomeAction(val label: String, val icon: ImageVector, val badge: Int, val onClick: () -> Unit)

/** Add, Sort, Budgets and Reports. Sort carries the count of payments waiting. */
@Composable
internal fun HomeQuickActions(
    pendingReview: Int?, onAdd: () -> Unit, onReview: () -> Unit,
    onBudgets: () -> Unit, onInsights: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val actions = listOf(
        HomeAction(stringResource(R.string.home_action_add), Icons.Outlined.Add, 0, onAdd),
        HomeAction(stringResource(R.string.home_action_review), Icons.Outlined.FactCheck, pendingReview ?: 0, onReview),
        HomeAction(stringResource(R.string.home_action_budgets), Icons.Outlined.PieChart, 0, onBudgets),
        HomeAction(stringResource(R.string.home_action_insights), Icons.Outlined.Assessment, 0, onInsights)
    )
    val across = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f) 2 else 4
    Column(verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
        actions.chunked(across).forEach { line ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
                line.forEach { action ->
                    Surface(onClick = action.onClick, modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(PesaDesignTokens.cardRadius), color = Color.Transparent) {
                        Column(Modifier.padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.size(PesaDesignTokens.minimumTouchTarget).background(scheme.surfaceVariant, CircleShape),
                                contentAlignment = Alignment.Center) {
                                Icon(action.icon, null, Modifier.size(22.dp), tint = scheme.primary)
                                if (action.badge > 0) {
                                    val waiting = pluralStringResource(R.plurals.home_to_sort, action.badge, action.badge)
                                    Box(Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp)
                                        .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                                        .background(PesaDesignTokens.waveSun, CircleShape).padding(horizontal = 4.dp)
                                        .clearAndSetSemantics { contentDescription = waiting },
                                        contentAlignment = Alignment.Center) {
                                        Text(if (action.badge > 99) "99+" else action.badge.toString(), color = PesaDesignTokens.receiptInk,
                                            fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            }
                            Text(action.label, color = scheme.onSurface, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/** The next thing due, high on the page. */
@Composable
internal fun HomeNextDue(item: ReferenceUpcomingEntry, hidden: Boolean, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    // More room above and below than between other sections, so it does not crowd the buttons or the month.
    Surface(onClick = onOpen, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        shape = RoundedCornerShape(PesaDesignTokens.cardRadius), color = scheme.surfaceVariant) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CategoryMark(categoryIconVisual(if (item.isSalary) "Income" else item.title))
            Column(Modifier.weight(1f)) {
                Text(item.title, color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(if (item.isSalary) item.whenText else stringResource(R.string.home_next_bill, item.whenText),
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            Text(if (hidden) HOME_MASK else item.amount, color = scheme.onSurface,
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
}

/** The next bills and payday. */
@Composable
internal fun HomeUpcoming(
    hidden: Boolean, upcoming: List<ReferenceUpcomingEntry>,
    onPlan: () -> Unit, onBills: () -> Unit, onSalary: () -> Unit
) = Column {
    val scheme = MaterialTheme.colorScheme
    PlanPageHeading(stringResource(R.string.home_upcoming_title)) { TextButton(onPlan) { Text(stringResource(R.string.rpt_see_all)) } }
    if (upcoming.isEmpty()) Text(stringResource(R.string.home_upcoming_empty), color = scheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium)
    val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f
    upcoming.forEachIndexed { index, item ->
        val amount = @Composable {
            Text(if (hidden) HOME_MASK else item.amount, color = scheme.onSurface, style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold)
        }
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = if (item.isSalary) onSalary else onBills)
            .heightIn(min = 60.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CategoryMark(categoryIconVisual(if (item.isSalary) "Income" else item.title))
            Column(Modifier.weight(1f)) {
                Text(item.title, color = scheme.onSurface, maxLines = if (large) 3 else 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(item.whenText, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                if (large) amount()
            }
            if (!large) amount()
        }
        if (index != upcoming.lastIndex) HorizontalDivider(color = scheme.outlineVariant)
    }
}

@Composable
internal fun phaseTwoCanvasColor(): androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.background


/** How much of the month's spending has no name yet, and the way to name it. */
@Composable
internal fun HomeNotSorted(amountMinor: Long, count: Int, hidden: Boolean, onSort: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(onClick = onSort, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(PesaDesignTokens.cardRadius),
        color = scheme.surfaceVariant) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.home_unsorted_amount, if (hidden) "••••" else formatKesAmount(amountMinor)),
                    color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(pluralStringResource(R.plurals.home_unsorted_count, count, count), color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
            }
            Text(stringResource(R.string.home_unsorted_sort), color = scheme.primary, style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold)
        }
    }
}
