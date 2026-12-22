package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.material3.MaterialTheme
import com.kedevjimmy.pesatrack.ui.theme.AppColorThemes
import com.kedevjimmy.pesatrack.ui.theme.AppColorTheme
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import com.kedevjimmy.pesatrack.ui.theme.ApprovedDetailDimensions
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens
import com.kedevjimmy.pesatrack.ui.theme.ApprovedDetailColors
import java.util.Locale
import com.kedevjimmy.pesatrack.R
import androidx.annotation.DrawableRes

/** The owner-approved palette is maintained centrally with the theme tokens. */
@Composable
internal fun approvedDetailColors(): ApprovedDetailColors {
    if (AppColorThemes.selected in setOf(AppColorTheme.WAVE, AppColorTheme.EMERALD)) {
        val c = MaterialTheme.colorScheme
        return ApprovedDetailColors(c.background, c.secondaryContainer, c.tertiaryContainer, c.surface,
            c.onSurface, c.onSurfaceVariant, c.primary, c.onPrimary, c.secondaryContainer,
            c.onSecondaryContainer, c.secondaryContainer, c.onSecondaryContainer)
    }
    return if (homeColors().canvas == PremiumVisualTokens.darkCanvas)
        PremiumVisualTokens.transactionDetailDark else PremiumVisualTokens.transactionDetailLight
}

internal fun isGroceryHeroCategory(id: String, label: String): Boolean {
    val names = listOf(id, label).map { it.trim().lowercase(Locale.ROOT) }
    return names.any { it == "groceries" || it == "grocery" || it == "fruit" ||
        it == "fruits" || it == "vegetables" || it == "fruits and vegetables" }
}


internal fun Modifier.approvedDetailBackground(p: ApprovedDetailColors): Modifier = drawBehind {
    drawRect(p.canvas)
    if (AppColorThemes.selected in setOf(AppColorTheme.WAVE, AppColorTheme.EMERALD)) return@drawBehind
    val radius = ApprovedDetailDimensions.backgroundRadius.toPx()
    drawRect(Brush.radialGradient(listOf(p.sage, p.sage.copy(alpha = 0f)),
        center = Offset(0f, 0f), radius = radius))
    drawRect(Brush.radialGradient(listOf(p.gold, p.gold.copy(alpha = 0f)),
        center = Offset(size.width, 0f), radius = radius))
}

/** Local artwork only; custom categories use a neutral wallet. */
@DrawableRes
internal fun transactionHeroResource(id: String, label: String): Int {
    if (isGroceryHeroCategory(id, label)) return R.drawable.transaction_grocery_hero
    return when (id.trim().uppercase(Locale.ROOT)) {
        "EATING_OUT", "LUNCH" -> R.drawable.transaction_hero_eating_out
        "TRANSPORT" -> R.drawable.transaction_hero_transport
        "RENT" -> R.drawable.transaction_hero_rent
        "ELECTRICITY" -> R.drawable.transaction_hero_electricity
        "WATER" -> R.drawable.transaction_hero_water
        "INTERNET" -> R.drawable.transaction_hero_internet
        "PHONE_AND_DATA" -> R.drawable.transaction_hero_phone_and_data
        "HOME_HOUSEHOLD" -> R.drawable.transaction_hero_home_household
        "SHOPPING" -> R.drawable.transaction_hero_shopping
        "HEALTH" -> R.drawable.transaction_hero_health
        "EDUCATION" -> R.drawable.transaction_hero_education
        "ENTERTAINMENT" -> R.drawable.transaction_hero_entertainment
        "PERSONAL_CARE" -> R.drawable.transaction_hero_personal_care
        "FAMILY" -> R.drawable.transaction_hero_family
        "FEES" -> R.drawable.transaction_hero_fees
        "DEBT_LOAN" -> R.drawable.transaction_hero_debt_loan
        "OTHER" -> R.drawable.transaction_hero_other
        "SAVINGS" -> R.drawable.transaction_hero_savings
        "INVESTMENT" -> R.drawable.transaction_hero_investment
        "INCOME" -> R.drawable.transaction_hero_income
        "TRANSFER" -> R.drawable.transaction_hero_transfer
        "CASH" -> R.drawable.transaction_hero_cash
        "UNCATEGORIZED" -> R.drawable.transaction_hero_uncategorized
        else -> R.drawable.transaction_hero_other
    }
}
