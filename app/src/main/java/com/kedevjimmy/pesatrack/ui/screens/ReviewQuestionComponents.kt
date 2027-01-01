package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.PesaCategory
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

/** Back button, "Review" title and "2 of 5". */
@Composable
internal fun ReviewTopBar(progress: ReviewProgress?, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget),
        verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.review_back))
        }
        Text(stringResource(R.string.review_title), Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
        progress?.let {
            Text(stringResource(R.string.review_progress, it.position, it.total),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** One segment per question (at most 10), lime up to the current one. */
@Composable
internal fun ReviewProgressSegments(progress: ReviewProgress) {
    val segments = progress.total.coerceIn(1, MAX_SEGMENTS)
    val filled = if (progress.total <= MAX_SEGMENTS) progress.position
        else (progress.position * MAX_SEGMENTS) / progress.total
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(segments) { index ->
            Box(Modifier.weight(1f).height(4.dp).background(
                if (index < filled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant,
                RoundedCornerShape(PesaDesignTokens.chipRadius)))
        }
    }
}

private const val MAX_SEGMENTS = 10

/** The payment being asked about: avatar, name, amount, the question, then date and similar count. */
@Composable
internal fun ReviewTransactionCard(item: StoredTransaction, initialOf: String, name: String?, question: String,
    similarCount: Int, moneyIn: Boolean, detail: String? = null, source: String? = null) {
    val amount = KesMoneyFormat.signed(if (moneyIn) item.amountMinor else Math.negateExact(item.amountMinor))
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(PesaDesignTokens.cardRadius),
        color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(PesaDesignTokens.cardContentPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(PesaDesignTokens.regularWordmarkLogoSize)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center) {
                Text(reviewInitial(initialOf), color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            }
            name?.let { Text(it, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) }
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center) }
            Text(amount, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
            Text(question, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(reviewCardFootnote(item, similarCount), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            source?.let { Text(it, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
private fun reviewCardFootnote(item: StoredTransaction, similarCount: Int): String {
    val time = formatTime(item.occurredAtEpochMs)
    return if (similarCount > 1) stringResource(R.string.review_similar, time, similarCount) else time
}

/** An answer tile: pastel icon above a bold label, or beside it when [beside] is set, to save height. */
@Composable
internal fun ReviewAnswerTile(
    label: String, icon: ImageVector, tint: Color, enabled: Boolean,
    modifier: Modifier = Modifier, beside: Boolean = false, onClick: () -> Unit
) {
    Surface(modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(PesaDesignTokens.cardRadius),
        color = MaterialTheme.colorScheme.surface) {
        val text = @Composable { modifierForText: Modifier ->
            Text(label, modifierForText, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (beside) Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryTile(icon, tint)
            text(Modifier.weight(1f))
        } else Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryTile(icon, tint)
            text(Modifier)
        }
    }
}

/** Tiles laid out two to a row; an odd last tile keeps its half width. */
@Composable
internal fun ReviewTileGrid(count: Int, columns: Int, tile: @Composable (Int, Modifier) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (0 until count).chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { index -> tile(index, Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Money-in answers in the approved order. */
@Composable
internal fun ReviewMoneyInAnswers(ownMoneyAllowed: Boolean, enabled: Boolean, onAnswer: (MoneyInAnswer) -> Unit) {
    val answers = MoneyInAnswer.values().toList()
    ReviewTileGrid(answers.size, columns = if (planLargeText()) 1 else 2) { index, modifier ->
        val answer = answers[index]
        val (label, visual) = when (answer) {
            MoneyInAnswer.INCOME -> stringResource(R.string.review_answer_income) to categoryIconVisual("Income")
            MoneyInAnswer.LOAN_TO_ME -> stringResource(R.string.review_answer_loan) to categoryIconVisual("Loan")
            MoneyInAnswer.PAYING_ME_BACK -> stringResource(R.string.review_answer_paying_back) to
                CategoryIconVisual(Icons.Rounded.VolunteerActivism, categoryIconVisual("Family").tint)
            MoneyInAnswer.OWN_MONEY -> stringResource(R.string.review_answer_own_money) to categoryIconVisual("Transfer")
            MoneyInAnswer.SAVINGS -> stringResource(R.string.review_answer_my_savings) to categoryIconVisual("Savings")
            MoneyInAnswer.OTHER -> stringResource(R.string.review_answer_other) to
                CategoryIconVisual(Icons.Rounded.MoreHoriz, categoryIconVisual("Other").tint)
        }
        ReviewAnswerTile(label, visual.icon, visual.tint,
            enabled = enabled && (answer != MoneyInAnswer.OWN_MONEY || ownMoneyAllowed),
            modifier = modifier, beside = true) { onAnswer(answer) }
    }
}

/** Likely spending categories, three to a row, and a More tile for the full list. */
@Composable
internal fun ReviewSpendingAnswers(
    categories: List<PesaCategory>, enabled: Boolean,
    onCategory: (PesaCategory) -> Unit, onMore: () -> Unit
) {
    ReviewTileGrid(categories.size + 1, columns = 3) { index, modifier ->
        if (index < categories.size) {
            val category = categories[index]
            val visual = categoryIconVisual(category.label)
            ReviewAnswerTile(category.label, visual.icon, visual.tint, enabled, modifier) { onCategory(category) }
        } else {
            ReviewAnswerTile(stringResource(R.string.review_more_categories), Icons.Rounded.MoreHoriz,
                MaterialTheme.colorScheme.primary, enabled, modifier, onClick = onMore)
        }
    }
}
