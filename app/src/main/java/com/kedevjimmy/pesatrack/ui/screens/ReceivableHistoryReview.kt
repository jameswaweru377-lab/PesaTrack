package com.kedevjimmy.pesatrack.ui.screens

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.model.UserFacingError
import com.kedevjimmy.pesatrack.domain.receivables.BatchTotals
import com.kedevjimmy.pesatrack.domain.receivables.LoanPeoplePolicy
import com.kedevjimmy.pesatrack.domain.receivables.LoanPerson
import com.kedevjimmy.pesatrack.domain.receivables.ReceivableHistoryPolicy
import com.kedevjimmy.pesatrack.domain.rules.LedgerClock
import com.kedevjimmy.pesatrack.ingestion.TransactionMessageEvidenceReader
import com.kedevjimmy.pesatrack.ingestion.TransactionMessageEvidenceResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

private enum class LoanStep { PEOPLE, SENT, BACK, CHECK }
private typealias StatementMatch = StatementActivityStore.ReceivableArchiveMatch

/**
 * Finds payments that were really loans: pick the person, tick the loans, tick what came back, check, save.
 * Nothing starts ticked and nothing is written before Save. [readMessage] is null when messages are off.
 */
@Composable
internal fun ReceivableHistoryReview(
    initialPersonId: String?,
    initialName: String = "",
    initialPhone: String? = null,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit,
    readMessage: ((StoredTransaction) -> TransactionMessageEvidenceResult)? = rememberMessageReader()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { ReceivableHistoryRepository(context) }
    val journal = remember { PersonalReceivableStore(context) }
    val archive = remember { StatementActivityStore(context) }
    val revision by LedgerUpdateBus.state.collectAsState()
    val failed = stringResource(R.string.find_failed)
    val notSaved = stringResource(R.string.find_not_saved)
    val notAdded = stringResource(R.string.find_not_added)

    var step by remember { mutableStateOf(LoanStep.PEOPLE) }
    var people by remember { mutableStateOf<List<LoanPerson>?>(null) }
    var savedPeople by remember { mutableStateOf<List<ReceivablePerson>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var personKey by remember { mutableStateOf<String?>(null) }
    var personId by remember { mutableStateOf(initialPersonId) }
    var typedName by remember { mutableStateOf<String?>(null) }
    var opened by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf<List<ReceivableHistoryCandidate>?>(null) }
    var choices by remember { mutableStateOf(LoanChoices()) }
    var source by remember { mutableStateOf(ReceivableHistorySourceFilter.ALL) }
    var from by remember { mutableStateOf<Long?>(null) }
    var through by remember { mutableStateOf<Long?>(null) }
    var filtering by remember { mutableStateOf(false) }
    var openId by remember { mutableStateOf<Long?>(null) }
    var totals by remember { mutableStateOf<BatchTotals?>(null) }
    var onStatements by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var addable by remember { mutableStateOf<Map<StatementMatch, ToAdd>?>(null) }
    var ticked by remember { mutableStateOf<Set<String>>(emptySet()) }
    var notice by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val messages = remember { mutableStateMapOf<Long, TransactionMessageEvidenceResult>() }

    val person = people?.firstOrNull { it.key == personKey }
    val saved = savedPeople.firstOrNull { it.id == personId }
    val name = typedName ?: saved?.name ?: person?.name ?: ""
    val shown = remember(rows, source) { rows.orEmpty().filter {
        when (source) {
            ReceivableHistorySourceFilter.ALL -> true
            ReceivableHistorySourceFilter.MESSAGES -> it.fromMessage
            ReceivableHistorySourceFilter.STATEMENTS -> it.fromStatement
        }
    } }
    val dated = remember(person, from, through) { person?.payments.orEmpty().filter { (from ?: 0L) <= it.atMs && it.atMs <= (through ?: Long.MAX_VALUE) } }

    fun open(key: String, owner: String?) {
        personKey = key; personId = owner; typedName = null
        choices = LoanChoices(); rows = null; totals = null; error = null; notice = null
        step = LoanStep.SENT
    }
    /** The person on the list these payments belong to, when only one can be meant. */
    fun ownerOf(found: LoanPerson) = initialPersonId ?: savedPeople.filter { LoanPeoplePolicy.mayBe(found, it.name, it.phone) }.singleOrNull()?.id
    fun choose(next: LoanChoices) { choices = next; totals = null; error = null }
    fun back() {
        if (busy) return
        error = null
        when (step) {
            LoanStep.PEOPLE -> onDismiss()
            LoanStep.SENT -> { personKey = null; personId = initialPersonId; step = LoanStep.PEOPLE }
            LoanStep.BACK -> step = LoanStep.SENT
            LoanStep.CHECK -> { typedName = null; step = if (shown.any { it.row.direction == "INCOME" }) LoanStep.BACK else LoanStep.SENT }
        }
    }

    LaunchedEffect(revision.revision) {
        // A changed ledger makes the sums on the last page out of date.
        totals = null
        if (step == LoanStep.CHECK && !busy) step = LoanStep.SENT
        try {
            val (found, list) = withContext(Dispatchers.IO) { LoanPeoplePolicy.people(repository.payments()) to journal.people() }
            savedPeople = list; people = found
            if (!opened) {
                opened = true
                val owner = list.firstOrNull { it.id == initialPersonId }
                val wanted = owner?.name ?: initialName
                LoanPeoplePolicy.forSaved(found, wanted, owner?.phone ?: initialPhone)?.takeIf { query.isEmpty() }?.let { open(it.key, ownerOf(it)) } ?: run { if (query.isEmpty()) query = wanted }
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { people = people.orEmpty(); error = failed }
    }
    LaunchedEffect(dated, personId) {
        val found = person ?: return@LaunchedEffect
        try {
            val read = withContext(Dispatchers.IO) {
                repository.candidatesFor(dated.take(MAX_LOAN_ROWS).map { it.id }, personId, found.name.orEmpty(), found.phone)
            }
            // A payment that changed has to be ticked again.
            val before = rows.orEmpty().associateBy { it.row.id }
            choices = choices.only(read.filter { it.problem == null && (before[it.row.id] == null || before[it.row.id]?.row == it.row) }.mapTo(mutableSetOf()) { it.row.id })
            rows = read
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { rows = rows.orEmpty(); error = failed }
    }
    val wantedLines = if (step == LoanStep.PEOPLE) query.trim() else person?.name.orEmpty()
    suspend fun lines(start: Int) = withContext(Dispatchers.IO) { archive.searchForReceivables(wantedLines, 25, start, from, through) }
    LaunchedEffect(wantedLines, from, through, revision.revision) {
        onStatements = false
        if (wantedLines.length !in 2..100) return@LaunchedEffect
        // Typing asks once, after the last letter.
        kotlinx.coroutines.delay(300)
        try { onStatements = lines(0).rows.isNotEmpty() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { error = failed }
    }

    fun check() {
        busy = true; error = null
        scope.launch {
            try {
                totals = withContext(Dispatchers.IO) { repository.preview(personId, choices.selections(shown)) }
                step = LoanStep.CHECK
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { error = UserFacingError.message(failure, failed) }
            finally { busy = false }
        }
    }
    fun save() {
        busy = true; error = null
        scope.launch {
            try {
                onSaved(withContext(Dispatchers.IO) {
                    journal.confirmHistory(personId, name, saved?.phone ?: person?.phone, choices.selections(shown), shown.filter { it.row.id in choices.gifts }.map { it.row })
                })
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { error = UserFacingError.message(failure, notSaved) }
            finally { busy = false }
        }
    }
    fun pickDate(start: Boolean) {
        val day = Calendar.getInstance(LedgerClock.zone).apply { timeInMillis = (if (start) from else through) ?: System.currentTimeMillis() }
        DatePickerDialog(context, { _, year, month, date ->
            val at = Calendar.getInstance(LedgerClock.zone).apply {
                clear(); set(year, month, date)
                if (!start) { add(Calendar.DAY_OF_MONTH, 1); add(Calendar.MILLISECOND, -1) }
            }.timeInMillis
            if (start) { from = at; if ((through ?: at) < at) through = null } else { through = at; if ((from ?: at) > at) from = null }
        }, day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH)).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
    }
    /** Every line of theirs, and what Activity already has. On the page of one direction only that direction is asked about. */
    fun readAddable() {
        addable = null; ticked = emptySet(); adding = true; error = null
        val way = step
        scope.launch {
            try {
                val found = withContext(Dispatchers.IO) {
                    val all = ArrayList<StatementMatch>()
                    var next: Int? = 0
                    // shortcut: the newest 500 lines of one person, page through more if anybody has them
                    while (next != null && all.size < 500) archive.searchForReceivables(wantedLines, 25, next, from, through).let { all += it.rows; next = it.nextOffset }
                    // Two statements can print one payment.
                    val lines = all.filter { it.signedMinor != 0L && (way == LoanStep.PEOPLE || (it.signedMinor < 0L) == (way == LoanStep.SENT)) }
                        .distinctBy { listOf(it.accountId, it.reference, it.occurredAt, it.signedMinor, it.description) }
                    lines.zip(EverydayMoneyStore(context).previewStatementLines(lines)).associate { (line, check) -> line to ToAdd(line.key, check, line.totalsVerified) }
                }
                addable = found; ticked = found.values.toList().fresh()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { addable = emptyMap(); error = failed }
        }
    }
    val fromStatements: LazyListScope.() -> Unit = { statementLines(notice, onStatements, ::readAddable) }

    Dialog(::back, DialogProperties(usePlatformDefaultWidth = false, securePolicy = rememberCaptureAwareDialogPolicy())) {
        Surface(Modifier.fillMaxSize()) {
            when (step) {
                LoanStep.PEOPLE -> {
                    val all = people.orEmpty()
                    val owing = savedPeople.filter { (it.outstandingMinor ?: 0L) > 0L }.map { owed ->
                        LoanFace("saved:" + owed.id, owed.name, owed.lastActivityAt?.let { stringResource(R.string.find_last, planDate(it, "d MMMM")) }.orEmpty(), owed.outstandingMinor) {
                            val theirs = LoanPeoplePolicy.forSaved(all, owed.name, owed.phone)
                            if (theirs != null) open(theirs.key, owed.id) else query = owed.name
                        }
                    }
                    val face = @Composable { found: LoanPerson ->
                        val owner = ownerOf(found)
                        LoanFace(found.key, found.name ?: found.phone.orEmpty(), listOfNotNull(found.phone?.takeIf { found.name != null }?.let { "0" + it.drop(3) },
                            pluralStringResource(R.plurals.find_payments, found.payments.size, found.payments.size)).joinToString(", "),
                            savedPeople.firstOrNull { it.id == owner }?.outstandingMinor?.takeIf { it > 0L }) { open(found.key, owner) }
                    }
                    FindLoansPeople(query, { query = it; error = null }, people == null, error, if (initialPersonId == null) owing else emptyList(),
                        all.filter { found -> found.payments.count { it.sent && it.toPerson } >= 2 && owing.none { it.name.equals(found.name, true) } }.take(8).map { face(it) },
                        remember(people, query) { LoanPeoplePolicy.search(all, query).take(30) }.map { face(it) }, ::back) {
                        fromStatements()
                    }
                }
                LoanStep.SENT, LoanStep.BACK -> key(step) {
                    val sent = step == LoanStep.SENT
                    val sides = shown.partition { it.row.direction == "EXPENSE" }
                    val last = !sent || (rows != null && sides.second.isEmpty())
                    FindLoansChoose(name.ifBlank { person?.phone.orEmpty() }, sent, if (sent) sides.first else sides.second, sides.first.size to sides.second.size, choices,
                        person?.unsureIds.orEmpty(), rows == null, error, dated.size > MAX_LOAN_ROWS, readMessage == null, messages, rememberLazyListState(),
                        stringResource(if (last) R.string.find_next else R.string.find_next_back), !busy && rows != null &&
                        // Gifts alone would put somebody on the list who owes nothing.
                        (!last || choices.picked.isNotEmpty() || (personId != null && choices.size > 0)),
                        { step = if (it) LoanStep.SENT else LoanStep.BACK }, ::choose,
                        onSeen = { row -> if (row.id !in messages && readMessage != null) messages[row.id] = withContext(Dispatchers.IO) { readMessage(row) } },
                        onOpen = { openId = it.row.id }, onFilter = { filtering = true }, onNext = { if (last) check() else step = LoanStep.BACK }, onBack = ::back) {
                        fromStatements()
                    }
                }
                LoanStep.CHECK -> totals?.let { sums ->
                    val unnamed = saved == null && person?.name?.takeIf { ReceivableHistoryPolicy.normalizedPhone(it) == null } == null
                    FindLoansCheck(name, saved, if (initialPersonId != null || saved == null || (person?.phone != null && ReceivableHistoryPolicy.normalizedPhone(saved.phone) == person.phone)) null
                        else { -> personId = null; totals = null; check() }, unnamed, { typedName = it }, sums,
                        shown.mapNotNull { row -> choices.picked[row.row.id]?.let { row.row to it } }, shown.filter { it.row.id in choices.gifts }.map { it.row },
                        busy, error, name.trim().length in 2..100, ::back, ::save)
                }
            }
        }
        shown.firstOrNull { it.row.id == openId }?.let { candidate ->
            LoanPaymentSheet(candidate, choices, messages[candidate.row.id], readMessage == null, onRetry = {
                messages.remove(candidate.row.id)
                scope.launch { readMessage?.let { messages[candidate.row.id] = withContext(Dispatchers.IO) { it(candidate.row) } } }
            }, ::choose) { openId = null }
        }
        if (filtering) LoanFilterSheet(source, from, through, { value ->
            source = value
            // Only what can be seen is saved.
            choose(choices.only(rows.orEmpty().filter { value == ReceivableHistorySourceFilter.ALL || (if (value == ReceivableHistorySourceFilter.MESSAGES) it.fromMessage else it.fromStatement) }
                .mapTo(mutableSetOf()) { it.row.id }))
        }, ::pickDate, { from = null; through = null }) { filtering = false }
        if (adding) {
            val added = stringResource(R.string.find_added)
            fun leave() { if (!busy) { adding = false; error = null } }
            BackHandler(onBack = ::leave)
            Surface(Modifier.fillMaxSize()) {
                AddToActivityPage(addable?.values?.toList(), ticked, { ticked = it }, busy, error, PaddingValues(), ::leave, {
                    val chosen = addable.orEmpty().filterValues { it.key in ticked && !it.check.duplicate }
                    busy = true; error = null
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { EverydayMoneyStore(context).importStatementLines(chosen.keys.toList(), chosen.filterValues { it.check.possibleMatch }.keys) }
                            notice = added; adding = false
                        } catch (cancelled: CancellationException) { throw cancelled }
                        // What Activity holds has changed since the page was read, so it is read again.
                        catch (failure: Exception) { readAddable(); error = UserFacingError.message(failure, notAdded) }
                        finally { busy = false }
                    }
                }, { each -> withContext(Dispatchers.IO) { EverydayMoneyStore(context).lookAlikes(each.check.row) } }, listTag = "find-add")
            }
        }
    }
}

@Composable
private fun rememberMessageReader(): ((StoredTransaction) -> TransactionMessageEvidenceResult)? {
    val context = LocalContext.current.applicationContext
    return remember { if (SmsAccessConsentStore.canRead(context)) { row -> TransactionMessageEvidenceReader(context).read(row) } else null }
}

private fun LoanChoices.selections(rows: List<ReceivableHistoryCandidate>) = rows.mapNotNull { candidate ->
    picked[candidate.row.id]?.let { ReceivableHistorySelection(candidate.row, if (candidate.row.direction == "EXPENSE") PersonalReceivableStore.LENT else PersonalReceivableStore.REPAID, it) }
}

/** The way to the payments that only a saved PDF shows. Each has to be in Activity before it can be ticked as a loan. */
private fun LazyListScope.statementLines(notice: String?, there: Boolean, onOpen: () -> Unit) {
    if (notice != null) item(key = "notice") { Text(notice, color = MaterialTheme.colorScheme.onSurface) }
    if (there) item(key = "statements") {
        SoftCard(onClick = onOpen) {
            Icon(Icons.Rounded.Description, null, tint = MaterialTheme.colorScheme.primary)
            CardWords(stringResource(R.string.find_statements), stringResource(R.string.find_statements_line))
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
