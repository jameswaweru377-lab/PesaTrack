package com.kedevjimmy.pesatrack.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.data.local.StatementActivityLinkReader
import com.kedevjimmy.pesatrack.data.local.StatementActivityStore
import com.kedevjimmy.pesatrack.data.local.StatementBankArchiveStore
import com.kedevjimmy.pesatrack.data.local.StatementMatchDecisionStore
import com.kedevjimmy.pesatrack.data.local.StatementPaper
import com.kedevjimmy.pesatrack.data.local.StatementShelf
import com.kedevjimmy.pesatrack.data.local.StatementShelfReader
import com.kedevjimmy.pesatrack.data.local.StatementUndo
import com.kedevjimmy.pesatrack.data.local.TransferReconciliationStore
import com.kedevjimmy.pesatrack.domain.everyday.StatementLine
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
    var sorting by remember { mutableStateOf<SortAnswer?>(null) }
    var problem by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<SavedNote?>(null) }
    var undoFailed by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<StatementPaper?>(null) }
    var notRemoved by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf(false) }
    var range by remember { mutableStateOf(StatementRange.SIX_MONTHS) }
    var chosenYear by remember { mutableStateOf<Int?>(null) }
    fun showRange(next: StatementRange) { range = next; if (next == StatementRange.ALL) chosenYear = null }
    fun showYear(next: Int) { chosenYear = next; range = StatementRange.YEAR }
    val stack = remember { mutableStateListOf<StatementRoute>(StatementRoute.Shelf) }
    val places = rememberSaveableStateHolder()
    val now = remember { Calendar.getInstance(LedgerClock.zone).let { StatementShelfPolicy.key(it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1) } }

    LaunchedEffect(refreshed, revision.revision) {
        try { shelf = withContext(Dispatchers.IO) { reader.read() }; failed = false }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
    }
    val year = chosenYear ?: shelf?.months?.maxOfOrNull { it.key }?.take(4)?.toInt() ?: now.take(4).toInt()
    // Only the first page shows this, and it is slow to work out, so it never runs while names are being sorted.
    val atShelf = stack.size == 1
    LaunchedEffect(shelf, year, atShelf) {
        if (!atShelf) return@LaunchedEffect
        pending = if (shelf?.papers.isNullOrEmpty()) false else try {
            withContext(Dispatchers.IO) { twinQuestions(StatementMatchDecisionStore(context).read(year), TransferReconciliationStore(context).read(year)).any { it.answer == null } }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
    }

    fun place(route: StatementRoute) = "${stack.size}:${route.hashCode()}"
    fun go(route: StatementRoute) { problem = false; saved = null; stack.add(route) }
    fun swap(route: StatementRoute) { problem = false; saved = null; places.removeState(place(stack.last())); stack[stack.lastIndex] = route }
    fun back() {
        problem = false; saved = null
        if (stack.size == 1) onDismiss() else { places.removeState(place(stack.last())); stack.removeAt(stack.lastIndex) }
    }
    BackHandler(stack.size > 1) { back() }
    fun change(work: () -> SavedNote?) {
        if (saving) return
        saving = true; problem = false; undoFailed = false
        scope.launch {
            try {
                // What the page says was saved is read back from the phone, never assumed.
                val (note, read) = withContext(Dispatchers.IO) { work() to reader.read() }
                saved = note; shelf = read
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { if (saved == null) problem = true else undoFailed = true; refreshed++ }
            finally { saving = false; sorting = null }
        }
    }
    fun save(answer: SortAnswer) {
        if (saving) return
        saved = null; sorting = answer
        change {
            val before = reader.sort(answer.lines, answer.categoryId, answer.remember, answer.inActivity)
            if (answer.inActivity != null) LedgerUpdateBus.notifyChanged()
            // An answer that Activity followed cannot be taken back from here.
            SavedNote(answer.lines.size, answer.categoryId, before.takeIf { answer.inActivity == null })
        }
    }

    val here = shelf
    val route = stack.last()
    if (here == null) WavePage(stringResource(R.string.stm_title), PlanPageHead("", "", stringResource(if (failed) R.string.stm_not_opened else R.string.stm_opening)), padding, onDismiss,
        if (failed) stringResource(R.string.stm_try_again) else null, { refreshed++ }, "statement-shelf") {
        if (!failed) item { CircularProgressIndicator() }
    } else places.SaveableStateProvider(place(route)) {
        val line = { key: String -> here.lines.firstOrNull { it.key == key } }
        val match: suspend (List<StatementLine>, String) -> Triple<StatementLine, Long, Int>? = { asked, category ->
            try { withContext(Dispatchers.IO) { reader.activityMatch(asked, category) }?.let { (each, found) -> Triple(each, found.activityTransactionId, found.activityMatches) } }
            catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        }
        when (route) {
            StatementRoute.Shelf -> StatementShelfPage(here, year, ::showYear, range, ::showRange, now, pending.takeIf { here.papers.isNotEmpty() }, padding, onDismiss, { importing = true }, ::go)
            is StatementRoute.Bank -> StatementBankPage(here, route.account, year, ::showYear, range, ::showRange, now, padding, ::back, { importing = true }, ::go)
            is StatementRoute.Went -> StatementWentPage(here, route, year, range, ::showRange, padding, ::back, ::go)
            is StatementRoute.Name -> StatementNamePage(here, route.names[route.at], null, saving, problem, match, padding, ::back,
                if (route.at == route.names.lastIndex) null else ({ swap(route.copy(at = route.at + 1)) }), ::go, sorting?.categoryId, ::save)
            is StatementRoute.Regroup -> line(route.line)?.let { each ->
                StatementNamePage(here, each.title(), each, saving, problem, match, padding, ::back, null, ::go, sorting?.categoryId, ::save)
            } ?: LaunchedEffect(route) { back() }
            is StatementRoute.Month -> StatementMonthPage(here, route.key, padding, ::back, { swap(StatementRoute.Month(it)) }, ::go)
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

    val group = @Composable { id: String -> if (id == "TRANSFER") stringResource(R.string.stm_my_account) else here?.labels?.get(id).orEmpty() }
    val note = saved
    if (saving || note != null) Box(Modifier.fillMaxSize()) {
        // Clear of the button under the page.
        val place = Modifier.align(Alignment.BottomCenter).padding(bottom = padding.calculateBottomPadding() + 78.dp)
        if (saving) WorkingNote(sorting?.let { pluralStringResource(R.plurals.stm_sorting, it.lines.size, it.lines.size, group(it.categoryId)) } ?: stringResource(R.string.stm_undoing), place)
        else if (note != null) LearntNote(pluralStringResource(R.plurals.stm_saved_as, note.lines, note.lines, group(note.categoryId)), null, undoFailed, place, { saved = null; undoFailed = false },
            note.undo?.let { before -> { change { reader.undo(before); null } } })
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

/** What was just saved, and how it was before. */
private class SavedNote(val lines: Int, val categoryId: String, val undo: StatementUndo?)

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
