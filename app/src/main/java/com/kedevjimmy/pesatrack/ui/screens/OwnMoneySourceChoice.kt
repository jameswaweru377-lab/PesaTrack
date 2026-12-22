package com.kedevjimmy.pesatrack.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.StoredTransaction
import com.kedevjimmy.pesatrack.data.local.UnseenMoneyStore
import com.kedevjimmy.pesatrack.domain.model.MoneyAccount
import com.kedevjimmy.pesatrack.ui.theme.PesaDesignTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Where received money came from. Nothing is chosen for the person: [ready] waits for their answer. */
internal class OwnMoneySource(private val asked: Boolean) {
    /** Null while the accounts load. */
    var accounts by mutableStateOf<List<MoneyAccount>?>(if (asked) null else emptyList())
    var accountId by mutableStateOf<String?>(null)
    var answered by mutableStateOf(false)
    val ready: Boolean get() = !asked || answered || accounts?.isEmpty() == true
}

/** [transaction] is null, or not money in, when there is nothing to ask. */
@Composable
internal fun rememberOwnMoneySource(transaction: StoredTransaction?): OwnMoneySource {
    val context = LocalContext.current
    val asked = transaction?.canNameSource == true
    val source = remember(transaction?.id, asked) { OwnMoneySource(asked) }
    LaunchedEffect(source) {
        if (asked) source.accounts = try {
            withContext(Dispatchers.IO) { UnseenMoneyStore(context).ownAccounts().filter { it.id != transaction?.accountId } }
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (_: Exception) { emptyList() }
    }
    return source
}

@Composable
internal fun OwnMoneySourceChoice(source: OwnMoneySource, busy: Boolean) {
    val accounts = source.accounts
    if (accounts == null) { CircularProgressIndicator(); return }
    if (accounts.isEmpty()) return
    Text(stringResource(R.string.review_own_money_from), Modifier.padding(top = PesaDesignTokens.compactGap),
        style = MaterialTheme.typography.titleSmall)
    (accounts.map { it.id to it.name } + (null to stringResource(R.string.review_own_money_elsewhere))).forEach { (id, name) ->
        Row(Modifier.fillMaxWidth().heightIn(min = PesaDesignTokens.minimumTouchTarget)
            .clickable(enabled = !busy, role = Role.RadioButton) { source.accountId = id; source.answered = true },
            verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = source.answered && source.accountId == id, onClick = null)
            Text(name)
        }
    }
}
