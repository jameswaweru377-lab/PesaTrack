package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.FinancialHealthEvidenceStore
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
    var editing by remember { mutableStateOf(false) }
    if (editing) FinancialHealthEvidenceDialog(remember(context) { FinancialHealthEvidenceStore(context) },
        onDismiss = { editing = false }, onSaved = { editing = false; retry++ })
    val current = signals
    val snapshot = cache?.data?.takeIf { cache.revision == revision }
    val title = stringResource(if (routine) R.string.w_habits else R.string.home_wellness)
    val retryItem = @Composable { TextButton({ retry++ }) { Text(stringResource(R.string.w_reload)) } }
    // Each page keeps its own place in its list.
    key(routine) {
        if (routine) {
            val pending = snapshot?.activitySnapshot?.summary?.needsReviewCount
            ProfilePage(title, padding, back, PlanPageHead("", "", when (pending) {
                null -> stringResource(R.string.w_refresh_hint)
                0 -> stringResource(R.string.w_clear)
                else -> stringResource(R.string.w_pending, pending)
            })) {
                item { HabitTask(pending, action) }
                item {
                    PlanPageHeading(stringResource(R.string.w_routine))
                    ProfileRows(
                        ProfileItem(Icons.Rounded.CalendarMonth, stringResource(R.string.w_bills), stringResource(R.string.w_bill_hint), { action("bills") }),
                        ProfileItem(Icons.Rounded.Flag, stringResource(R.string.w_goals), stringResource(R.string.w_goal_hint), { action("goals") }),
                        ProfileItem(Icons.Rounded.Notifications, stringResource(R.string.w_reminders), stringResource(R.string.w_reminder_hint), { action("reminders") })
                    )
                }
            }
        } else {
            val seen = presentProfileMoneyHabits(current)
            val sky = moneySky(seen.kind)
            val month = planDate(System.currentTimeMillis(), "MMMM")
            val head = when {
                loading -> PlanPageHead("", "", stringResource(R.string.phase4_habits_loading))
                failed -> PlanPageHead("", "", stringResource(R.string.w_failed))
                else -> PlanPageHead(stringResource(R.string.well_looks, month), stringResource(sky.label), seen.subtitle)
            }
            ProfilePage(title, padding, back, head, stringResource(R.string.well_open_plan), { action("plan") },
                scene = { WaveScene(if (sky == MoneySky.SUNNY && !loading && !failed) R.drawable.profile_sky_sunny else R.drawable.profile_sky_cloudy) }) {
                when {
                    loading -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    failed -> item { Text(stringResource(R.string.w_retry)); retryItem() }
                    else -> {
                        if (current != null) item {
                            ProfileRows(*current.indicators.map { check ->
                                val weather = checkSky(check.score)
                                ProfileItem(when (check.title) {
                                    "Spending" -> Icons.Rounded.ShoppingCart
                                    "Debt" -> Icons.Rounded.SwapHoriz
                                    "Savings" -> Icons.Rounded.Savings
                                    else -> Icons.Rounded.BarChart
                                }, checkName(check.title)?.let { stringResource(it) } ?: check.title, check.reason, { action(checkDestination(check.title)) },
                                    stringResource(weather.label), good = weather == MoneySky.SUNNY)
                            }.toTypedArray())
                            Text(stringResource(R.string.w_count, supportedChecks(current.indicators), current.indicators.size),
                                Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        item { NextCheck(current, action) }
                        item {
                            ProfileRows(
                                ProfileItem(Icons.Rounded.Savings, stringResource(R.string.well_amounts), stringResource(R.string.well_amounts_hint), { editing = true }),
                                ProfileItem(Icons.Rounded.AccountBalanceWallet, stringResource(R.string.w_accounts), stringResource(R.string.w_account_hint), { action("accounts") }),
                                ProfileItem(Icons.Rounded.CalendarMonth, stringResource(R.string.w_bills), stringResource(R.string.w_bill_hint), { action("bills") }),
                                ProfileItem(Icons.Rounded.Eco, stringResource(R.string.w_habits), stringResource(R.string.w_routine_hint), { action("routine") })
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun checkName(title: String): Int? = when (title) {
    "Spending" -> R.string.well_spending
    "Cash flow" -> R.string.well_flow
    "Debt" -> R.string.well_debts
    "Savings" -> R.string.well_savings
    else -> null
}

@Composable
private fun NextCheck(signals: HomeFinancialSignals?, action: (String) -> Unit) {
    val next = signals?.actions?.firstOrNull()
    if (signals == null) WellnessAction(stringResource(R.string.w_refresh), stringResource(R.string.w_refresh_hint), stringResource(R.string.w_open_home)) { action("home") }
    else if (next != null) WellnessAction(next.title, next.detail, stringResource(when (next.destination) {
        "activity" -> R.string.w_activity
        "accounts" -> R.string.w_accounts
        "salary" -> R.string.w_salary
        "debts" -> R.string.w_debts
        else -> R.string.w_plan
    })) { action(next.destination) }
    else WellnessAction(signals.status, signals.explanation, stringResource(R.string.w_reports)) { action("reports") }
}

/** "One thing to do", on a soft card. */
@Composable
private fun WellnessAction(title: String, hint: String, label: String, click: () -> Unit) = SoftCard {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.well_one), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
        Text(title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        TextButton(click, contentPadding = PaddingValues(0.dp)) { Text(label, fontWeight = FontWeight.Bold) }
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
