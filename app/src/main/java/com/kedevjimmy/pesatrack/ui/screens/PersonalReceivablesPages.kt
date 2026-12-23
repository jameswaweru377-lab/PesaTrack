package com.kedevjimmy.pesatrack.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Last complete overview, kept in memory only and invalidated by ledger revision. */
class PersonalReceivablesScreenCache {
    internal var people: List<ReceivablePerson> = emptyList()
    internal var histories: Map<String, List<ReceivableEvent>> = emptyMap()
    internal var revision: Long = -1L
}

/** What was lent and what came back, from records that still count. Null means the sum is too large to trust. */
internal data class LoanSums(val lentMinor: Long, val backMinor: Long) {
    val share: Float get() = if (lentMinor <= 0L) 0f else (backMinor.toDouble() / lentMinor).toFloat().coerceIn(0f, 1f)
}

internal fun loanSums(events: List<ReceivableEvent>): LoanSums? {
    fun sum(kind: String) = CheckedMoney.orNull { CheckedMoney.sum(events.asSequence().filter { it.active && it.kind == kind }.map { it.amountMinor }) }
    return LoanSums(sum(PersonalReceivableStore.LENT) ?: return null, sum(PersonalReceivableStore.REPAID) ?: return null)
}

internal fun firstName(name: String): String = name.trim().substringBefore(' ')

/** Local-only personal receivables. Money the person owes stays on the other side of Debts. */
@Composable
fun PersonalReceivablesScreen(
    scaffoldPadding: PaddingValues,
    onLiabilities: () -> Unit,
    onBack: () -> Unit = onLiabilities,
    stateCache: PersonalReceivablesScreenCache? = null
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        com.kedevjimmy.pesatrack.planning.SmartNoticePreferences(context).completeDiscovery()
        withContext(Dispatchers.IO) {
            runCatching { com.kedevjimmy.pesatrack.planning.SmartNoticeCoordinator.check(context, allowPost = false) }
        }
    }
    val store = remember { PersonalReceivableStore(context) }
    val revision by LedgerUpdateBus.state.collectAsState()
    val cached = remember(stateCache) { stateCache?.takeIf { it.revision >= 0L } }
    var people by remember { mutableStateOf(cached?.people.orEmpty()) }
    var histories by remember { mutableStateOf(cached?.histories.orEmpty()) }
    var loadedRevision by remember { mutableLongStateOf(cached?.revision ?: -1L) }
    var loaded by remember { mutableStateOf(cached != null) }
    var error by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var personId by rememberSaveable { mutableStateOf<String?>(null) }
    var createKind by rememberSaveable { mutableStateOf<String?>(null) }
    var finding by rememberSaveable { mutableStateOf(false) }
    var removing by remember { mutableStateOf<ReceivableEvent?>(null) }

    LaunchedEffect(revision.revision, retry) {
        // Coming back at the same revision needs no database work.
        if (loaded && loadedRevision == revision.revision && retry == 0) return@LaunchedEffect
        val reading = revision.revision
        error = false
        try {
            val (nextPeople, nextHistories) = withContext(Dispatchers.IO) {
                val found = traceFinancialRead("receivables.people") { store.people() }
                found to traceFinancialRead("receivables.history") { found.associate { it.id to store.events(it.id) } }
            }
            people = nextPeople
            histories = nextHistories
            loadedRevision = reading
            loaded = true
            stateCache?.apply { this.people = nextPeople; this.histories = nextHistories; this.revision = reading }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = true
        }
    }
    val person = people.firstOrNull { it.id == personId }
    BackHandler(person != null) { personId = null }
    if (person == null) OwedToMePage(scaffoldPadding, people, histories, loaded, error, { retry++ }, onBack, onLiabilities,
        onPerson = { personId = it }, onFind = { finding = true }, onAdd = { createKind = PersonalReceivableStore.LENT })
    else OnePersonPage(scaffoldPadding, person, histories[person.id].orEmpty(), error, { retry++ }, { personId = null },
        onRecord = { createKind = it }, onFind = { finding = true }, onRemove = { removing = it })

    if (finding) ReceivableHistoryReview(personId, person?.name.orEmpty(), person?.phone, onDismiss = { finding = false },
        onSaved = { id -> finding = false; personId = id; retry++ })
    createKind?.let { kind ->
        ReceivableEntryDialog(people = people, initialPersonId = personId, kind = kind, linkedTransaction = null,
            onDismiss = { createKind = null }, onSaved = { createKind = null; retry++ })
    }
    removing?.let { event -> RemoveLoanRecordDialog(event, store, { removing = null }) { removing = null; retry++ } }
}

@Composable
private fun LoanReadFailed(onRetry: () -> Unit) = Column {
    Text(stringResource(R.string.owed_failed), color = MaterialTheme.colorScheme.error)
    TextButton(onRetry) { Text(stringResource(R.string.planning_again)) }
}

@Composable
private fun OwedToMePage(padding: PaddingValues, people: List<ReceivablePerson>, histories: Map<String, List<ReceivableEvent>>, loaded: Boolean,
    error: Boolean, onRetry: () -> Unit, onBack: () -> Unit, onIowe: () -> Unit, onPerson: (String) -> Unit, onFind: () -> Unit, onAdd: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val totals = remember(people) { owedTotals(people) }
    val (back, open) = people.partition { it.outstandingMinor == 0L }
    val label = stringResource(R.string.acc_owed)
    val unsure = if (totals.unsure > 0) pluralStringResource(R.plurals.owed_unsure, totals.unsure, totals.unsure) else null
    val head = when {
        !loaded -> PlanPageHead(label, stringResource(R.string.debts_not_read), "")
        open.isEmpty() -> PlanPageHead(label, stringResource(R.string.owed_none), if (back.isEmpty()) "" else stringResource(R.string.owed_all_back))
        totals.knownMinor == null -> PlanPageHead(label, stringResource(R.string.debts_unsure), unsure.orEmpty())
        else -> PlanPageHead(label, KesMoneyFormat.amount(totals.knownMinor),
            listOfNotNull(pluralStringResource(R.plurals.owed_people, totals.people, totals.people) + ".", unsure).joinToString(" "))
    }
    WavePage(stringResource(R.string.plan_debts), head, padding, onBack, stringResource(R.string.owed_add), onAdd, "owed-list") {
        item { DebtDirectionSelector(owedToMe = true, onIowe = onIowe, onOwedToMe = {}) }
        if (error) item { LoanReadFailed(onRetry) }
        if (!loaded && !error) item {
            Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), Arrangement.Center, Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.owed_loading), color = scheme.onSurfaceVariant)
            }
        }
        if (loaded && people.isEmpty()) item { Text(stringResource(R.string.owed_none_help), color = scheme.onSurfaceVariant) }
        items(open, key = { it.id }) { person -> OwedPersonRow(person, histories[person.id].orEmpty()) { onPerson(person.id) } }
        item { PlanLinkRow(stringResource(R.string.owed_find), stringResource(R.string.owed_find_line), onFind) }
        if (back.isNotEmpty()) {
            item { PlanPageHeading(stringResource(R.string.owed_back)) }
            items(back, key = { it.id }) { person -> OwedPersonRow(person, histories[person.id].orEmpty()) { onPerson(person.id) } }
        }
        item { SwahiliSaying(R.string.saying_lend, R.string.saying_lend_meaning) }
    }
}

/** A made-up face, the same one each time for the same person. */
@Composable
private fun OwedFace(personId: String, modifier: Modifier = Modifier) = Image(painterResource(when (Math.floorMod(personId.hashCode(), 3)) {
    0 -> R.drawable.accounts_face_1
    1 -> R.drawable.accounts_face_2
    else -> R.drawable.accounts_face_3
}), null, modifier.clip(CircleShape))

@Composable
private fun OwedPersonRow(person: ReceivablePerson, events: List<ReceivableEvent>, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val sums = loanSums(events)
    val left = person.outstandingMinor
    val lent = events.filter { it.active && it.kind == PersonalReceivableStore.LENT }.minByOrNull { it.occurredAt }
    val repaid = events.filter { it.active && it.kind == PersonalReceivableStore.REPAID }.maxByOrNull { it.occurredAt }
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).heightIn(min = PesaDesignTokens.bottomBarHeight).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        OwedFace(person.id, Modifier.size(46.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(person.name, color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
                Text(when (left) {
                    null -> stringResource(R.string.debts_check)
                    0L -> stringResource(R.string.owed_back)
                    else -> stringResource(R.string.owed_left, KesMoneyFormat.number(left))
                }, color = if (left == null) scheme.primary else if (left == 0L) planGood() else scheme.onSurface,
                    style = type.titleSmall, fontWeight = FontWeight.Bold)
            }
            if (sums != null && sums.backMinor > 0L && left != 0L) LinearProgressIndicator({ sums.share },
                Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).clearAndSetSemantics {}, color = planGood(), trackColor = scheme.surfaceVariant,
                gapSize = 0.dp, drawStopIndicator = {})
            if (sums != null && lent != null) Text(when {
                left == null -> stringResource(R.string.owed_check)
                left == 0L && repaid != null -> stringResource(R.string.owed_back_on, KesMoneyFormat.number(sums.lentMinor), planDate(repaid.occurredAt, "d MMMM"))
                lent.sharedBill && sums.backMinor == 0L -> stringResource(R.string.owed_share_on, planDate(lent.occurredAt, "d MMMM"))
                sums.backMinor > 0L -> stringResource(R.string.owed_paid_of, KesMoneyFormat.number(sums.backMinor), KesMoneyFormat.number(sums.lentMinor))
                else -> stringResource(R.string.owed_lent_on, KesMoneyFormat.number(sums.lentMinor), planDate(lent.occurredAt, "d MMMM"))
            }, color = scheme.onSurfaceVariant, style = type.bodySmall)
        }
    }
}

@Composable
private fun OnePersonPage(padding: PaddingValues, person: ReceivablePerson, events: List<ReceivableEvent>, error: Boolean, onRetry: () -> Unit,
    onBack: () -> Unit, onRecord: (String) -> Unit, onFind: () -> Unit, onRemove: (ReceivableEvent) -> Unit) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val first = firstName(person.name)
    val sums = loanSums(events)
    val left = person.outstandingMinor
    // Names of linked payments are a help, not a condition for showing the loan.
    val links by produceState(emptyMap<Long, ReceivableActivityLink>(), events) {
        value = withContext(Dispatchers.IO) { runCatching { loadReceivableActivityLinks(context) }.getOrDefault(emptyMap()) }
    }
    WavePage(person.name, PlanPageHead(stringResource(if (left == 0L) R.string.owed_person_done else R.string.owed_person, first),
        when (left) {
            null -> stringResource(R.string.debts_unsure)
            else -> KesMoneyFormat.amount(left)
        }, if (sums == null || sums.lentMinor == 0L) "" else stringResource(R.string.owed_paid_of, KesMoneyFormat.number(sums.backMinor), KesMoneyFormat.number(sums.lentMinor))),
        padding, onBack, if ((left ?: 0L) > 0L) stringResource(R.string.owed_person_paid, first) else null,
        { onRecord(PersonalReceivableStore.REPAID) }, "owed-person", beside = { OwedFace(person.id, Modifier.size(64.dp)) }) {
        if (error) item { LoanReadFailed(onRetry) }
        if (left != null && left > 0L) item(key = "remind") { ReminderCard(person, first, left) }
        item { PlanPageHeading(stringResource(R.string.owed_what_happened)) }
        itemsIndexed(events, key = { _, event -> event.id }) { index, event ->
            LoanStep(event, event.transactionId?.let { links[it] }, index == 0, index == events.lastIndex) { onRemove(event) }
        }
        item(key = "links") {
            Column {
                PlanLinkRow(stringResource(R.string.owed_lent_more, first), stringResource(R.string.owed_lent_more_line)) { onRecord(PersonalReceivableStore.LENT) }
                HorizontalDivider(color = scheme.outlineVariant)
                PlanLinkRow(stringResource(R.string.owed_find), stringResource(R.string.owed_find_person_line), onFind)
            }
        }
    }
}

/** One loan or repayment on the line from first to last. */
@Composable
private fun LoanStep(event: ReceivableEvent, link: ReceivableActivityLink?, first: Boolean, last: Boolean, onRemove: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val lent = event.kind == PersonalReceivableStore.LENT
    val dot = if (!event.active) scheme.outline else if (lent) scheme.primary else planGood()
    val line = scheme.outlineVariant
    Row(Modifier.fillMaxWidth().drawBehind {
        val x = 8.dp.toPx()
        val y = 26.dp.toPx()
        drawLine(line, Offset(x, if (first) y else 0f), Offset(x, if (last) y else size.height), 2.dp.toPx())
        drawCircle(dot, 7.dp.toPx(), Offset(x, y))
    }.padding(start = 30.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(if (lent) R.string.owed_you_lent else R.string.owed_paid_you), color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
            Text(planDate(event.occurredAt, "d MMMM yyyy"), color = scheme.onSurfaceVariant, style = type.bodySmall)
            Text(when {
                !event.active -> stringResource(R.string.owed_changed)
                event.transactionId == null -> stringResource(R.string.owed_by_hand)
                else -> listOfNotNull(stringResource(R.string.owed_from_payment), link?.sourceCategory).joinToString(". ")
            }, color = if (event.active) scheme.onSurfaceVariant else scheme.error, style = type.bodySmall)
            link?.billSummary?.let { Text(it, color = scheme.onSurfaceVariant, style = type.bodySmall) }
            event.memo?.takeIf { it.isNotBlank() }?.let { Text(it, color = scheme.onSurfaceVariant, style = type.bodySmall) }
        }
        Text(KesMoneyFormat.number(event.amountMinor), color = if (lent) scheme.onSurface else planGood(), style = type.titleSmall, fontWeight = FontWeight.Bold)
        IconButton(onRemove) { Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.owed_remove_record), tint = scheme.onSurfaceVariant) }
    }
}

/** The words are ready, and the person reads and sends them from their own messages app. */
@Composable
private fun ReminderCard(person: ReceivablePerson, first: String, leftMinor: Long) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val message = stringResource(R.string.owed_remind_text, first, KesMoneyFormat.number(leftMinor))
    var failed by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxWidth(), color = scheme.surfaceVariant, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(PesaDesignTokens.cardContentPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.owed_remind, first), color = scheme.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(message, Modifier.fillMaxWidth().background(scheme.background, MaterialTheme.shapes.medium).padding(14.dp), color = scheme.onSurface)
            FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.owed_remind_self), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                TextButton({ failed = !openReminder(context, person.phone, message) }) { Text(stringResource(R.string.owed_remind_open), fontWeight = FontWeight.Bold) }
            }
            if (failed) Text(stringResource(R.string.owed_remind_failed), color = scheme.error)
        }
    }
}

/** Fills in a message and stops there. PesaTrack has no permission to send one. */
internal fun reminderIntent(phone: String?, message: String): Intent =
    Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", phone.orEmpty(), null)).putExtra("sms_body", message)

private fun openReminder(context: Context, phone: String?, message: String): Boolean = try {
    context.startActivity(reminderIntent(phone, message))
    true
} catch (_: ActivityNotFoundException) {
    false
}

@Composable
private fun RemoveLoanRecordDialog(event: ReceivableEvent, store: PersonalReceivableStore, onDismiss: () -> Unit, onRemoved: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember(event.id) { mutableStateOf(false) }
    var failed by remember(event.id) { mutableStateOf(false) }
    AlertDialog({ if (!busy) onDismiss() }, title = { Text(stringResource(R.string.owed_remove_title)) },
        text = {
            Column {
                Text(stringResource(R.string.owed_remove_body))
                if (failed) Text(stringResource(R.string.owed_remove_failed), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton({
                busy = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { store.removeEvent(event.id) }
                        onRemoved()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failed = true
                    } finally {
                        busy = false
                    }
                }
            }, enabled = !busy) { Text(stringResource(R.string.acc_remove)) }
        },
        dismissButton = { TextButton(onDismiss, enabled = !busy) { Text(stringResource(R.string.acc_cancel)) } })
}
