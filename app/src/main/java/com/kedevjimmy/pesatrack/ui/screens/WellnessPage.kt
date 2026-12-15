package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens as T
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun supportedChecks(checks: List<HomeSignal>) = checks.count { it.score != null }

internal fun checkDestination(title: String): String = when (title) {
    "Spending" -> "reports"
    "Cash flow" -> "activity"
    "Debt" -> "debts"
    "Savings" -> "goals"
    else -> "plan"
}

@Composable
internal fun WellnessPage(
    padding: PaddingValues, back: () -> Unit, cache: HomeScreenCache?, revision: Long,
    routine: Boolean, action: (String) -> Unit
) {
    val context = LocalContext.current
    var retry by remember { mutableIntStateOf(0) }
    var loading by remember(revision, retry) { mutableStateOf(true) }
    var failed by remember(revision, retry) { mutableStateOf(false) }
    var signals by remember(revision, retry) { mutableStateOf<HomeFinancialSignals?>(null) }
    LaunchedEffect(revision, retry, cache) {
        try {
            signals = withContext(Dispatchers.IO) { profileFinancialSignals(context, cache, revision) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            android.util.Log.e("PesaTrackWellness", "Local wellness check unavailable")
            failed = true
        } finally {
            loading = false
        }
    }
    val current = signals
    val snapshot = cache?.data?.takeIf { cache.revision == revision }
    val title = stringResource(if (routine) R.string.w_habits else R.string.home_wellness)
    key(routine) {
        ProfilePremiumPage(title, padding, back) {
            when {
                loading -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                failed -> item {
                    WellnessAction(stringResource(R.string.w_failed), stringResource(R.string.w_retry),
                        stringResource(R.string.w_reload)) { retry++ }
                }
                routine -> {
                    item { HabitHero(snapshot?.activitySnapshot?.summary?.needsReviewCount) }
                    item { ProfileSection(stringResource(R.string.w_today)) }
                    item { HabitTask(snapshot?.activitySnapshot?.summary?.needsReviewCount, action) }
                    item { ProfileSection(stringResource(R.string.w_routine)) }
                    item { RoutineRows(action) }
                }
                else -> {
                    item { WellnessHero(current) }
                    item { ProfileSection(stringResource(R.string.w_next)) }
                    item { NextCheck(current, action) }
                    item { ProfileSection(stringResource(R.string.w_check)) }
                    item { WellnessRows(current, action) }
                    item {
                        RouteRow(Icons.Rounded.Eco, stringResource(R.string.w_habits),
                            stringResource(R.string.w_routine_hint), highlight = true) { action("routine") }
                    }
                }
            }
        }
    }
}

@Composable
private fun WellnessHero(signals: HomeFinancialSignals?) {
    val checks = signals?.indicators.orEmpty()
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceVariant) {
        Box(Modifier.fillMaxWidth()) {
            Box(Modifier.matchParentSize()) {
                Image(painterResource(R.drawable.profile_default_nairobi_cover), null,
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
                    0f to colors.surfaceVariant, .57f to colors.surfaceVariant.copy(alpha = .96f),
                    1f to colors.surfaceVariant.copy(alpha = .12f))))
            }
            Column(Modifier.fillMaxWidth(.68f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.w_picture), style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold)
                if (checks.isEmpty()) Text(stringResource(R.string.home_partial)) else {
                    Text(stringResource(R.string.w_count, supportedChecks(checks), checks.size))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(checks.size) { index ->
                            Box(Modifier.weight(1f).height(8.dp).background(
                                if (index < supportedChecks(checks)) colors.primary else colors.outlineVariant,
                                MaterialTheme.shapes.small))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NextCheck(signals: HomeFinancialSignals?, action: (String) -> Unit) {
    val next = signals?.actions?.firstOrNull()
    if (signals == null) {
        WellnessAction(stringResource(R.string.w_refresh), stringResource(R.string.w_refresh_hint),
            stringResource(R.string.w_open_home)) { action("home") }
    } else if (next != null) {
        WellnessAction(next.title, next.detail, stringResource(when (next.destination) {
            "activity" -> R.string.w_activity
            "accounts" -> R.string.w_accounts
            "salary" -> R.string.w_salary
            "debts" -> R.string.w_debts
            else -> R.string.w_plan
        })) { action(next.destination) }
    } else WellnessAction(signals.status, signals.explanation,
        stringResource(R.string.w_reports)) { action("reports") }
}

@Composable
private fun WellnessRows(signals: HomeFinancialSignals?, action: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        RouteRow(Icons.Rounded.AccountBalanceWallet, stringResource(R.string.w_accounts),
            stringResource(R.string.w_account_hint)) { action("accounts") }
        RouteRow(Icons.Rounded.CalendarMonth, stringResource(R.string.w_bills),
            stringResource(R.string.w_bill_hint)) { action("bills") }
        signals?.indicators.orEmpty().forEach { check ->
            RouteRow(if (check.score == null) Icons.Rounded.Info else Icons.Rounded.BarChart,
                check.title, check.reason) { action(checkDestination(check.title)) }
        }
    }
}

@Composable
private fun RouteRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, hint: String,
    highlight: Boolean = false, click: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = click, shape = MaterialTheme.shapes.large,
        color = if (highlight) colors.primaryContainer else colors.surface) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, Modifier.size(24.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(hint, style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.Rounded.ChevronRight, null)
        }
    }
}

@Composable
private fun WellnessAction(title: String, hint: String, label: String, click: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = click, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(label) }
        }
    }
}

@Composable
private fun HabitHero(pending: Int?) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = T.forestDeep, contentColor = T.card) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.w_steps), style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold)
                Text(when (pending) {
                    null -> stringResource(R.string.w_refresh_hint)
                    0 -> stringResource(R.string.w_clear)
                    else -> stringResource(R.string.w_pending, pending)
                })
            }
            Box(Modifier.size(80.dp)) {
                Icon(Icons.Rounded.LocalCafe, null, Modifier.size(64.dp).align(Alignment.BottomStart), tint = T.darkCoffee)
                Icon(Icons.Rounded.Eco, null, Modifier.size(32.dp).align(Alignment.TopEnd), tint = T.sage)
            }
        }
    }
}

@Composable
private fun HabitTask(pending: Int?, action: (String) -> Unit) {
    when (pending) {
        null -> WellnessAction(stringResource(R.string.w_refresh), stringResource(R.string.w_refresh_hint),
            stringResource(R.string.w_open_home)) { action("home") }
        0 -> WellnessAction(stringResource(R.string.w_bills), stringResource(R.string.w_bill_hint),
            stringResource(R.string.w_open_bills)) { action("bills") }
        else -> WellnessAction(stringResource(R.string.w_one), stringResource(R.string.w_one_hint),
            stringResource(R.string.w_review)) { action("review") }
    }
}

@Composable
private fun RoutineRows(action: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        RouteRow(Icons.Rounded.CalendarMonth, stringResource(R.string.w_bills),
            stringResource(R.string.w_bill_hint)) { action("bills") }
        RouteRow(Icons.Rounded.Flag, stringResource(R.string.w_goals),
            stringResource(R.string.w_goal_hint)) { action("goals") }
        RouteRow(Icons.Rounded.Notifications, stringResource(R.string.w_reminders),
            stringResource(R.string.w_reminder_hint)) { action("reminders") }
    }
}
