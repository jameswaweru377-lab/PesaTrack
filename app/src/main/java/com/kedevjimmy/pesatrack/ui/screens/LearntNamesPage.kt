package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.LearntName
import com.kedevjimmy.pesatrack.data.local.LearntNames
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.data.local.SortUndo
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What was just changed, while it can still be undone. */
internal class LearntDone(val title: String, val line: String, val undo: SortUndo)

/** Every name PesaTrack sorts by itself, under its group. Nothing changes until a name is opened and saved. */
@Composable
fun LearntNamesScreen(padding: PaddingValues, onBack: () -> Unit, onSort: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val revision by LedgerUpdateBus.state.collectAsState()
    var names by remember { mutableStateOf<List<LearntName>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var again by remember { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf<LearntDone?>(null) }
    var undoFailed by remember { mutableStateOf(false) }
    LaunchedEffect(revision.revision, again) {
        failed = false
        try { names = withContext(Dispatchers.IO) { LearntNames(context).read() } }
        catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { failed = true }
    }
    Box(Modifier.fillMaxSize()) {
        LearntNamesPage(names, failed, query, { query = it }, padding, onBack, onSort, { again++ }) { openId = it.id }
        done?.let { shown ->
            LearntNote(shown.title, shown.line, undoFailed, Modifier.align(Alignment.BottomCenter).padding(bottom = padding.calculateBottomPadding()), { done = null; undoFailed = false }) {
                scope.launch {
                    val undone = try { withContext(Dispatchers.IO) { shown.undo.undo(context) } }
                        catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { false }
                    if (undone) done = null else undoFailed = true
                }
            }
        }
    }
    names?.firstOrNull { it.id == openId }?.let { name ->
        LearntNameSheet(name, { openId = null }) { openId = null; undoFailed = false; done = it }
    }
}

@Composable
internal fun LearntNamesPage(
    names: List<LearntName>?, failed: Boolean, query: String, onQuery: (String) -> Unit, padding: PaddingValues,
    onBack: () -> Unit, onSort: () -> Unit, onAgain: () -> Unit, onOpen: (LearntName) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val empty = !failed && names?.isEmpty() == true
    val head = when {
        names == null -> PlanPageHead("", "", stringResource(R.string.learnt_line))
        empty -> PlanPageHead("", stringResource(R.string.learnt_none), stringResource(R.string.learnt_none_line))
        else -> PlanPageHead("", pluralStringResource(R.plurals.learnt_names, names.size, names.size), stringResource(R.string.learnt_line))
    }
    val search: (@Composable () -> Unit)? = if (names.isNullOrEmpty()) null else { {
        HeaderSearch(query, onQuery, stringResource(R.string.learnt_find),
            Modifier.padding(horizontal = PesaDesignTokens.screenHorizontalPadding).padding(bottom = 12.dp).testTag("learnt-query"))
    } }
    WavePage(stringResource(R.string.learnt_title), head, padding, onBack, if (empty) stringResource(R.string.learnt_sort) else null, onSort, "learnt-names", scene = search) {
        if (failed) item(key = "failed") {
            Column {
                Text(stringResource(R.string.learnt_failed), color = scheme.error)
                TextButton(onAgain) { Text(stringResource(R.string.planning_again)) }
            }
        } else if (names == null) item(key = "reading") { Text(stringResource(R.string.learnt_reading), color = scheme.onSurfaceVariant) }
        if (empty) item(key = "empty") { SoftCard { CardWords(stringResource(R.string.learnt_first), stringResource(R.string.learnt_first_line)) } }
        val found = names.orEmpty().filter { it.matches(query) }
        if (found.isEmpty() && !names.isNullOrEmpty()) item(key = "no-match") { Text(stringResource(R.string.find_none, query.trim()), color = scheme.onSurfaceVariant) }
        val shared = names.orEmpty().groupingBy { it.name.lowercase() }.eachCount()
        found.groupBy { it.group }.toSortedMap(String.CASE_INSENSITIVE_ORDER).forEach { (group, inGroup) ->
            item(key = "title-$group") {
                PlanPageHeading(group) { Text(pluralStringResource(R.plurals.learnt_names, inGroup.size, inGroup.size),
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
            }
            item(key = "names-$group") {
                Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, scheme.surfaceVariant) {
                    Column {
                        inGroup.forEachIndexed { index, name ->
                            LearntRow(name, showPhone = (shared[name.name.lowercase()] ?: 0) > 1) { onOpen(name) }
                            if (index != inGroup.lastIndex) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = scheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }
}

/** A number can be typed with or without its country code. */
internal fun LearntName.matches(query: String): Boolean {
    val words = query.trim()
    val digits = words.filter { it.isDigit() }
    val number = phone.orEmpty().filter { it.isDigit() }
    return words.isEmpty() || name.contains(words, ignoreCase = true) ||
        digits.length >= 3 && words.none { it.isLetter() } && (digits in number || digits.startsWith("0") && digits.drop(1) in number)
}

@Composable
private fun LearntRow(name: LearntName, showPhone: Boolean, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val sorted = learntSorted(name.payments.size)
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).heightIn(min = 62.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        CategoryMark(categoryIconVisual(name.group))
        CardWords(name.name, if (showPhone && name.phone != null) stringResource(R.string.learnt_with_phone, sorted, name.phone) else sorted)
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = scheme.onSurfaceVariant)
    }
}

@Composable
internal fun learntSorted(count: Int): String =
    if (count == 0) stringResource(R.string.learnt_sorted_none) else pluralStringResource(R.plurals.learnt_sorted, count, count)

/** Says what is being saved, in the place where [LearntNote] then says it was. */
@Composable
internal fun WorkingNote(title: String, modifier: Modifier) = Surface(modifier.fillMaxWidth().padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite }.testTag("working-note"),
    shape = MaterialTheme.shapes.large, color = PesaDesignTokens.waveHeader, shadowElevation = 8.dp) {
    Row(Modifier.padding(16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(22.dp), color = PesaDesignTokens.waveSun, strokeWidth = 3.dp)
        Text(title, Modifier.weight(1f), color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}

/** Says what changed, with Undo, for a few seconds. Longer for someone who asked their phone for more time. */
@Composable
internal fun LearntNote(title: String, line: String?, undoFailed: Boolean, modifier: Modifier, onGone: () -> Unit, onUndo: (() -> Unit)?) {
    val patience = LocalAccessibilityManager.current
    LaunchedEffect(title, line, undoFailed) {
        delay(patience?.calculateRecommendedTimeoutMillis(7_000, containsText = true, containsControls = true) ?: 7_000)
        onGone()
    }
    Surface(modifier.fillMaxWidth().padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.large, color = PesaDesignTokens.waveHeader, shadowElevation = 8.dp) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, end = 4.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (undoFailed) Text(stringResource(R.string.learnt_undo_failed), color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.titleSmall)
                else {
                    Text(title, color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (line != null) Text(line, color = PesaDesignTokens.waveOnHeaderMuted, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (!undoFailed && onUndo != null) TextButton(onUndo) { Text(stringResource(R.string.slide_undo), color = PesaDesignTokens.waveSun, fontWeight = FontWeight.ExtraBold) }
        }
    }
}
