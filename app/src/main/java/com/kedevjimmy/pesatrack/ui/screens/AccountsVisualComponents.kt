package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.data.local.PaydayBalanceQuality
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.domain.rules.AccountIdentityPresentation
import com.kedevjimmy.pesatrack.ui.theme.Amber
import com.kedevjimmy.pesatrack.ui.theme.AmberSoft
import com.kedevjimmy.pesatrack.ui.theme.AquaSoft
import com.kedevjimmy.pesatrack.ui.theme.AuroraAqua
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import com.kedevjimmy.pesatrack.ui.theme.Rose
import com.kedevjimmy.pesatrack.ui.theme.RoseSoft
import com.kedevjimmy.pesatrack.ui.theme.Sky
import com.kedevjimmy.pesatrack.ui.theme.SkySoft
import com.kedevjimmy.pesatrack.ui.theme.VioletSoft

/** All marks are rendered locally; the app never fetches provider imagery. [small] is a round logo that sits beside a name. */
@Composable
internal fun AccountProviderMark(name: String, modifier: Modifier = Modifier, small: Boolean = false) {
    val lower = name.lowercase()
    val localLogo = when {
        "kcb" in lower || "m-pesa go" in lower -> null // Neither is the standalone M-Pesa wallet.
        "ziidi" in lower -> R.drawable.investment_ziidi_mark
        "m-pesa" in lower || "mpesa" in lower -> R.drawable.pesatrack_provider_mpesa
        "equity" in lower -> R.drawable.pesatrack_provider_equity
        "absa" in lower -> R.drawable.pesatrack_provider_absa
        "i&m" in lower -> R.drawable.pesatrack_provider_im
        else -> null
    }
    val (label, bg, ink) = when {
        "kcb" in lower -> Triple("KCB", SkySoft, Sky)
        "m-pesa go" in lower -> Triple("GO", SkySoft, Sky)
        "pochi" in lower -> Triple("P", AmberSoft, Amber)
        lower == "mali" -> Triple("M", SkySoft, Sky)
        "fuliza" in lower -> Triple("F", AmberSoft, Amber)
        "faraja" in lower -> Triple("F", RoseSoft, Rose)
        "ratiba" in lower -> Triple("R", VioletSoft, MaterialTheme.colorScheme.primary)
        "shiriki" in lower -> Triple("S", AquaSoft, AuroraAqua)
        "tunza" in lower -> Triple("T", VioletSoft, MaterialTheme.colorScheme.primary)
        "m-pesa" in lower || "mpesa" in lower -> Triple("M-PESA", AquaSoft, AuroraAqua)
        "equity" in lower -> Triple("EQUITY", RoseSoft, Rose)
        "co-operative" in lower || "co-op" in lower -> Triple("COOP", AquaSoft, AuroraAqua)
        "absa" in lower -> Triple("absa", RoseSoft, Rose)
        "i&m" in lower -> Triple("I&M", SkySoft, Sky)
        "cash" in lower -> Triple("▣", AquaSoft, AuroraAqua)
        "lock" in lower -> Triple("▤", VioletSoft, MaterialTheme.colorScheme.primary)
        "shwari" in lower -> Triple("◇", VioletSoft, MaterialTheme.colorScheme.primary)
        "branch" in lower || "loan" in lower -> Triple("↗", AmberSoft, Amber)
        else -> Triple("▤", VioletSoft, MaterialTheme.colorScheme.primary)
    }
    Surface(modifier = modifier.size(if (small) 24.dp else 46.dp), shape = if (small) CircleShape else RoundedCornerShape(PesaDesignTokens.iconRadius), color = bg) {
        Box(contentAlignment = Alignment.Center) {
            if (localLogo != null) {
                Image(painter = painterResource(localLogo), contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(if (small) 2.dp else 4.dp))
            } else {
                // A drawn logo keeps its size; the name beside it follows the phone's text size.
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, 1f)) { Text(if (small) label.take(1) else label, color = ink,
                    style = if (small || label.length > 3) MaterialTheme.typography.labelSmall
                        else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold, maxLines = 1) }
            }
        }
    }
}

internal data class AccountDisplayLine(
    val name: String, val accountId: String?, val type: AccountType,
    val balanceMinor: Long?, val quality: PaydayBalanceQuality?, val observedAt: Long? = null
)

/** Keep separately selected M-Shwari and Lock Savings visible, never merge their unknowns. */
internal fun accountDisplayLines(entries: List<AccountBalancePresentation>): List<AccountDisplayLine> =
    entries.flatMap { entry ->
        val group = entry.group
        if (group.displayName.equals("M-Shwari", ignoreCase = true) && entry.components.size > 1) {
            entry.components.map { component ->
                val locked = component.label.contains("lock", ignoreCase = true)
                val account = group.accounts.firstOrNull {
                    it.name.contains("lock", ignoreCase = true) == locked
                }
                AccountDisplayLine(component.label, account?.id, AccountType.SAVINGS,
                    component.balanceMinor, component.quality, component.observedAtEpochMs)
            }
        } else {
            val title = if (group.displayName.equals("M-Shwari", ignoreCase = true) &&
                group.accounts.size == 1 && group.accounts.single().name.contains("lock", true)) {
                group.accounts.single().name
            } else AccountIdentityPresentation.title(group)
            listOf(AccountDisplayLine(title,
                group.accounts.firstOrNull()?.id, group.type, entry.balanceMinor, entry.quality, entry.observedAtEpochMs))
        }
    }

/** The two sides of Debts. */
@Composable
internal fun DebtDirectionSelector(owedToMe: Boolean, onIowe: () -> Unit, onOwedToMe: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.medium, color = scheme.surfaceVariant) {
        Row(Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(false to R.string.debts_i_owe, true to R.string.debts_owed_to_me).forEach { (isReceivable, label) ->
                val chosen = owedToMe == isReceivable
                Surface(selected = chosen, onClick = if (isReceivable) onOwedToMe else onIowe,
                    modifier = Modifier.weight(1f).heightIn(min = PesaDesignTokens.minimumTouchTarget), shape = MaterialTheme.shapes.small,
                    color = if (chosen) scheme.primary else scheme.surfaceVariant, contentColor = if (chosen) scheme.onPrimary else scheme.onSurfaceVariant) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
        }
    }
}
