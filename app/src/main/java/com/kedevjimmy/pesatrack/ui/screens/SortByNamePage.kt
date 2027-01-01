package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.learning.nameClue
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.ReviewState
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One name on the list. [payments] is empty when it needs a question of its own, such as money in. */
internal data class SortName(val group: ReviewGroup, val payments: List<StoredTransaction>, val guess: String?, val canRemember: Boolean)

/** Most payments first, so the fewest taps clear the most. */
internal fun readSortNames(context: Context): List<SortName> {
    val store = TransactionStore.get(context)
    val categories = CategoryStore.get(context)
    val spending = categories.activityCategories().filter { it.kind == CategoryKind.EXPENSE }.map { it.id }
    return store.reviewQuestions().map { group ->
        val rows = group.ids.chunked(50).flatMap { store.getByIds(it).values }.sortedByDescending { it.occurredAtEpochMs }
        val together = rows.isNotEmpty() && rows.size == group.ids.size && rows.all {
            it.isNotSorted() && it.direction == MoneyDirection.EXPENSE.name && it.reviewState != ReviewState.NEEDS_REVIEW.name &&
                !it.isUnansweredGap && it.cycleCandidateReason == null
        }
        if (!together) return@map SortName(group, emptyList(), null, false)
        val learned = runCatching { PersonalLearningStore.get(context).suggestionFor(rows.first())?.categoryId }.getOrNull()
        SortName(group, rows, (learned ?: nameClue(group.label)?.name)?.takeIf { it in spending },
            offersCategoryMemory(rows.first(), TransactionCategory.TRANSPORT.name, MoneyDirection.EXPENSE))
    }.sortedWith(compareByDescending<SortName> { it.group.transactionCount }.thenByDescending { it.group.totalMinor })
}

private val usualGroups = listOf(TransactionCategory.TRANSPORT, TransactionCategory.FAMILY, TransactionCategory.EATING_OUT,
    TransactionCategory.GROCERIES, TransactionCategory.RENT, TransactionCategory.SHOPPING, TransactionCategory.HEALTH).map { it.name }

/** Sorting by who was paid: one answer files every payment to that name. Anything else is asked one at a time. */
@Composable
fun SortByNamePage(scaffoldPadding: PaddingValues, onBack: () -> Unit, onTransactionClick: (Long) -> Unit, onOtherChecks: () -> Unit) {
    var oneByOne by rememberSaveable { mutableStateOf<String?>(null) }
    oneByOne?.let { key ->
        BackHandler { oneByOne = null }
        ReviewQuestionScreen(scaffoldPadding, { oneByOne = null }, onTransactionClick, onOtherChecks, startKey = key)
        return
    }
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val ledger by LedgerUpdateBus.state.collectAsState()
    val sort = remember { SlideToSort() }
    var names by remember { mutableStateOf<List<SortName>?>(null) }
    var open by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val hidden by balanceMaskState()
    val labels = remember(ledger.revision) { CategoryStore.get(context).activityCategories().associate { it.id to it.label } }
    LaunchedEffect(ledger.revision) {
        names = try { withContext(Dispatchers.IO) { readSortNames(context) } }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { failed = true; names.orEmpty() }
    }
    fun file(name: SortName, category: String, remember: Boolean) {
        if (busy) return
        busy = true; failed = false
        scope.launch {
            try {
                val done = withContext(Dispatchers.IO) {
                    TransactionCategoryDecisions(context).sortTogether(name.group.ids, category, remember && name.canRemember)
                }
                open = null
                sort.done = Sorted(name.group.representativeTransactionId, name.group.label, labels[category].orEmpty(),
                    done.undo.changed - 1, done.onlyThis, done.undo)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { failed = true }
            finally { busy = false }
        }
    }
    @Composable fun amount(minor: Long) = if (hidden) PLAN_MASK else KesMoneyFormat.number(minor)
    val list = names.orEmpty()
    val top = list.take(10).sumOf { it.group.transactionCount }
    val head = PlanPageHead("", if (names == null) "" else stringResource(R.string.name_left, list.sumOf { it.group.transactionCount }),
        when {
            list.size > 10 -> stringResource(R.string.name_top, list.size, 10, top)
            list.isNotEmpty() -> stringResource(R.string.name_names, list.size)
            else -> ""
        })
    SlideToSortArea(sort, Modifier.fillMaxSize()) {
        ProfilePage(stringResource(R.string.name_title), scaffoldPadding, onBack, head) {
            if (failed) item(key = "failed") { ProfileHint(stringResource(R.string.name_failed), Icons.Rounded.PriorityHigh) }
            if (names == null) item(key = "loading") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            else if (list.isEmpty()) item(key = "none") {
                Column {
                    PlanPageHeading(stringResource(R.string.name_done))
                    TextButton(onOtherChecks) { Text(stringResource(R.string.review_other_checks)) }
                }
            }
            items(list, key = { it.group.key }) { name ->
                NameCard(name, amount(name.group.totalMinor), labels, !busy,
                    onOpen = { if (name.payments.isEmpty()) oneByOne = name.group.key else open = name.group.key },
                    onFile = { file(name, it, true) })
            }
        }
    }
    list.firstOrNull { it.group.key == open }?.let { name ->
        NameSheet(name, amount(name.group.totalMinor), labels, hidden, busy, failed, onDismiss = { open = null },
            onOneByOne = { open = null; oneByOne = name.group.key }) { category, remember -> file(name, category, remember) }
    }
}

@Composable
private fun NameCard(name: SortName, total: String, labels: Map<String, String>, enabled: Boolean, onOpen: () -> Unit, onFile: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Surface(onOpen, Modifier.fillMaxWidth(), enabled, MaterialTheme.shapes.large, scheme.surfaceVariant) {
        Column(Modifier.padding(PesaDesignTokens.cardContentPadding), Arrangement.spacedBy(2.dp)) {
            FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(name.group.label, Modifier.padding(end = 8.dp), scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
                Text(total, color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
            }
            Text(stringResource(R.string.name_count, name.group.transactionCount), color = scheme.onSurfaceVariant, style = type.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val guess = name.guess
                if (name.payments.isEmpty()) AssistChip(onOpen, { Text(stringResource(R.string.name_answer)) }, enabled = enabled)
                else if (guess != null) {
                    Button({ onFile(guess) }, enabled = enabled) { Text(stringResource(R.string.name_guess, labels[guess].orEmpty())) }
                    TextButton(onOpen, enabled = enabled) { Text(stringResource(R.string.name_else)) }
                } else {
                    usualGroups.take(2).filter { it in labels }.forEach { id -> AssistChip({ onFile(id) }, { Text(labels.getValue(id)) }, enabled = enabled) }
                    AssistChip(onOpen, { Text(stringResource(R.string.name_choose)) }, enabled = enabled)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NameSheet(name: SortName, total: String, labels: Map<String, String>, hidden: Boolean, busy: Boolean, failed: Boolean,
                      onDismiss: () -> Unit, onOneByOne: () -> Unit, onSort: (String, Boolean) -> Unit) {
    val context = LocalContext.current.applicationContext
    val scheme = MaterialTheme.colorScheme
    var chosen by remember(name.group.key) { mutableStateOf(name.guess) }
    var everything by remember(name.group.key) { mutableStateOf(false) }
    var everyGroup by remember(name.group.key) { mutableStateOf(false) }
    var keep by remember(name.group.key) { mutableStateOf(true) }
    val spending = remember { CategoryStore.get(context).activityCategories().filter { it.kind == CategoryKind.EXPENSE }.sortedBy { it.label }.map { it.id } }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = scheme.background) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 24.dp), Arrangement.spacedBy(10.dp)) {
            PlanPageHeading(name.group.label) { Text(total, fontWeight = FontWeight.Bold, color = scheme.onSurface) }
            Text(stringResource(R.string.name_count, name.group.transactionCount), color = scheme.onSurfaceVariant)
            name.payments.take(if (everything) name.payments.size else 2).forEach { row ->
                FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text(planDate(row.occurredAtEpochMs, "d MMMM, h:mm a"), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    Text(if (hidden) PLAN_MASK else KesMoneyFormat.number(row.amountMinor), color = scheme.onSurface, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (!everything && name.payments.size > 2) TextButton({ everything = true }) { Text(stringResource(R.string.name_see_all, name.payments.size)) }
            Text(stringResource(R.string.name_usual), color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            val ids = if (everyGroup) spending else (listOfNotNull(name.guess) + usualGroups).distinct().filter { it in spending }.take(7)
            ReviewTileGrid(ids.size + if (everyGroup) 0 else 1, if (planLargeText()) 2 else 4) { index, tile ->
                val id = ids.getOrNull(index)
                if (id != null) labels.getValue(id).let { GroupTile(it, categoryIconVisual(it).icon, categoryTint(it), chosen == id, !busy, tile) { chosen = id } }
                else GroupTile(stringResource(R.string.slide_all), Icons.Rounded.MoreHoriz, scheme.onSurfaceVariant, false, !busy, tile) { everyGroup = true }
            }
            if (name.canRemember) ProfileRows(ProfileItem(null, stringResource(R.string.name_next_time), "", checked = keep, enabled = !busy, onToggle = { keep = it }))
            if (failed) Text(stringResource(R.string.name_failed), color = scheme.error)
            chosen?.let { id ->
                Button({ onSort(id, keep) }, Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget), enabled = !busy) {
                    Text(stringResource(R.string.name_sort_as, name.group.transactionCount, labels[id].orEmpty()), fontWeight = FontWeight.Bold)
                }
            }
            TextButton(onOneByOne, Modifier.align(Alignment.CenterHorizontally), enabled = !busy) { Text(stringResource(R.string.name_one_by_one)) }
        }
    }
}
