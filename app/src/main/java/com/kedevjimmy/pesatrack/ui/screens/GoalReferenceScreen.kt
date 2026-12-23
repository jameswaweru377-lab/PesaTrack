package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.intelligence.ForecastStatus
import com.kedevjimmy.pesatrack.domain.intelligence.OfflineMoneyPolicy
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.model.SmartRule
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.ui.components.ConceptLoadError
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [targetMinor] is the full amount the person set; null means only a monthly plan exists. */
internal data class GoalJar(
    val id: String, val title: String, val savedMinor: Long, val monthlyMinor: Long, val targetMinor: Long?,
    val targetDateEpochMs: Long? = null, val completedSavings: List<Long> = emptyList()
) {
    val percent: Int? get() = targetMinor?.let { planProgressPercent(savedMinor, it) }?.coerceAtMost(100)
}

/** Rule and jar for each savings goal, from trusted transfers only. */
private fun loadGoals(context: android.content.Context): List<Pair<SmartRule, GoalJar>> {
    val rules = RuleStore.get(context).listRules(true).filter {
        it.category == TransactionCategory.SAVINGS && (it.plannedAmountMinor ?: 0L) > 0L
    }
    val types = AccountStore.get(context).listAccounts(false).associate { it.id to it.type }
    val now = System.currentTimeMillis()
    val rows = TransactionStore.get(context)
        .activitySnapshotBetween(0L, now + 1L, now, performMaintenance = false).trustedTransactions
    val metadata = SavingGoalMetadataStore.get(context).listForRules(rules.map { it.id })
    return rules.map { rule ->
        val observations = GoalSavingHistoryPolicy.observations(rows, rule.id, types)
        rule to GoalJar(
            id = rule.id, title = rule.displayLabel ?: rule.name,
            savedMinor = checkNotNull(GoalSavingHistoryPolicy.netSaved(observations)) { "Savings total exceeds supported range" },
            monthlyMinor = rule.plannedAmountMinor ?: 0L,
            targetMinor = metadata[rule.id]?.totalTargetMinor?.takeIf { it > 0L },
            targetDateEpochMs = metadata[rule.id]?.targetDateEpochMs,
            completedSavings = OfflineMoneyPolicy.completedSavings(observations, now)
        )
    }
}

@Composable
fun SavingGoalsScreen(scaffoldPadding: PaddingValues, onBack: () -> Unit) {
    val context = LocalContext.current
    val revision by LedgerUpdateBus.state.collectAsState()
    var goals by remember { mutableStateOf<List<Pair<SmartRule, GoalJar>>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var retryLoad by remember { mutableIntStateOf(0) }
    var goalEditor by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<SmartRule?>(null) }
    var selectedId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(revision.revision, retryLoad) {
        loadError = null
        try {
            goals = withContext(Dispatchers.IO) { loadGoals(context) }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            android.util.Log.e("PesaTrackScreens", "Could not load goals")
            loadError = "Couldn't load this page. Your saved data is unchanged."
        }
    }

    if (goalEditor) SavingGoalEditor(editingGoal) {
        goalEditor = false
        editingGoal = null
        // Rule and metadata edits are not ledger transactions, so reload the goals here.
        retryLoad++
    }
    goals?.firstOrNull { it.first.id == selectedId }?.let { (rule, jar) ->
        GoalDetailsSheet(jar, onDismiss = { selectedId = null }, onEdit = {
            selectedId = null
            editingGoal = rule
            goalEditor = true
        })
    }
    GoalJarsPage(goals?.map { it.second }, loadError, scaffoldPadding, onBack, onRetry = { retryLoad++ },
        onOpen = { selectedId = it.id }, onNew = { editingGoal = null; goalEditor = true })
}

@Composable
internal fun GoalJarsPage(
    jars: List<GoalJar>?, loadError: String?, padding: PaddingValues, onBack: () -> Unit,
    onRetry: () -> Unit, onOpen: (GoalJar) -> Unit, onNew: () -> Unit
) {
    val unknown = stringResource(R.string.money_left_unknown)
    val total = jars?.let { CheckedMoney.orNull { CheckedMoney.total(*it.map(GoalJar::savedMinor).toLongArray()) } }
    val head = PlanPageHead(stringResource(R.string.goals_saved_so_far), total?.let(KesMoneyFormat::amount) ?: unknown, when {
        jars == null -> ""
        jars.isEmpty() -> stringResource(R.string.plan_goals_none)
        else -> pluralStringResource(R.plurals.goals_in_jars, jars.size, jars.size)
    })
    PlanSubPage(R.string.plan_goals, head, padding, onBack, R.string.goals_new_jar, onNew, "saving-goals-list") {
        if (loadError != null) item { ConceptLoadError(loadError, onRetry) }
        if (jars?.isEmpty() == true) item {
            Text(stringResource(R.string.plan_goal_hint), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium)
        }
        items(jars.orEmpty(), key = { it.id }) { jar -> GoalJarCard(jar) { onOpen(jar) } }
        if (jars != null) item { SwahiliSaying(R.string.saying_goals, R.string.saying_goals_meaning) }
    }
}

@Composable
private fun GoalJarCard(jar: GoalJar, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(onClick = onOpen, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = scheme.surfaceVariant) {
        if (planLargeText()) Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GoalJarPicture(jar)
            GoalJarText(jar)
        } else Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            GoalJarPicture(jar)
            GoalJarText(jar, Modifier.weight(1f))
        }
    }
}

/** Without a full amount there is no level to show, so the jar holds a few coins once anything is saved. */
@Composable
private fun GoalJarPicture(jar: GoalJar) = SavingsJar(
    jar.percent?.let { it / 100f } ?: if (jar.savedMinor > 0L) 0.1f else 0f, Modifier.size(width = 96.dp, height = 116.dp))

@Composable
private fun GoalJarText(jar: GoalJar, modifier: Modifier = Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Text(jar.title, color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
    Text(KesMoneyFormat.amount(jar.savedMinor), color = scheme.onSurface, style = type.titleLarge, fontWeight = FontWeight.Bold)
    val percent = jar.percent
    Text(if (jar.targetMinor != null && percent != null) stringResource(R.string.goals_percent, percent, KesMoneyFormat.number(jar.targetMinor))
        else stringResource(R.string.goals_monthly_plan, KesMoneyFormat.number(jar.monthlyMinor)),
        color = scheme.primary, style = type.bodySmall, fontWeight = FontWeight.Bold)
    Text(goalPaceLine(jar), color = scheme.onSurfaceVariant, style = type.bodySmall)
}

@Composable
private fun goalPaceLine(jar: GoalJar): String {
    val target = jar.targetMinor ?: return stringResource(R.string.goals_no_target)
    val forecast = OfflineMoneyPolicy.forecast(target, jar.savedMinor, jar.completedSavings)
    val months = forecast.typicalMonths
    return when {
        forecast.status == ForecastStatus.REACHED -> stringResource(R.string.goals_reached)
        forecast.status == ForecastStatus.ESTIMATE && months != null -> pluralStringResource(R.plurals.goals_months_left, months, months)
        jar.targetDateEpochMs != null -> stringResource(R.string.goals_by, planDate(jar.targetDateEpochMs, "d MMMM yyyy"))
        else -> stringResource(R.string.goals_no_finish)
    }
}

private fun goalProgressMessage(jar: GoalJar): String {
    val target = jar.targetMinor ?: return "Add the full amount you want to save to see when you might reach it."
    val forecast = OfflineMoneyPolicy.forecast(target, jar.savedMinor, jar.completedSavings)
    return when (forecast.status) {
        ForecastStatus.REACHED -> "You have reached this goal."
        ForecastStatus.INSUFFICIENT_HISTORY ->
            "Save towards this goal for three full months to see an estimated finish date."
        ForecastStatus.NO_RELIABLE_PROGRESS ->
            "There is not enough savings progress to estimate a finish date yet."
        ForecastStatus.ESTIMATE -> {
            val range = forecast.slowestMonths?.let {
                " It could take ${forecast.fastestMonths}–$it months if your pace changes."
            } ?: " A slower pace could take longer."
            "At your recent pace, about ${forecast.typicalMonths} months to go.$range " +
                "Based on the last ${forecast.sampleMonths} full months of saving and withdrawals. " +
                "This is an estimate, not a promise."
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GoalDetailsSheet(jar: GoalJar, onDismiss: () -> Unit, onEdit: () -> Unit) = ModalBottomSheet(
    onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = PesaDesignTokens.screenHorizontalPadding)
        .padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            GoalJarPicture(jar)
            GoalJarText(jar, Modifier.weight(1f))
        }
        val quiet = MaterialTheme.colorScheme.onSurfaceVariant
        jar.targetDateEpochMs?.let { Text(stringResource(R.string.goals_by, planDate(it, "d MMMM yyyy")), color = quiet) }
        Text(stringResource(R.string.goals_monthly_plan, KesMoneyFormat.number(jar.monthlyMinor)), color = quiet)
        Text(goalProgressMessage(jar), color = quiet)
        Button(onEdit, Modifier.fillMaxWidth().heightIn(min = 54.dp), shape = MaterialTheme.shapes.medium) {
            Icon(Icons.Rounded.Edit, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.goals_edit))
        }
    }
}
