package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.CategoryStore
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.model.CheckedMoney
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.ReviewState
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import java.text.SimpleDateFormat
import java.util.Date

/** A day's amount is calculated elsewhere from all trusted cash legs, not visible row filters. */
internal fun brownActivityNetLabel(netMinor: Long?): String = when {
    netMinor == null -> "Net unavailable"
    netMinor > 0 -> "Net +${activityKesLabel(netMinor)}"
    netMinor < 0 -> CheckedMoney.orNull { CheckedMoney.negate(netMinor) }
        ?.let { "Net −${activityKesLabel(it)}" } ?: "Net unavailable"
    else -> "Net KES 0"
}

/** Every day retains its right-aligned recorded net and its own differentiated ledger group. */
@Composable
internal fun BrownActivityDateHeader(dayEpochMs: Long, netMinor: Long?) {
    val p = homeColors()
    val dayName = dayLabel(dayEpochMs)
    val shortDate = SimpleDateFormat("d MMM", LocalConfiguration.current.locales[0])
        .format(Date(dayEpochMs))
    val title = if (dayName == "Today" || dayName == "Yesterday")
        "$dayName · $shortDate" else dayName
    Surface(Modifier.fillMaxWidth().padding(top = 8.dp), color = p.canvas) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, Modifier.weight(1f), color = p.ink,
                fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
                Text(brownActivityNetLabel(netMinor), color = p.ink,
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.activity_v2_daily_net_all), color = p.muted,
                    fontSize = 12.sp)
            }
        }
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
    Surface(modifier.fillMaxWidth().clickable(onClick = onClick), color = if (justSorted) MaterialTheme.colorScheme.surfaceVariant else p.canvas) {
        Column(Modifier.padding(horizontal = PesaDesignTokens.screenHorizontalPadding)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp)
                .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    direction == MoneyDirection.TRANSFER -> "Transfer"
                    else -> categories.labelFor(categoryId)
                }
                BrownActivityRowDescription(displayName, subtitle,
                    activityPaymentMethod(item), item.occurredAtEpochMs,
                    modifier = Modifier.weight(1f))
                BrownActivityRowAmount(item, direction, refund)
            }
            if (position == ActivityGroupPosition.FIRST ||
                position == ActivityGroupPosition.MIDDLE) {
                HorizontalDivider(Modifier.padding(start = 52.dp),
                    color = p.outline.copy(alpha = .75f), thickness = 1.dp)
            }
        }
    }
}

@Composable
private fun BrownActivityRowDescription(
    title: String, category: String, method: String?, epochMs: Long,
    modifier: Modifier = Modifier
) {
    val p = homeColors()
    val time = SimpleDateFormat("h:mm a", LocalConfiguration.current.locales[0])
        .format(Date(epochMs))
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            color = p.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(category, color = p.muted, fontSize = 12.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(listOfNotNull(method, time).joinToString(" · "), color = p.muted,
            fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BrownActivityRowAmount(
    item: StoredTransaction, direction: MoneyDirection, refund: Boolean
) {
    Column(horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(amountLabel(item, direction)
            .replace("+ KES", "+KES").replace("- KES", "−KES"),
            modifier = Modifier.widthIn(max = 124.dp),
            color = if (direction == MoneyDirection.EXPENSE && !refund) homeColors().ink
                else themeMoneyMovementColor(direction, refund),
            fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
