package com.kedevjimmy.pesatrack.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.BudgetStore
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.planning.PlanningReminders
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SHARES = listSaver<Map<String, Long>, Any>({ it.flatMap { (id, minor) -> listOf(id, minor) } }, { it.chunked(2).associate { (id, minor) -> id as String to minor as Long } })

/** What comes in, how it is shared, then a last look. Nothing is saved before the last button. */
@Composable
internal fun BudgetPlanPage(padding: PaddingValues, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableIntStateOf(1) }
    var income by rememberSaveable { mutableLongStateOf(-1L) }
    var shares by rememberSaveable(stateSaver = SHARES) { mutableStateOf(emptyMap()) }
    var start by remember { mutableStateOf<BudgetPlanStart?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var notSaved by remember { mutableStateOf(false) }
    LaunchedEffect(retry) {
        failed = false
        try {
            val read = withContext(Dispatchers.IO) { readBudgetPlan(context) }
            // The first look only: what was typed or moved stays when the page comes back.
            if (income < 0L) { income = read.lastIncomeMinor ?: read.usualIncomeMinor ?: 0L; shares = read.firstShares() }
            start = read
        } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) {
            android.util.Log.e("PesaTrackBudgetPlan", "Could not read the figures for a budget"); failed = true
        }
    }
    val back: () -> Unit = { if (!saving) { if (step > 1) step-- else close() } }
    BackHandler(onBack = back)
    val plan = start
    val left = leftToShare(income.coerceAtLeast(0L), shares)
    val names = plan?.groups.orEmpty().filter { it.id in shares }
    val given = shares.filterValues { it > 0L }
    fun save() {
        saving = true; notSaved = false
        scope.launch {
            try {
                withContext(Dispatchers.IO) { BudgetStore.get(context).saveAll(given) }
                close()
            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) {
                android.util.Log.e("PesaTrackBudgetPlan", "Could not save the budget"); notSaved = true
            } finally { saving = false }
        }
    }
    val leftWords = when {
        left == null -> stringResource(R.string.home_unavailable)
        left < 0L -> stringResource(R.string.bplan_over_short, KesMoneyFormat.number(-left))
        else -> stringResource(R.string.bplan_left_short, KesMoneyFormat.number(left))
    }
    val head = when (step) {
        1 -> PlanPageHead(stringResource(R.string.bplan_step, 1), stringResource(R.string.bplan_in), stringResource(R.string.bplan_every_month))
        2 -> PlanPageHead(stringResource(if ((left ?: 0L) < 0L) R.string.bplan_step_two_over else R.string.bplan_step_two), left?.let { KesMoneyFormat.amount(if (it < 0L) -it else it) } ?: stringResource(R.string.home_unavailable),
            stringResource(R.string.bplan_of, KesMoneyFormat.number(income.coerceAtLeast(0L))))
        else -> PlanPageHead(stringResource(R.string.bplan_step, 3), stringResource(if (left == 0L) R.string.bplan_all_have_jobs else R.string.bplan_check), leftWords)
    }
    // Large text has no room for both, so what is left takes the place of the title.
    val large = planLargeText()
    WavePage(if (step == 2 && large) leftWords else stringResource(R.string.bplan_title), head, padding, back,
        stringResource(when (step) { 1 -> R.string.bplan_next_share; 2 -> R.string.bplan_next_check; else -> if (saving) R.string.bplan_saving else R.string.bplan_save }),
        { if (step < 3) step++ else save() }, "budget-plan-$step",
        actionEnabled = plan != null && !saving && when (step) { 1 -> income > 0L; 2 -> given.isNotEmpty(); else -> given.isNotEmpty() && left != null },
        // Stays in sight while the sliders are scrolled.
        barActions = { if (step == 2 && !large) Text(leftWords, Modifier.padding(end = 16.dp).clearAndSetSemantics {}, PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) },
        scene = { PlanSteps(step, if (step == 2) names.map { shares[it.id] ?: 0L } else null, income) }) {
        when {
            failed -> item {
                Text(stringResource(R.string.rpt_error), color = MaterialTheme.colorScheme.error)
                TextButton({ retry++ }) { Text(stringResource(R.string.rpt_retry)) }
            }
            plan == null -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            step == 1 -> {
                if (plan.lastIncomeMinor != null || plan.usualIncomeMinor != null) item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        plan.lastIncomeMinor?.let { IncomeCard(stringResource(R.string.bplan_last), it, income == it, Modifier.weight(1f)) { income = it } }
                        plan.usualIncomeMinor?.let { IncomeCard(stringResource(R.string.bplan_usual), it, income == it, Modifier.weight(1f)) { income = it } }
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(KesMoneyFormat.amount(income), color = MaterialTheme.colorScheme.onSurface, autoSize = TextAutoSize.StepBased(20.sp, 42.sp), fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        Text(stringResource(if (plan.lastIncomeMinor != null || plan.usualIncomeMinor != null) R.string.bplan_tap_or_type else R.string.bplan_type),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    }
                }
                item { ShillingKeys { income = typeShillings(income, it) } }
            }
            step == 2 -> {
                names.forEachIndexed { index, group -> item(key = group.id) {
                    ShareSlider(group, shares[group.id] ?: 0L, income, planColor(index)) { shares = shares + (group.id to it) }
                } }
                if (plan.groups.size > names.size) item { TextButton({ adding = true }) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.bplan_add)) } }
                if (plan.ownPeriod.isNotEmpty()) item { ProfileHint(stringResource(R.string.bplan_own_period, plan.ownPeriod.joinToString())) }
            }
            else -> {
                item { Column { names.filter { it.id in given }.let { rows -> rows.forEachIndexed { index, group ->
                    PlanFactRow(group.name, KesMoneyFormat.number(given.getValue(group.id)), last = index == rows.lastIndex, onClick = { step = 2 })
                } } } }
                if (notSaved) item { Text(stringResource(R.string.bplan_not_saved), color = MaterialTheme.colorScheme.error) }
                names.filter { (given[it.id] ?: return@filter false) < it.lastMonthMinor }.maxByOrNull { it.lastMonthMinor - given.getValue(it.id) }?.let { tight ->
                    item { SoftCard { Text(stringResource(R.string.bplan_tight, tight.name, KesMoneyFormat.number(tight.lastMonthMinor)) +
                        if (PlanningReminders.enabled(context, "budgets")) " " + stringResource(R.string.bplan_tell) else "",
                        color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold) } }
                }
                item { SwahiliSaying(R.string.bplan_saying, R.string.bplan_saying_mean) }
            }
        }
    }
    if (adding && plan != null) BudgetGroupSheet(plan.groups.filter { it.id !in shares }.map { it.id to it.name }, { adding = false }) { id ->
        shares = shares + (id to 0L); adding = false
    }
}

@Composable
private fun planColor(index: Int): androidx.compose.ui.graphics.Color {
    val parts = listOf(MaterialTheme.colorScheme.primary) + if (isWaveDark()) PesaDesignTokens.wavePartsDark else PesaDesignTokens.waveParts
    return parts[index % parts.size]
}

/** Three marks for the steps and, while sharing, one bar cut the way the money is. Both are written in the head. */
@Composable
private fun PlanSteps(step: Int, shares: List<Long>?, income: Long) = Column(Modifier.fillMaxWidth()
    .padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 14.dp).clearAndSetSemantics {}, Arrangement.spacedBy(12.dp)) {
    if (shares != null) Row(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(PesaDesignTokens.waveTrunk)) {
        val parts = listOf(PesaDesignTokens.towerLight) + PesaDesignTokens.wavePartsDark
        val given = shares.sumOf { it.toDouble() }
        shares.forEachIndexed { index, minor -> if (minor > 0L) Box(Modifier.weight(minor.toFloat()).fillMaxHeight().background(parts[index % parts.size])) }
        if (income - given > 0.0) Spacer(Modifier.weight((income - given).toFloat()))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..3).forEach { Box(Modifier.weight(1f).height(6.dp).background(if (it <= step) PesaDesignTokens.waveSun else PesaDesignTokens.waveTrunk, CircleShape)) }
    }
}

@Composable
private fun IncomeCard(label: String, minor: Long, chosen: Boolean, modifier: Modifier, choose: () -> Unit) = Column(modifier.clip(MaterialTheme.shapes.large)
    .background(MaterialTheme.colorScheme.surfaceVariant).border(2.dp, if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.large)
    .clickable(role = Role.RadioButton, onClick = choose).semantics { selected = chosen }.padding(14.dp)) {
    Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    Text(KesMoneyFormat.number(minor), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
}

@Composable
private fun ShillingKeys(press: (String) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val erase = stringResource(R.string.bplan_erase)
    listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("000", "0", ERASE)).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { key ->
            Box(Modifier.weight(1f).heightIn(min = 52.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(role = Role.Button) { press(key) }, Alignment.Center) {
                if (key == ERASE) Icon(Icons.AutoMirrored.Rounded.Backspace, erase, tint = MaterialTheme.colorScheme.onSurface)
                else Text(key, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
        } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShareSlider(group: BudgetPlanGroup, minor: Long, income: Long, color: androidx.compose.ui.graphics.Color, change: (Long) -> Unit) = Column {
    val step = shareStep(income)
    val scheme = MaterialTheme.colorScheme
    val amount = KesMoneyFormat.amount(minor)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(categoryIconVisual(group.name).icon, null, Modifier.size(22.dp), color)
        Text(group.name, Modifier.weight(1f), scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(KesMoneyFormat.number(minor), color = scheme.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
    }
    // Rounded in shillings, which a Float holds exactly for any income these keys can type.
    Slider((minor / 100L).toFloat(), { change(roundShare(it.toLong() * 100L, step, group.savedMinor != null)) },
        Modifier.semantics { contentDescription = group.name; stateDescription = amount }, valueRange = 0f..(maxOf(income, minor) / 100L).toFloat().coerceAtLeast(1f),
        thumb = { Box(Modifier.size(28.dp).background(PesaDesignTokens.receiptPaper, CircleShape).border(7.dp, color, CircleShape)) },
        track = { SliderDefaults.Track(it, Modifier.height(10.dp), colors = SliderDefaults.colors(activeTrackColor = color, inactiveTrackColor = scheme.outlineVariant),
            drawStopIndicator = null, thumbTrackGapSize = 0.dp) })
    Text(if (group.lastMonthMinor > 0L) stringResource(R.string.bplan_last_amount, KesMoneyFormat.number(group.lastMonthMinor)) else stringResource(R.string.bplan_last_none),
        color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BudgetGroupSheet(groups: List<Pair<String, String>>, close: () -> Unit, pick: (String) -> Unit) =
    ModalBottomSheet(close, containerColor = MaterialTheme.colorScheme.surface) {
        androidx.compose.foundation.lazy.LazyColumn(Modifier.padding(horizontal = 20.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { Text(stringResource(R.string.bplan_add), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
            items(groups.size, { groups[it].first }) { index -> PlanFactRow(groups[index].second, "", last = index == groups.lastIndex, onClick = { pick(groups[index].first) }) }
        }
    }
