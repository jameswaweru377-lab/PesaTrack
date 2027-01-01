package com.kedevjimmy.pesatrack.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens
import com.kedevjimmy.pesatrack.ui.theme.WaveSheetEdge
import com.kedevjimmy.pesatrack.ui.theme.WaveStatusBar
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark
import com.kedevjimmy.pesatrack.ui.theme.waveHeader

/** The navy top of a page inside Plan: what the figure is, the figure, and one line about it. */
/** [warning] is something that makes [figure] less certain; it sits behind a triangle beside [label], or behind [warningLabel] when it has words of its own. */
internal data class PlanPageHead(val label: String, val figure: String, val line: String, val warning: String? = null,
    val warningLabel: String? = null)

/** Every page inside Plan shares this frame: navy top, white sheet and one main button. */
@Composable
internal fun PlanSubPage(
    title: Int, head: PlanPageHead, padding: PaddingValues, onBack: () -> Unit,
    action: Int?, onAction: () -> Unit, listTag: String, content: LazyListScope.() -> Unit
) = WavePage(stringResource(title), head, padding, onBack, action?.let { stringResource(it) }, onAction, listTag, content = content)

/** The same frame for Accounts, where names come from the person's own accounts. A head without a figure shows only its line. */
@Composable
internal fun WavePage(
    title: String, head: PlanPageHead, padding: PaddingValues, onBack: (() -> Unit)?,
    action: String?, onAction: () -> Unit, listTag: String, actionEnabled: Boolean = true,
    barActions: @Composable RowScope.() -> Unit = {}, beside: (@Composable () -> Unit)? = null,
    scene: (@Composable () -> Unit)? = null, state: LazyListState = rememberLazyListState(), other: Pair<String, () -> Unit>? = null,
    headRibbons: Boolean = true, above: (@Composable () -> Unit)? = null, slim: SlimFigure? = null, mark: (@Composable () -> Unit)? = null, content: LazyListScope.() -> Unit
) {
    WaveStatusBar.LightIcons()
    val side = PesaDesignTokens.screenHorizontalPadding
    Column(Modifier.fillMaxSize().waveHeader().padding(top = padding.calculateTopPadding())
        .background(MaterialTheme.colorScheme.background).imePadding()) {
        PlanWaveBar(title, onBack, slim = slim, mark = mark, actions = barActions)
        LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag(listTag), state = state,
            contentPadding = PaddingValues(start = side, end = side,
                bottom = 16.dp + if (action == null) padding.calculateBottomPadding() else 0.dp),
            verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.cardContentPadding)) {
            item(key = "plan-page-head") {
                Column(Modifier.edgeToEdge(side).waveHeader()) {
                    Row(Modifier.fillMaxWidth().waveHeader(ribbons = headRibbons).padding(horizontal = side)
                        .padding(top = 4.dp, bottom = if (scene == null && head.line.isNotEmpty()) 20.dp else 12.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        beside?.invoke()
                        Column(Modifier.weight(1f)) {
                            above?.invoke()
                            if (head.figure.isNotEmpty()) {
                                FlowRow(Modifier.fillMaxWidth(), if (head.warningLabel != null) Arrangement.SpaceBetween else Arrangement.Start,
                                    itemVerticalAlignment = Alignment.CenterVertically) {
                                    Text(head.label, color = PesaDesignTokens.waveOnHeaderMuted, style = MaterialTheme.typography.titleSmall)
                                    head.warning?.let { NoteButton(stringResource(R.string.note_partial_title), listOf(it), warning = true, label = head.warningLabel) }
                                }
                                Text(head.figure, color = PesaDesignTokens.waveOnHeader, style = MaterialTheme.typography.displayLarge)
                            }
                            if (head.line.isNotEmpty()) Text(head.line, Modifier.fillMaxWidth(if (planLargeText()) 1f else 0.8f),
                                color = PesaDesignTokens.waveOnHeaderMuted, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    scene?.invoke()
                    WaveSheetEdge()
                }
            }
            content()
        }
        if (action != null) {
            val space = Modifier.fillMaxWidth().padding(horizontal = side).padding(top = 8.dp, bottom = 16.dp).padding(bottom = padding.calculateBottomPadding())
            val main = @Composable { modifier: Modifier ->
                Button(onAction, enabled = actionEnabled, modifier = modifier.heightIn(min = 54.dp), shape = MaterialTheme.shapes.medium) {
                    Text(action, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
            }
            when {
                other == null -> main(space)
                planLargeText() -> Column(space, Arrangement.spacedBy(8.dp)) {
                    main(Modifier.fillMaxWidth())
                    SoftButton(other.first, Modifier.fillMaxWidth(), onClick = other.second)
                }
                else -> Row(space, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    SoftButton(other.first, Modifier.weight(1f), onClick = other.second)
                    main(Modifier.weight(1.4f))
                }
            }
        }
    }
}

/** A form inside Plan. It has its own buttons, and going back returns to the page it came from. */
@Composable
internal fun PlanFormPage(title: Int, line: String?, padding: PaddingValues, onBack: () -> Unit, listTag: String = "plan-form",
    content: LazyListScope.() -> Unit) {
    WaveStatusBar.LightIcons()
    BackHandler(onBack = onBack)
    val side = PesaDesignTokens.screenHorizontalPadding
    Column(Modifier.fillMaxSize().waveHeader().padding(top = padding.calculateTopPadding())
        .background(MaterialTheme.colorScheme.background).imePadding()) {
        PlanWaveBar(stringResource(title), onBack)
        LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag(listTag),
            contentPadding = PaddingValues(start = side, end = side, bottom = 24.dp + padding.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.cardContentPadding)) {
            item(key = "plan-form-head") {
                Column(Modifier.edgeToEdge(side).waveHeader()) {
                    if (line != null) Text(line, Modifier.padding(horizontal = side).padding(top = 4.dp, bottom = 16.dp),
                        color = PesaDesignTokens.waveOnHeaderMuted, style = MaterialTheme.typography.bodyLarge)
                    WaveSheetEdge()
                }
            }
            content()
        }
    }
}

/** A way to another page, with a line on what is there. */
@Composable
internal fun PlanLinkRow(title: String, line: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = PesaDesignTokens.bottomBarHeight),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(line, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = scheme.onSurfaceVariant)
    }
}

/** A bill with its day. Anything other than an amount still to pay says so under its name. */
@Composable
internal fun PlanBillRow(name: String, dueMs: Long?, amount: String, todayMs: Long, paid: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = PesaDesignTokens.bottomBarHeight).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
        CategoryMark(categoryIconVisual(name))
        Column(Modifier.weight(1f)) {
            Text(name, color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
            val day = dueMs?.let { planDate(it, "EEE d MMMM") }
            val late = !paid && dueMs != null && planDay(dueMs) < planDay(todayMs)
            val detail = when {
                paid -> stringResource(R.string.plan_bill_paid)
                late -> stringResource(R.string.plan_was_due, day.orEmpty())
                else -> day
            }
            if (detail != null) Text(detail, style = type.bodySmall, color = when {
                paid -> planGood()
                late -> scheme.error
                else -> scheme.onSurfaceVariant
            })
        }
        Text(amount, color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
    }
}

/** The green for something paid or finished. */
@Composable
internal fun planGood(): Color = if (isWaveDark()) PremiumVisualTokens.darkMoneyIn else PremiumVisualTokens.moneyIn
