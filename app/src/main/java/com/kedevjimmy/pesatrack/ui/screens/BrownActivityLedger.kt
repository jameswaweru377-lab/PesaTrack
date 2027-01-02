package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.CategoryStore
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.ReviewState
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark
import java.text.SimpleDateFormat
import java.util.Date

/** The day's money in less money out. It comes from all trusted cash legs, never from the rows a filter leaves visible. */
internal fun activityDayNet(netMinor: Long?): String? = netMinor?.let { (if (it > 0L) "+" else "") + KesMoneyFormat.number(it) }

/** The day on the left and its net on the right. */
@Composable
internal fun BrownActivityDateHeader(dayEpochMs: Long, netMinor: Long?) {
    val p = homeColors()
    val dayName = dayLabel(dayEpochMs)
    val title = if (dayName == "Today" || dayName == "Yesterday")
        "$dayName, " + SimpleDateFormat("d MMM", LocalConfiguration.current.locales[0]).format(Date(dayEpochMs)) else dayName
    Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, color = p.ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        val net = activityDayNet(netMinor)
        val spoken = net?.let { stringResource(R.string.activity_day_net, it) }
        Text(net ?: stringResource(R.string.activity_v2_unavailable), Modifier.semantics { if (spoken != null) contentDescription = spoken },
            color = p.muted, style = MaterialTheme.typography.titleSmall)
    }
}

internal fun activityRowName(item: StoredTransaction, accountName: String?): String = financialActivityDisplayName(
    item = item,
    rawDisplayName = item.evidenceLabel?.takeIf {
        item.evidenceSource?.startsWith("entity_intelligence:") == true
    } ?: item.paymentDisplayName() ?: humanize(item.type),
    accountName = accountName
)

@Composable
internal fun BrownActivityRow(
    item: StoredTransaction,
    position: ActivityGroupPosition,
    debtLink: ReceivableActivityLink?,
    accountName: String?,
    modifier: Modifier = Modifier,
    justSorted: Boolean = false,
    cashLeftMinor: Long? = null,
    onClick: () -> Unit
) {
    val p = homeColors()
    val context = LocalContext.current
    val categories = remember { CategoryStore.get(context) }
    val categoryId = categories.canonicalId(item.category)
    val direction = runCatching { MoneyDirection.valueOf(item.direction) }
        .getOrDefault(MoneyDirection.NEUTRAL)
    val needsReview = item.reviewState == ReviewState.NEEDS_REVIEW.name
    val refund = item.relationType == TransactionStore.RELATION_REFUND
    val displayName = activityRowName(item, accountName)
    val scheme = MaterialTheme.colorScheme
    val radius = PesaDesignTokens.cardRadius
    val top = if (position == ActivityGroupPosition.ONLY || position == ActivityGroupPosition.FIRST) radius else 0.dp
    val bottom = if (position == ActivityGroupPosition.ONLY || position == ActivityGroupPosition.LAST) radius else 0.dp
    // The page colour goes to both edges, so a row that slides covers the whole line; the rows of a day make one card on it.
    Surface(modifier.fillMaxWidth(), color = p.canvas) {
        Surface(onClick, Modifier.padding(horizontal = PesaDesignTokens.screenHorizontalPadding).fillMaxWidth(),
            shape = RoundedCornerShape(top, top, bottom, bottom), color = if (justSorted) scheme.primaryContainer else scheme.surfaceVariant) {
            Column(Modifier.padding(horizontal = 14.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp)
                .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(PesaDesignTokens.iconBubble),
                    contentAlignment = Alignment.Center) {
                    CategoryMark(activityCategoryIconVisual(categories.labelFor(categoryId), direction))
                    if (needsReview) {
                        Surface(Modifier.align(Alignment.BottomEnd).size(8.dp),
                            shape = RoundedCornerShape(8.dp), color = p.coffee,
                            border = BorderStroke(1.dp, p.white)) {}
                    }
                }
                val subtitle = when {
                    needsReview -> "Needs Review"
                    refund -> "Refund"
                    debtLink?.active == true && debtLink.kind == "LENT" -> "Money lent"
                    debtLink?.active == true && debtLink.kind == "REPAID" -> "Repayment"
                    item.relationType == TransactionStore.RELATION_DEBT_REPAYMENT || item.category == TransactionCategory.INVESTMENT.name ->
                        categories.labelFor(categoryId)
                    direction == MoneyDirection.TRANSFER && cashLeftMinor != null && !balanceMaskState().value ->
                        if (cashLeftMinor > 0L) stringResource(R.string.cash_left, KesMoneyFormat.amount(cashLeftMinor)) else stringResource(R.string.cash_all_used)
                    direction == MoneyDirection.TRANSFER -> "Transfer"
                    else -> categories.labelFor(categoryId)
                }
                BrownActivityRowDescription(displayName, subtitle, item.occurredAtEpochMs,
                    modifier = Modifier.weight(1f))
                BrownActivityRowAmount(item, direction, refund)
            }
            if (position == ActivityGroupPosition.FIRST ||
                position == ActivityGroupPosition.MIDDLE) {
                HorizontalDivider(color = scheme.onSurfaceVariant.copy(alpha = .2f), thickness = 1.dp)
            }
            }
        }
    }
}

@Composable
private fun BrownActivityRowDescription(
    title: String, category: String, epochMs: Long,
    modifier: Modifier = Modifier
) {
    val p = homeColors()
    val time = SimpleDateFormat("h:mm a", LocalConfiguration.current.locales[0])
        .format(Date(epochMs))
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
            color = p.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text("$category · ${time.lowercase()}", color = p.muted, style = MaterialTheme.typography.bodySmall,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BrownActivityRowAmount(
    item: StoredTransaction, direction: MoneyDirection, refund: Boolean
) {
    Column(horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(amountLabel(item, direction)
            .replace("KES ", "").replace("+ ", "+").replace("- ", KesMoneyFormat.MINUS),
            modifier = Modifier.widthIn(max = 124.dp),
            color = if (direction == MoneyDirection.EXPENSE && !refund && isWaveDark()) PesaDesignTokens.spentOnDark
                else themeMoneyMovementColor(direction, refund),
            fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
