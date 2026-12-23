package com.kedevjimmy.pesatrack.ui.screens

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.CategoryKind
import com.kedevjimmy.pesatrack.data.local.CategoryStore
import com.kedevjimmy.pesatrack.data.local.PersonalLearningStore
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.data.local.RememberCategoryRepository
import com.kedevjimmy.pesatrack.data.local.SortUndo
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The payment being asked about, and the last answer while it can still be undone. */
@Stable
internal class SlideToSort {
    var asked by mutableStateOf<Pair<StoredTransaction, String>?>(null)
    var done by mutableStateOf<Sorted?>(null)
}

internal data class Sorted(val id: Long, val name: String, val group: String, val others: Int, val onlyThis: Boolean, val undo: SortUndo)

private data class SortChoices(val groups: List<Pair<String, String>>, val quick: List<String>, val others: Int?, val split: Boolean)

private fun readChoices(context: Context, item: StoredTransaction): SortChoices {
    val groups = CategoryStore.get(context).activityCategories().filter { it.kind == CategoryKind.EXPENSE }.map { it.id to it.label }
    val memory = groups.any { offersCategoryMemory(item, it.first, MoneyDirection.EXPENSE) }
    return SortChoices(groups,
        slideTileIds(PersonalLearningStore.get(context).suggestionFor(item)?.categoryId, CategoryStore.get(context).canonicalId(item.category), groups.map { it.first }),
        if (memory) RememberCategoryRepository(context).matchingCount(item) else null,
        PesaTrackDatabase.get(context).readableDatabase.rawQuery("SELECT 1 FROM transaction_allocations WHERE transaction_id = ? LIMIT 1",
            arrayOf(item.id.toString())).use { it.moveToFirst() })
}

private val slideTiles =
    listOf(TransactionCategory.SHOPPING, TransactionCategory.GROCERIES, TransactionCategory.EATING_OUT, TransactionCategory.TRANSPORT,
        TransactionCategory.FAMILY, TransactionCategory.RENT, TransactionCategory.ELECTRICITY, TransactionCategory.PHONE_AND_DATA).map { it.name }

/** What PesaTrack learned for this name first, then everyday groups. The group it already has is left out. */
internal fun slideTileIds(learned: String?, now: String, available: List<String>): List<String> =
    (listOfNotNull(learned) + slideTiles).distinct().filter { it in available && it != now }.take(7)

/** Slides either way to ask what the payment was for. Let go early and it slides back. Nothing is ever deleted. */
@Composable
internal fun SlideRow(enabled: Boolean, nudge: Boolean, onSlide: () -> Unit, content: @Composable (Modifier) -> Unit) {
    val wide = Modifier.edgeToEdge(PesaDesignTokens.screenHorizontalPadding)
    if (!enabled) return Box(wide) { content(Modifier) }
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val far = with(LocalDensity.current) { 96.dp.toPx() }
    val slide by rememberUpdatedState(onSlide)
    val label = stringResource(R.string.slide_sort)
    if (nudge) LaunchedEffect(Unit) { delay(600); offset.animateTo(far * 0.6f); delay(500); offset.animateTo(0f) }
    Box(wide.fillMaxWidth()) {
        val open by remember { derivedStateOf { offset.value != 0f } }
        val toRight by remember { derivedStateOf { offset.value > 0f } }
        if (open) Row(Modifier.matchParentSize().background(if (isWaveDark()) PesaDesignTokens.towerDeep else PesaDesignTokens.waveOpening)
            .padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp, if (toRight) Alignment.Start else Alignment.End), Alignment.CenterVertically) {
            Image(painterResource(R.drawable.payment_shilling), null, Modifier.size(44.dp))
            Column {
                Text(stringResource(R.string.slide_panga), color = PesaDesignTokens.waveOnHeader, maxLines = 1,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                if (!planLargeText()) Text(label, color = PesaDesignTokens.waveOnHeader, maxLines = 1, style = MaterialTheme.typography.labelMedium)
            }
        }
        content(Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }
            .semantics { customActions = listOf(CustomAccessibilityAction(label) { slide(); true }) }
            .draggable(rememberDraggableState { moved -> scope.launch { offset.snapTo((offset.value + moved).coerceIn(-far * 1.6f, far * 1.6f)) } },
                Orientation.Horizontal, onDragStopped = {
                    if (abs(offset.value) >= far) slide()
                    offset.animateTo(0f)
                }))
    }
}

/** Holds the payments, with the question and the note over them. */
@Composable
internal fun SlideToSortArea(sort: SlideToSort, modifier: Modifier, content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var undoFailed by remember { mutableStateOf(false) }
    Box(modifier) {
        content()
        val done = sort.done
        if (done != null) SortedNote(done, undoFailed, Modifier.align(Alignment.BottomCenter), { sort.done = null; undoFailed = false }) {
            scope.launch {
                val undone = try { withContext(Dispatchers.IO) { done.undo.undo(context) } }
                    catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { false }
                if (undone) sort.done = null else undoFailed = true
            }
        }
    }
    sort.asked?.let { (item, name) ->
        SortSheet(item, name, { sort.asked = null }) { sort.asked = null; undoFailed = false; sort.done = it }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SortSheet(item: StoredTransaction, name: String, onDismiss: () -> Unit, onSorted: (Sorted) -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val hidden by balanceMaskState()
    var choices by remember(item.id) { mutableStateOf<SortChoices?>(null) }
    var failed by remember(item.id) { mutableStateOf(false) }
    var busy by remember(item.id) { mutableStateOf(false) }
    var all by remember(item.id) { mutableStateOf(false) }
    var keep by remember(item.id) { mutableStateOf(true) }
    LaunchedEffect(item.id) {
        try { choices = withContext(Dispatchers.IO) { readChoices(context, item) } }
        catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { failed = true }
    }
    val ownAccount = stringResource(R.string.slide_my_account)
    fun save(id: String, label: String) {
        if (busy) return
        busy = true
        scope.launch {
            val saved = try { withContext(Dispatchers.IO) { TransactionCategoryDecisions(context).sortOne(item.id, id, keep) } }
                catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { null }
            busy = false
            if (saved == null) failed = true
            else onSorted(Sorted(item.id, name, label, saved.undo.changed - 1, saved.onlyThis && choices?.others != null, saved.undo))
        }
    }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = scheme.background) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
            PlanPageHeading(stringResource(R.string.det_what_for))
            Text(stringResource(R.string.slide_payment_line, name, planDate(item.occurredAtEpochMs, "h:mm a"),
                if (hidden) PLAN_MASK else KesMoneyFormat.amount(item.amountMinor)), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            if (failed) ProfileHint(stringResource(R.string.slide_failed), Icons.Rounded.PriorityHigh)
            val shown = choices ?: return@Column
            if (shown.split) ProfileHint(stringResource(R.string.slide_split), Icons.Rounded.PriorityHigh)
            val labels = shown.groups.toMap()
            val columns = if (planLargeText()) 2 else 3
            @Composable fun heading(text: Int) = Text(stringResource(text), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            @Composable fun tiles(ids: List<String>, more: Boolean) = ReviewTileGrid(ids.size + if (more) 2 else 0, columns) { index, tile ->
                val id = ids.getOrNull(index)
                when {
                    id != null -> labels.getValue(id).let { GroupTile(it, categoryIconVisual(it).icon, categoryTint(it), false, !busy, tile) { save(id, it) } }
                    index == ids.size -> GroupTile(ownAccount, Icons.Rounded.SwapHoriz, scheme.onSurfaceVariant, false, !busy, tile) { save(TransactionCategory.TRANSFER.name, ownAccount) }
                    else -> GroupTile(stringResource(R.string.slide_all), Icons.Rounded.MoreHoriz, scheme.onSurfaceVariant, false, !busy, tile) { all = true }
                }
            }
            if (all) tiles(shown.groups.sortedBy { it.second }.map { it.first }, false)
            else {
                heading(R.string.slide_guesses); tiles(shown.quick.take(3), false)
                heading(R.string.slide_others); tiles(shown.quick.drop(3), true)
            }
            if (shown.others != null) ProfileRows(ProfileItem(null, stringResource(R.string.det_remember, name),
                if (shown.others == 0) stringResource(R.string.slide_later) else pluralStringResource(R.plurals.slide_same, shown.others, shown.others),
                checked = keep, enabled = !busy, onToggle = { keep = it }))
        }
    }
}

/** Says what was sorted, with Undo, for a few seconds. Longer for someone who asked their phone for more time. */
@Composable
private fun SortedNote(done: Sorted, undoFailed: Boolean, modifier: Modifier, onGone: () -> Unit, onUndo: () -> Unit) {
    val patience = LocalAccessibilityManager.current
    LaunchedEffect(done, undoFailed) {
        delay(patience?.calculateRecommendedTimeoutMillis(7_000, containsIcons = true, containsText = true, containsControls = true) ?: 7_000)
        onGone()
    }
    Surface(modifier.fillMaxWidth().padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.large, color = PesaDesignTokens.waveHeader, shadowElevation = 8.dp) {
        Row(Modifier.padding(start = 8.dp, top = 6.dp, end = 4.dp, bottom = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (!planLargeText()) Image(painterResource(if (undoFailed) R.drawable.payment_shilling_unsure else R.drawable.payment_shilling_happy), null, Modifier.size(52.dp))
            Column(Modifier.weight(1f).padding(start = if (planLargeText()) 8.dp else 0.dp)) {
                if (!undoFailed) Text(stringResource(R.string.slide_done), color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                Text(when {
                    undoFailed -> stringResource(R.string.slide_undo_failed)
                    done.onlyThis -> stringResource(R.string.slide_done_only, done.name, done.group)
                    done.others > 0 -> pluralStringResource(R.plurals.slide_done_more, done.others, done.name, done.group, done.others)
                    else -> stringResource(R.string.slide_done_line, done.name, done.group)
                }, color = PesaDesignTokens.waveOnHeaderMuted, style = MaterialTheme.typography.bodyMedium, maxLines = 6, overflow = TextOverflow.Ellipsis)
            }
            if (!undoFailed) TextButton(onUndo) {
                Text(stringResource(R.string.slide_undo), color = PesaDesignTokens.waveSun, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

/** The finance manager shows how, once. */
@Composable
internal fun SlideHint(onClose: () -> Unit) = SoftCard(Modifier.padding(top = 8.dp)) {
    if (!planLargeText()) ManagerHead(ManagerFace.HAPPY, 1.4f)
    Column(Modifier.weight(1f)) {
        Text(stringResource(R.string.slide_hint), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Text(stringResource(R.string.slide_hint_line), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
    IconButton(onClose, Modifier.size(PesaDesignTokens.minimumTouchTarget)) { Icon(Icons.Rounded.Close, stringResource(R.string.slide_hint_close)) }
}

private const val HINT_SEEN = "slide_to_sort_seen"
private fun hintPrefs(context: Context) = context.getSharedPreferences("pesatrack_preferences", Context.MODE_PRIVATE)
internal fun slideHintWaiting(context: Context) = !hintPrefs(context).getBoolean(HINT_SEEN, false)
internal fun slideHintSeen(context: Context) = hintPrefs(context).edit().putBoolean(HINT_SEEN, true).apply()
