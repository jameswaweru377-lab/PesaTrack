package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.domain.model.MoneyDirection
import com.kedevjimmy.pesatrack.ui.theme.CategoryIconPalette as C
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.PremiumVisualTokens
import com.kedevjimmy.pesatrack.ui.theme.isWaveDark

/** One icon and colour language for category selection and the Activity ledger. */
internal data class CategoryIconVisual(val icon: ImageVector, val tint: Color) {
    /** v2 tile: a pastel of the category hue, drawn behind a near-black icon in both themes. */
    val container: Color get() = lerp(tint, Color.White, TILE_LIGHTEN)
}

private const val TILE_LIGHTEN = .72f
private const val TILE_DARKEN = .55f

/** The round mark beside a payment: the category's own colour on its pastel, swapped in dark mode. */
@Composable
internal fun CategoryMark(visual: CategoryIconVisual) {
    val dark = isWaveDark()
    Box(Modifier.size(PesaDesignTokens.iconBubble).background(
        if (dark) lerp(visual.tint, PremiumVisualTokens.darkCanvas, TILE_DARKEN) else visual.container, CircleShape),
        contentAlignment = Alignment.Center) {
        Icon(visual.icon, null, Modifier.size(21.dp), tint = if (dark) visual.container else visual.tint)
    }
}

internal fun categoryIconVisual(label: String): CategoryIconVisual {
    val name = label.trim().lowercase()
    return when {
        name.contains("internet") || name.contains("wi-fi") || name.contains("wifi") ->
            CategoryIconVisual(Icons.Rounded.Wifi, C.internet)
        name.contains("phone") || name.contains("airtime") || name.contains("data") ->
            CategoryIconVisual(Icons.Rounded.PhoneAndroid, C.phone)
        name.contains("elect") || name.contains("power") ->
            CategoryIconVisual(Icons.Rounded.Bolt, C.electricity)
        name.contains("water") ->
            CategoryIconVisual(Icons.Rounded.WaterDrop, C.water)
        name.contains("rent") ->
            CategoryIconVisual(Icons.Rounded.House, C.rent)
        name.contains("household") || name.contains("home") ->
            CategoryIconVisual(Icons.Rounded.Home, C.household)
        name.contains("grocer") ->
            CategoryIconVisual(Icons.Rounded.ShoppingBasket, C.groceries)
        name.contains("shop") ->
            CategoryIconVisual(Icons.Rounded.ShoppingCart, C.shopping)
        name.contains("food") || name.contains("dining") || name.contains("eat") ->
            CategoryIconVisual(Icons.Rounded.Restaurant, C.food)
        name.contains("health") || name.contains("medic") ->
            CategoryIconVisual(Icons.Rounded.Favorite, C.health)
        name.contains("educat") || name.contains("school") ->
            CategoryIconVisual(Icons.Rounded.School, C.education)
        name.contains("entertain") || name.contains("game") ->
            CategoryIconVisual(Icons.Rounded.SportsEsports, C.entertainment)
        name.contains("personal") || name.contains("beaut") ->
            CategoryIconVisual(Icons.Rounded.Spa, C.personalCare)
        name.contains("family") ->
            CategoryIconVisual(Icons.Rounded.Groups, C.family)
        name.contains("fee") ->
            CategoryIconVisual(Icons.Rounded.ReceiptLong, C.fees)
        name.contains("debt") || name.contains("loan") || name.contains("repayment") ->
            CategoryIconVisual(Icons.Rounded.CurrencyExchange, C.debt)
        name.contains("saving") ->
            CategoryIconVisual(Icons.Rounded.Savings, C.savings)
        name.contains("invest") ->
            CategoryIconVisual(Icons.Rounded.TrendingUp, C.investments)
        name.contains("income") || name.contains("salary") ->
            CategoryIconVisual(Icons.Rounded.Work, C.income)
        name.contains("transfer") || name.contains("transf") ->
            CategoryIconVisual(Icons.Rounded.SyncAlt, C.transfer)
        name.contains("transport") || name.contains("travel") ->
            CategoryIconVisual(Icons.Rounded.DirectionsCar, C.transport)
        name.contains("uncategorized") || name.contains("uncategorised") ->
            CategoryIconVisual(Icons.Rounded.Label, C.uncategorized)
        else -> CategoryIconVisual(Icons.Rounded.LocalOffer, C.other)
    }
}

/** Keep real transfer icons distinct, but do not hide savings/investment categories. */
internal fun activityCategoryIconVisual(
    label: String, direction: MoneyDirection
): CategoryIconVisual = when {
    direction == MoneyDirection.TRANSFER &&
        !label.contains("saving", ignoreCase = true) &&
        !label.contains("invest", ignoreCase = true) &&
        !label.contains("debt", ignoreCase = true) &&
        !label.contains("loan", ignoreCase = true) &&
        !label.contains("repayment", ignoreCase = true) -> categoryIconVisual("Transfer")
    direction == MoneyDirection.INCOME &&
        (label.equals("Other", ignoreCase = true) ||
            label.equals("Uncategorized", ignoreCase = true)) -> categoryIconVisual("Income")
    else -> categoryIconVisual(label)
}
