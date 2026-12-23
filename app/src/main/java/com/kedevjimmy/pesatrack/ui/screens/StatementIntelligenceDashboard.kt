package com.kedevjimmy.pesatrack.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.data.local.StatementActivityLinkReader
import com.kedevjimmy.pesatrack.data.local.StatementActivityStore
import com.kedevjimmy.pesatrack.data.local.StatementBankArchiveStore
import com.kedevjimmy.pesatrack.data.local.StatementCrossCategoryRepository
import com.kedevjimmy.pesatrack.data.local.StatementMatchDecisionStore
import com.kedevjimmy.pesatrack.data.local.StatementPaper
import com.kedevjimmy.pesatrack.data.local.StatementShelf
import com.kedevjimmy.pesatrack.data.local.StatementShelfReader
import com.kedevjimmy.pesatrack.data.local.TransferReconciliationStore
import com.kedevjimmy.pesatrack.domain.everyday.StatementLine
import com.kedevjimmy.pesatrack.domain.everyday.StatementMark
import com.kedevjimmy.pesatrack.domain.everyday.StatementRange
import com.kedevjimmy.pesatrack.domain.everyday.StatementShelfPolicy
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import com.kedevjimmy.pesatrack.domain.statements.StatementGrandTotalReconciledPolicy
import com.kedevjimmy.pesatrack.domain.statements.StatementLimitedDashboardPolicy
import java.util.Calendar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Opens the shelf of saved statements and moves between its pages. Nothing here writes to Activity on its own. */
@Composable
internal fun StatementIntelligenceDashboard(onDismiss: () -> Unit, padding: PaddingValues, onActivityTransactionClick: (Long) -> Unit = {}, startImport: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reader = remember(context) { StatementShelfReader(context) }
    val revision by LedgerUpdateBus.state.collectAsState()
    var refreshed by remember { mutableIntStateOf(0) }
    var shelf by remember { mutableStateOf<StatementShelf?>(null) }
    var failed by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(startImport) }
    var saving by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<StatementPaper?>(null) }
    var notRemoved by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf(false) }
    var range by remember { mutableStateOf(StatementRange.SIX_MONTHS) }
    var chosenYear by remember { mutableStateOf<Int?>(null) }
    val stack = remember { mutableStateListOf<StatementRoute>(StatementRoute.Shelf) }
    val places = rememberSaveableStateHolder()
    val now = remember { Calendar.getInstance(LedgerClock.zone).let { StatementShelfPolicy.key(it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1) } }

    LaunchedEffect(refreshed, revision.revision) {
        try { shelf = withContext(Dispatchers.IO) { reader.read() }; failed = false }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
    }
    val year = chosenYear ?: shelf?.months?.maxOfOrNull { it.key }?.take(4)?.toInt() ?: now.take(4).toInt()
    LaunchedEffect(shelf, year) {
        pending = if (shelf?.papers.isNullOrEmpty()) false else try {
            withContext(Dispatchers.IO) { twinQuestions(StatementMatchDecisionStore(context).read(year), TransferReconciliationStore(context).read(year)).any { it.answer == null } }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
    }

    fun place(route: StatementRoute) = "${stack.size}:${route.hashCode()}"
    fun go(route: StatementRoute) { problem = false; stack.add(route) }
    fun swap(route: StatementRoute) { problem = false; places.removeState(place(stack.last())); stack[stack.lastIndex] = route }
    fun back() {
        problem = false
        if (stack.size == 1) onDismiss() else { places.removeState(place(stack.last())); stack.removeAt(stack.lastIndex) }
    }
    BackHandler(stack.size > 1) { back() }
    fun save(answer: SortAnswer, then: () -> Unit) {
        if (saving) return
        saving = true; problem = false
        scope.launch {
            try {
                shelf = withContext(Dispatchers.IO) { reader.sort(answer.lines, answer.categoryId, answer.remember, answer.inActivity); reader.read() }
                then()
                if (answer.inActivity != null) LedgerUpdateBus.notifyChanged()
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { problem = true; refreshed++ }
            finally { saving = false }
        }
    }

    val here = shelf
    val route = stack.last()
    if (here == null) WavePage(stringResource(R.string.stm_title), PlanPageHead("", "", stringResource(if (failed) R.string.stm_not_opened else R.string.stm_opening)), padding, onDismiss,
        if (failed) stringResource(R.string.stm_try_again) else null, { refreshed++ }, "statement-shelf") {
        if (!failed) item { CircularProgressIndicator() }
    } else places.SaveableStateProvider(place(route)) {
        val line = { key: String -> here.lines.firstOrNull { it.key == key } }
        when (route) {
            StatementRoute.Shelf -> StatementShelfPage(here, year, { chosenYear = it }, range, { range = it }, now, pending.takeIf { here.papers.isNotEmpty() }, padding, onDismiss, { importing = true }, ::go)
            is StatementRoute.Biggest -> BiggestFirstPage(here, year, range, { range = it }, route.month, padding, ::back, ::go)
            is StatementRoute.Sort -> {
                val keys = route.month?.let(::setOf) ?: here.monthsIn(year, range)
                val name = route.names[route.at]
                val lines = here.lines.filter { it.month in keys && it.mark == StatementMark.UNSORTED && StatementShelfPolicy.nameOf(it.description) == name }
                val next = { if (route.at == route.names.lastIndex) back() else swap(route.copy(at = route.at + 1)) }
                // A name that an earlier answer already covered has nothing left to ask.
                if (lines.isEmpty()) LaunchedEffect(route) { next() }
                else Sorting(here, reader, name, lines, route.at to route.names.size, saving, problem, padding, ::back, next) { save(it, next) }
            }
            is StatementRoute.Regroup -> line(route.line)?.let { each ->
                Sorting(here, reader, each.title(), listOf(each), null, saving, problem, padding, ::back, {}) { save(it, ::back) }
            } ?: LaunchedEffect(route) { back() }
            is StatementRoute.Month -> StatementMonthPage(here, route.key, padding, ::back, { swap(StatementRoute.Month(it)) }, ::go)
            is StatementRoute.Street -> StatementStreetPage(here, route.account, year, range, { range = it }, now, padding, ::back, ::go)
            is StatementRoute.Lines -> StatementLinesPage(here, route, padding, ::back, ::go)
            is StatementRoute.Line -> line(route.key)?.let { each ->
                var activityId by remember(each.key) { mutableStateOf<Long?>(null) }
                LaunchedEffect(each.key) {
                    activityId = each.row?.let { row -> try { withContext(Dispatchers.IO) { StatementActivityLinkReader(context).linkedTransactionId(row, each.accountId) } }
                        catch (e: CancellationException) { throw e } catch (_: Exception) { null } }
                }
                StatementLinePage(here, each, activityId, padding, ::back, onActivityTransactionClick) { go(StatementRoute.Regroup(each.key)) }
            } ?: LaunchedEffect(route) { back() }
            is StatementRoute.KeptApart -> here.papers.firstOrNull { it.id == route.paper }?.source?.let { KeptApartPage(it, here.accounts[it.accountId].orEmpty(), padding, ::back) }
                ?: LaunchedEffect(route) { back() }
            StatementRoute.Papers -> SavedPapersPage(here, padding, ::back, { importing = true }, { removing = it }, ::go)
            StatementRoute.Loans -> StatementLoansPage(here, padding, ::back, ::go)
            StatementRoute.Twins -> StatementTwinsPage(year, here.accounts, padding, ::back, onActivityTransactionClick)
        }
    }

    if (importing) StatementImportSheet(onDismiss = { importing = false; refreshed++ }, onChanged = { refreshed++ }, statementOnly = true)
    removing?.let { paper ->
        AlertDialog({ removing = null }, title = { Text(stringResource(R.string.stm_remove_title)) },
            text = { Text(pluralStringResource(R.plurals.stm_remove_text, paper.lines, paper.lines)) },
            dismissButton = { TextButton({ removing = null }) { Text(stringResource(R.string.stm_keep_paper)) } },
            confirmButton = { TextButton({
                removing = null
                scope.launch {
                    try {
                        if (withContext(Dispatchers.IO) { StatementActivityStore(context).deleteSavedStatement(requireNotNull(paper.batch)) }) refreshed++ else notRemoved = true
                    } catch (e: CancellationException) { throw e } catch (_: Exception) { notRemoved = true }
                }
            }) { Text(stringResource(R.string.stm_remove_yes), color = MaterialTheme.colorScheme.error) } })
    }
    if (notRemoved) AlertDialog({ notRemoved = false }, title = { Text(stringResource(R.string.stm_not_removed)) }, text = { Text(stringResource(R.string.stm_not_removed_line)) },
        confirmButton = { TextButton({ notRemoved = false }) { Text(stringResource(R.string.stm_ok)) } })
}

@Composable
private fun Sorting(shelf: StatementShelf, reader: StatementShelfReader, name: String, lines: List<StatementLine>, progress: Pair<Int, Int>?, saving: Boolean, problem: Boolean,
    padding: PaddingValues, onBack: () -> Unit, onSkip: () -> Unit, onSave: (SortAnswer) -> Unit) {
    var match by remember(lines.map { it.key }) { mutableStateOf<Pair<StatementLine, StatementCrossCategoryRepository.Preview>?>(null) }
    SortNamePage(shelf, name, lines, progress, saving, if (problem) stringResource(R.string.stm_not_saved) else null, { asked, category ->
        match = try { withContext(Dispatchers.IO) { reader.activityMatch(asked, category) } } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        match?.let { it.first to it.second.activityMatches }
    }, { asked -> match?.takeIf { it.first.key == asked.key }?.second?.activityTransactionId }, padding, onBack, onSkip, onSave)
}

/** A bank paper that printed too little to be proved. Its lines can be read, and stay out of every total. */
@Composable
internal fun KeptApartPage(source: StatementBankArchiveStore.Source, account: String, padding: PaddingValues, onBack: () -> Unit) {
    val context = LocalContext.current
    val hidden by balanceMaskState()
    var legs by remember(source.id) { mutableStateOf<List<StatementBankArchiveStore.Leg>?>(null) }
    var failed by remember(source.id) { mutableStateOf(false) }
    LaunchedEffect(source.id) {
        try { legs = withContext(Dispatchers.IO) { StatementBankArchiveStore(context).limitedLegsFor(source.id) } }
        catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true }
    }
    // The amounts are shown only while the saved lines still add up to what the paper printed.
    val agrees = remember(legs) { legs?.let { rows -> StatementLimitedDashboardPolicy.project(source.id, source.rows, source.moneyInMinor, source.moneyOutMinor,
        rows.map { StatementGrandTotalReconciledPolicy.Row(it.sourceId, it.number, it.occurredAt, it.movementMinor) }) != null } }
    WavePage(stringResource(R.string.stm_apart_title), PlanPageHead(shortAccountName(account), pluralStringResource(R.plurals.stm_lines, source.rows, source.rows),
        stringResource(R.string.stm_apart_head)), padding, onBack, null, {}, "limited-bank-dashboard", barActions = { HideAmountsButton() }) {
        item(key = "why") { SoftCard { WarnMark(); CardWords(stringResource(R.string.stm_apart_why), stringResource(R.string.stm_apart_why_line)) } }
        when {
            failed -> item(key = "failed") { ProfileHint(stringResource(R.string.stm_not_opened), Icons.Rounded.PriorityHigh) }
            agrees == null -> item(key = "loading") { CircularProgressIndicator() }
            agrees -> item(key = "totals") { MoneyInOut(shownMoney(source.moneyInMinor, hidden), shownMoney(source.moneyOutMinor, hidden)) }
            else -> item(key = "held") { ProfileHint(stringResource(R.string.stm_apart_held), Icons.Rounded.PriorityHigh) }
        }
        items(legs.orEmpty().size, key = { "leg:$it" }) { index ->
            val leg = legs.orEmpty()[index]
            PlanFactRow(stringResource(R.string.stm_date_group, planDate(leg.occurredAt, "d MMM yyyy"), statementName(leg.description)),
                if (hidden) PLAN_MASK else if (leg.movementMinor > 0L) "+" + KesMoneyFormat.number(leg.movementMinor) else KesMoneyFormat.number(-leg.movementMinor))
        }
    }
}
