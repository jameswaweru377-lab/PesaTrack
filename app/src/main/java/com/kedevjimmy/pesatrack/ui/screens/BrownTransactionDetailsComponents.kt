package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens
import com.kedevjimmy.pesatrack.ui.theme.ApprovedDetailDimensions as DetailDimensions
import com.kedevjimmy.pesatrack.data.local.CategoryStore
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.domain.model.ReviewState
import java.text.SimpleDateFormat
import java.util.Date

@Composable
internal fun BrownTransactionHeader(
    item: StoredTransaction, category: String, account: String,
    onBack: () -> Unit, onChooseCategory: () -> Unit,
    onSplit: () -> Unit, splitEnabled: Boolean, insight: String,
    details: @Composable ColumnScope.() -> Unit = {}
) {
    val p = approvedDetailColors()
    Column(Modifier.fillMaxWidth().testTag("transaction-sage-summary"),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(min = DetailDimensions.minimumRowHeight), contentAlignment = Alignment.Center) {
            Surface(Modifier.align(Alignment.CenterStart), shape = CircleShape, color = p.paper) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = p.ink)
                }
            }
            Text("Transaction Details", Modifier.padding(horizontal = DetailDimensions.titleInset),
                color = p.ink, fontWeight = FontWeight.Bold, fontSize = DetailDimensions.titleText,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        ApprovedTransactionHero(item, category)
        Text("Payment breakdown", style = MaterialTheme.typography.titleMedium, color = p.ink, fontWeight = FontWeight.Bold)
        ApprovedTransactionFacts(item, category, account, onChooseCategory)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(onClick = onChooseCategory, modifier = Modifier.weight(1f).heightIn(min = DetailDimensions.actionHeight),
                shape = CircleShape, color = p.paper, shadowElevation = DetailDimensions.cardElevation) {
                Box(Modifier.padding(8.dp), contentAlignment = Alignment.Center) {
                    Text("Change category", fontWeight = FontWeight.Bold, fontSize = DetailDimensions.actionText, color = p.ink)
                }
            }
            Button(onClick = onSplit, enabled = splitEnabled,
                modifier = Modifier.weight(1f).heightIn(min = DetailDimensions.actionHeight).testTag("record-shared-bill"),
                shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = p.action,
                    contentColor = p.onAction), contentPadding = PaddingValues(8.dp)) {
                Text("Split bill", fontWeight = FontWeight.Bold, fontSize = DetailDimensions.actionText)
            }
        }
        if (insight.isNotBlank()) ApprovedSpendingInsight(insight)
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(DetailDimensions.cardRadius), color = p.paper) {
            Column(Modifier.padding(12.dp)) { details() }
        }
        if (item.fulizaFinancedMinor > 0L) {
            Surface(shape = RoundedCornerShape(16.dp), color = p.paper) {
                Column(Modifier.padding(12.dp)) { BrownTransactionFunding(item, account) }
            }
        }
    }
}

@Composable
private fun ApprovedTransactionHero(item: StoredTransaction, category: String) {
    val p = approvedDetailColors()
    val locale = LocalConfiguration.current.locales[0]
    val signed = when (item.direction) {
        MoneyDirection.EXPENSE.name -> "−"
        MoneyDirection.INCOME.name -> "+"
        else -> ""
    }
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = p.paper,
        border = BorderStroke(com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens.cardOutlineWidth, MaterialTheme.colorScheme.outlineVariant)) {
    Column(Modifier.fillMaxWidth().padding(DetailDimensions.cardInset), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
            Text(when(item.sourceKind.uppercase(java.util.Locale.ROOT)) {
                "SMS" -> "SMS record"
                "NOTIFICATION" -> "Notification record"
                "MANUAL", "MANUAL_ENTRY" -> "Manual entry"
                "STATEMENT", "PDF_STATEMENT", "CSV_STATEMENT" -> "Statement record"
                else -> "Transaction record"
            }, Modifier.padding(8.dp), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Image(painterResource(transactionHeroResource(item.category, category)), null,
            Modifier.size(80.dp).background(p.iconBackground, CircleShape).padding(8.dp),
            contentScale = ContentScale.Fit)
        Text(transactionPreviewName(item), color = p.ink, fontWeight = FontWeight.Bold,
            fontSize = DetailDimensions.merchantText, maxLines = 2, overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(signed + formatTransactionDetailMoney(item.amountMinor), color = when (item.direction) {
            MoneyDirection.EXPENSE.name -> MaterialTheme.colorScheme.error
            MoneyDirection.INCOME.name -> MaterialTheme.colorScheme.secondary
            else -> p.ink
        },
            fontWeight = FontWeight.Bold, fontSize = DetailDimensions.amountText,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(SimpleDateFormat("d MMM yyyy 'at' h:mm a", locale).format(Date(item.occurredAtEpochMs)),
            color = p.muted, fontSize = DetailDimensions.bodyText)
        val status = when (item.reviewState) {
            ReviewState.EXCLUDED.name -> "Excluded"
            ReviewState.NEEDS_REVIEW.name -> "Needs review"
            else -> "Recorded"
        }
        val complete = status == "Recorded"
        Surface(shape = CircleShape, color = if (complete) p.statusBackground else p.paper) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = DetailDimensions.statusInset),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DetailDimensions.statusInset)) {
                Icon(if (complete) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
                    null, Modifier.size(DetailDimensions.statusIconSize), tint = if (complete) p.status else p.muted)
                Text(if (complete) "Recorded" else status, color = if (complete) p.status else p.muted,
                    fontSize = DetailDimensions.bodyText, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    }
}

@Composable
private fun ApprovedSpendingInsight(insight: String) {
    val p = approvedDetailColors()
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(DetailDimensions.cardRadius), color = p.sage) {
        Row(Modifier.fillMaxWidth()
            .padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(Modifier.size(DetailDimensions.insightIconTileSize), shape = RoundedCornerShape(DetailDimensions.insightIconRadius), color = p.iconBackground) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.BarChart, null, Modifier.size(24.dp), tint = p.icon)
                }
            }
            VerticalDivider(Modifier.height(DetailDimensions.insightDividerHeight), color = p.paper)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Spending insight", color = p.ink, fontSize = DetailDimensions.insightTitleText, fontWeight = FontWeight.Bold)
                Text(insight, color = p.muted, fontSize = DetailDimensions.bodyText, lineHeight = DetailDimensions.insightLineHeight)
            }
        }
    }
}

@Composable
private fun ApprovedTransactionFacts(item: StoredTransaction, category: String, account: String,
    onChooseCategory: () -> Unit) {
    val p = approvedDetailColors()
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(DetailDimensions.cardRadius), color = p.paper,
        shadowElevation = DetailDimensions.cardElevation) {
        Column(Modifier.padding(horizontal = DetailDimensions.cardInset, vertical = DetailDimensions.factVerticalInset)) {
            ApprovedFact(categoryIconVisual(category).icon, "Category", category, onChooseCategory)
            ApprovedFact(Icons.Rounded.ReceiptLong, "Recorded fee", formatTransactionDetailMoney(item.feeMinor))
            ApprovedFact(Icons.Rounded.CreditCard, "Account", account)
            val reference = item.transactionCode?.takeIf { it.isNotBlank() }
            var revealed by remember(item.id, reference) { mutableStateOf(false) }
            if (reference != null) {
                ApprovedFact(if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    if (revealed) "Hide reference" else "Show reference",
                    if (revealed) reference else "••••••••", onClick = { revealed = !revealed })
            }
            ApprovedFact(Icons.Rounded.Contactless, "Source", when (item.sourceKind.uppercase(java.util.Locale.ROOT)) {
                "SMS" -> "SMS record"
                "NOTIFICATION" -> "Notification"
                "STATEMENT", "PDF_STATEMENT", "CSV_STATEMENT" -> "Statement"
                "MANUAL", "MANUAL_ENTRY" -> "Manual entry"
                else -> "Not identified"
            })
        }
    }
}

@Composable
private fun ApprovedFact(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String,
    value: String, onClick: (() -> Unit)? = null, last: Boolean = false) {
    val p = approvedDetailColors()
    val action = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(Modifier.fillMaxWidth().then(action).heightIn(min = DetailDimensions.minimumRowHeight)
        .padding(vertical = DetailDimensions.factVerticalInset), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(Modifier.size(32.dp), shape = RoundedCornerShape(12.dp), color = p.iconBackground) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(DetailDimensions.factIconSize), tint = p.icon)
            }
        }
        if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f) {
            Column(Modifier.weight(1f)) {
                Text(label, color = p.muted, fontSize = DetailDimensions.bodyText)
                Text(value, color = p.ink, fontSize = DetailDimensions.bodyText, fontWeight = FontWeight.SemiBold)
            }
        } else {
            Text(label, Modifier.weight(1f), color = p.muted, fontSize = DetailDimensions.bodyText)
            Text(value, Modifier.weight(1.2f), color = p.ink, fontSize = DetailDimensions.bodyText,
                fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
    }
    if (!last) HorizontalDivider(Modifier.padding(start = DetailDimensions.dividerInset), color = p.muted.copy(alpha = .18f))
}

@Composable
private fun BrownTransactionFunding(item: StoredTransaction, account: String) {
    val p = homeColors()
    val portions = transactionDetailFulizaPortions(item.amountMinor, item.fulizaFinancedMinor)
    Row(verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(if (item.direction == MoneyDirection.EXPENSE.name) "Paid via $account" else account,
            color = p.ink, fontFamily = FontFamily.SansSerif, fontSize = 14.sp)
        if (portions != null) {
            Text("│", color = p.outline)
            Surface(shape = RoundedCornerShape(50), color = p.outline.copy(alpha = .27f)) {
                Text("Partly with Fuliza", Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    color = p.coffee, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }
        }
    }
    if (portions != null) {
        HorizontalDivider(color = p.outline)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BrownFundingPortion("M-Pesa portion", portions.first, Modifier.weight(1f))
            VerticalDivider(Modifier.height(36.dp), color = p.outline)
            BrownFundingPortion("Fuliza portion", portions.second,
                Modifier.weight(1f).padding(start = 12.dp))
        }
        if (item.fulizaAccessFeeMinor > 0L) {
            Text("Fuliza access fee: ${formatTransactionDetailMoney(item.fulizaAccessFeeMinor)}",
                color = p.muted, fontSize = 12.sp)
        }
    } else if (item.fulizaFinancedMinor > 0L) {
        Text("Fuliza funding needs review: recorded portions do not reconcile.",
            color = p.coffee, fontSize = 12.sp)
    }
}

@Composable
private fun BrownFundingPortion(title: String, minor: Long, modifier: Modifier) {
    val p = homeColors()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = p.ink, fontFamily = FontFamily.SansSerif, fontSize = 13.sp)
        Text(formatTransactionDetailMoney(minor), color = p.ink,
            fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    }
}

@Composable
internal fun BrownAddReceipt(onClick: () -> Unit, hasReceipt: Boolean) {
    val p = homeColors()
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
        color = p.cream, shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.padding(horizontal = 15.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            Box(Modifier.size(35.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.AttachFile, null, tint = p.coffee)
            }
            VerticalDivider(Modifier.height(32.dp), color = p.outline.copy(alpha = .7f))
            Text(if (hasReceipt) "View receipt" else "Add receipt", Modifier.weight(1f),
                color = p.coffee, fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Icon(Icons.Rounded.ChevronRight, null, tint = p.coffee)
        }
    }
}

@Composable
internal fun BrownMerchantHistory(
    merchant: String,
    transactions: List<StoredTransaction>,
    categoryStore: CategoryStore,
    onTransactionClick: (Long) -> Unit
) {
    val p = homeColors()
    val locale = LocalConfiguration.current.locales[0]
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(merchant, color = p.coffee, fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodyMedium)
        if (transactions.isEmpty()) {
            Text("No other recent transactions with this merchant.",
                color = p.muted, style = MaterialTheme.typography.bodySmall)
        } else {
            transactions.take(8).forEach { transaction ->
                Surface(Modifier.fillMaxWidth().clickable {
                    onTransactionClick(transaction.id)
                }, shape = RoundedCornerShape(12.dp), color = p.cream) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(formatTransactionDetailMoney(transaction.amountMinor),
                                color = p.ink, fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium)
                            Text(SimpleDateFormat("d MMM yyyy · h:mm a", locale)
                                .format(Date(transaction.occurredAtEpochMs)),
                                color = p.muted, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(categoryStore.labelFor(
                            categoryStore.canonicalId(transaction.category)),
                            color = p.coffee, style = MaterialTheme.typography.bodySmall,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Icon(Icons.Rounded.ChevronRight, null, tint = p.coffee,
                            modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}
