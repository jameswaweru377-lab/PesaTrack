package com.kedevjimmy.pesatrack.ui.screens

import com.kedevjimmy.pesatrack.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedevjimmy.pesatrack.domain.model.MoneyAccount
import com.kedevjimmy.pesatrack.domain.rules.PlanSpendableAccount
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens

@Composable
internal fun HomeBalanceNotice(accounts: List<MoneyAccount>, balances: List<PlanSpendableAccount>) {
    var dismissed by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    val visible = balances.filter {
        !it.isProtected && it.provisional && it.id !in dismissed
    }.mapNotNull { balance ->
        accounts.firstOrNull { it.id == balance.id }?.let { it to balance }
    }
    if (visible.isEmpty()) return
    if (visible.size == 1) {
        val (account, balance) = visible.first()
        key(account.id) {
            BalanceNoticeCard(account, balance) {
                dismissed = ArrayList(dismissed + account.id)
            }
        }
        return
    }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val palette = homeColors()
    Column(verticalArrangement = Arrangement.spacedBy(PesaDesignTokens.compactGap)) {
        Surface(onClick = { expanded = !expanded }, color = palette.canvas) {
            Column {
                HorizontalDivider(color = palette.outline.copy(alpha = PesaDesignTokens.faintDividerAlpha))
                Row(
                    Modifier.fillMaxWidth()
                        .heightIn(min = PesaDesignTokens.minimumTouchTarget)
                        .padding(horizontal = PesaDesignTokens.compactGap),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PesaDesignTokens.sectionGap)
                ) {
                    Icon(Icons.Rounded.CheckCircleOutline, contentDescription = null,
                        tint = palette.coffee)
                    Text("${visible.size} accounts need balance review",
                        modifier = Modifier.weight(1f), color = palette.ink,
                        style = MaterialTheme.typography.titleSmall)
                    Icon(
                        Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Hide account notices" else "Review account notices",
                        tint = palette.coffee
                    )
                }
                HorizontalDivider(color = palette.outline.copy(alpha = PesaDesignTokens.faintDividerAlpha))
            }
        }
        if (expanded) visible.forEach { (account, balance) ->
            key(account.id) {
                BalanceNoticeCard(account, balance) {
                    dismissed = ArrayList(dismissed + account.id)
                }
            }
        }
    }
}

@Composable
private fun BalanceNoticeCard(
    account: MoneyAccount, balance: PlanSpendableAccount, onDismiss: () -> Unit
) {
    val palette = homeColors()
    val name = compactAccountLabel(account.name)
    val missing = balance.balanceMinor == null && !balance.conflicting
    var showMenu by remember { mutableStateOf(false) }
    var showBalance by rememberSaveable { mutableStateOf(false) }
    var showArchive by rememberSaveable { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(PesaDesignTokens.cardRadius),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            Modifier.padding(horizontal = PesaDesignTokens.cardContentPadding,
                vertical = PesaDesignTokens.compactGap),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = RoundedCornerShape(PesaDesignTokens.controlRadius),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.AccountBalanceWallet,
                            contentDescription = null,
                            tint = palette.coffee,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink
                    )
                    Text(
                        if (missing) "No balance recorded" else "Balance needs checking",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Balance options for $name",
                            tint = palette.coffee)
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.acc_put_this_away)) }, onClick = {
                            showMenu = false
                            showArchive = true
                        })
                        DropdownMenuItem(text = { Text("Dismiss") }, onClick = {
                            showMenu = false
                            onDismiss()
                        })
                    }
                }
            }
            Button(
                onClick = { showBalance = true },
                modifier = Modifier.heightIn(min = PesaDesignTokens.minimumTouchTarget),
                shape = RoundedCornerShape(PesaDesignTokens.controlRadius),
                colors = ButtonDefaults.buttonColors(containerColor = palette.coffee)
            ) {
                Text(if (missing) "Add balance  →" else "Update balance  →")
            }
        }
    }
    if (showBalance) AccountBalanceCheckSheet(account.id) { showBalance = false }
    if (showArchive) PutAwayDialog(account, putAway = true) { showArchive = false }
}
