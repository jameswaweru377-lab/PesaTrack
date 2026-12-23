package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.InvestmentEventType
import com.kedevjimmy.pesatrack.data.local.InvestmentStore
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.data.local.ObservedInvestmentEvent
import com.kedevjimmy.pesatrack.data.local.ObservedInvestmentPosition
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal

/** An unrecognised security gets a text fallback, never a guessed company logo. */
internal fun investmentBrandDrawable(label: String): Int? = when {
    label.equals("SCOM", true) || label.contains("Safaricom", true) -> R.drawable.investment_safaricom_mark
    label.equals("KPLC", true) || label.contains("Kenya Power", true) -> R.drawable.investment_kenya_power_mark
    label.contains("Ziidi", true) || label.equals("ZIIDI", true) -> R.drawable.investment_ziidi_mark
    else -> null
}

/** Confirmed purchases of one holding. An order is not a purchase. */
internal fun timesBought(events: List<ObservedInvestmentEvent>, label: String): Int =
    events.count { it.type == InvestmentEventType.BUY_EXECUTED && investmentCompanyName(it.instrumentLabel) == investmentCompanyName(label) }

/** "150" or "1,204.5": exact units, without rounding what was bought. */
internal fun investmentUnits(microunits: Long): String =
    java.text.DecimalFormat("#,##0.######", java.text.DecimalFormatSymbols(java.util.Locale.US)).format(BigDecimal.valueOf(microunits, 6))

@Composable
private fun holdingSize(label: String, microunits: Long): String {
    val fund = investmentTicker(label) == "ZIIDI" || label.contains("fund", true)
    return pluralStringResource(if (fund) R.plurals.inv_units else R.plurals.inv_shares, if (microunits == 1_000_000L) 1 else 2, investmentUnits(microunits))
}

@Composable
fun InvestmentsScreen(scaffoldPadding: PaddingValues, onBack: () -> Unit) {
    val context = LocalContext.current
    val revision by LedgerUpdateBus.state.collectAsState()
    var loaded by remember { mutableStateOf<Pair<List<ObservedInvestmentPosition>, List<ObservedInvestmentEvent>>?>(null) }
    var error by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(revision.revision, retry) {
        error = false
        try { loaded = withContext(Dispatchers.IO) { InvestmentStore.get(context).run { observedPositions() to recentEvents(100) } } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { error = true }
    }
    InvestmentPortfolioContent(scaffoldPadding, loaded?.first, loaded?.second.orEmpty(), error, { retry++ }, onBack)
}

@Composable
internal fun InvestmentPortfolioContent(padding: PaddingValues, positions: List<ObservedInvestmentPosition>?, events: List<ObservedInvestmentEvent>,
    error: Boolean, onRetry: () -> Unit, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var showAll by rememberSaveable { mutableStateOf(false) }
    val held = positions.orEmpty()
    WavePage(stringResource(R.string.acc_investments), PlanPageHead(stringResource(R.string.inv_growing), when {
        positions == null -> stringResource(R.string.debts_not_read)
        held.isEmpty() -> stringResource(R.string.inv_none)
        else -> pluralStringResource(R.plurals.inv_count, held.size, held.size)
    }, stringResource(R.string.inv_from_messages)), padding, onBack, null, {}, "investments-page", scene = { Shamba(held, events) }) {
        if (error) item {
            Column {
                Text(stringResource(R.string.inv_failed), color = scheme.error)
                TextButton(onRetry) { Text(stringResource(R.string.planning_again)) }
            }
        }
        if (positions == null) {
            if (!error) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            return@WavePage
        }
        item(key = "holdings") {
            Column {
                PlanPageHeading(stringResource(R.string.inv_hold))
                if (held.isEmpty()) Text(stringResource(R.string.inv_hold_none), color = scheme.onSurfaceVariant)
                held.forEachIndexed { index, position ->
                    val bought = timesBought(events, position.label)
                    InvestmentRow(position.label, investmentCompanyName(position.label), if (bought == 0) stringResource(R.string.inv_seen)
                        else pluralStringResource(R.plurals.inv_times, bought, bought), holdingSize(position.label, position.quantityMicrounits), index == held.lastIndex)
                }
            }
        }
        item(key = "history") {
            val shown = if (showAll) events else events.take(5)
            Column {
                PlanPageHeading(stringResource(R.string.inv_history)) {
                    if (events.size > 5) TextButton({ showAll = !showAll }) {
                        Text(stringResource(if (showAll) R.string.acc_see_less else R.string.acc_see_all), fontWeight = FontWeight.Bold)
                    }
                }
                if (events.isEmpty()) Text(stringResource(R.string.inv_history_none), color = scheme.onSurfaceVariant)
                shown.forEachIndexed { index, event ->
                    val day = planDate(event.occurredAtEpochMs, "d MMMM yyyy")
                    InvestmentRow(event.instrumentLabel, investmentEventTitle(event),
                        if (event.type == InvestmentEventType.ORDER_SUBMITTED) stringResource(R.string.inv_order_line, day) else day,
                        event.valueMinor?.let { shownMoney(it, balanceMaskState().value) }.orEmpty(), index == shown.lastIndex)
                }
            }
        }
        item { Text(stringResource(R.string.inv_no_prices), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
internal fun investmentEventTitle(event: ObservedInvestmentEvent): String = stringResource(investmentEventLabel(event.type),
    investmentUnits(event.quantityMicrounits), investmentCompanyName(event.instrumentLabel))

/** An order never reads as something already bought. */
internal fun investmentEventLabel(type: InvestmentEventType): Int = when (type) {
    InvestmentEventType.ORDER_SUBMITTED -> R.string.inv_order
    InvestmentEventType.BUY_EXECUTED -> R.string.inv_bought
    InvestmentEventType.SELL_EXECUTED -> R.string.inv_sold
}

@Composable
private fun InvestmentRow(label: String, title: String, detail: String, value: String, last: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val below = planLargeText()
    val figure = @Composable { if (value.isNotEmpty()) Text(value, color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End) }
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.bottomBarHeight).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)) {
            val logo = investmentBrandDrawable(label)
            Box(Modifier.size(46.dp).clip(MaterialTheme.shapes.medium).background(if (logo != null) Color.White else scheme.primaryContainer),
                contentAlignment = Alignment.Center) {
                if (logo != null) Image(painterResource(logo), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                else Text(investmentTicker(label), color = scheme.onPrimaryContainer, style = type.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Column(Modifier.weight(1f)) {
                Text(title, color = scheme.onSurface, style = type.titleSmall, fontWeight = FontWeight.Bold)
                Text(detail, color = scheme.onSurfaceVariant, style = type.bodySmall)
                if (below) figure()
            }
            if (!below) figure()
        }
        if (!last) HorizontalDivider(color = scheme.outlineVariant)
    }
}

/** One plant for each holding, taller the more often it was bought. It is not a price. Decoration: the holdings are listed below. */
@Composable
private fun Shamba(positions: List<ObservedInvestmentPosition>, events: List<ObservedInvestmentEvent>) = Row(
    Modifier.fillMaxWidth().clearAndSetSemantics {}.drawBehind {
        val soil = 100.dp.toPx()
        drawRect(PesaDesignTokens.shambaSoil, Offset(0f, soil), Size(size.width, size.height - soil))
        drawRect(PesaDesignTokens.shambaFurrow, Offset(0f, soil), Size(size.width, 6.dp.toPx()))
    }.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 10.dp)) {
    Image(painterResource(R.drawable.shamba_farmer), null, Modifier.size(84.dp, 100.dp))
    positions.forEach { position ->
        Column(Modifier.width(if (planLargeText()) 120.dp else 80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(when (timesBought(events, position.label)) {
                0, 1 -> R.drawable.shamba_seedling
                2 -> R.drawable.shamba_young
                else -> R.drawable.shamba_maize
            }), null, Modifier.size(60.dp, 100.dp))
            Text(investmentCompanyName(position.label).removeSuffix(" Money Market Fund"), Modifier.padding(top = 12.dp), color = Color.White,
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
