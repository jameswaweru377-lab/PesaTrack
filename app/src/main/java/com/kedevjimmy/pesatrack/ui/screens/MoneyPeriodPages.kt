package com.kedevjimmy.pesatrack.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.*
import com.kedevjimmy.pesatrack.domain.model.MoneyAccount
import com.kedevjimmy.pesatrack.domain.onboarding.OnboardingSalarySuggestion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Whether money is counted by month now. It reads the salary on this phone, so call it off the main thread. */
internal fun countsByMonth(context: android.content.Context): Boolean =
    MoneyPeriod.byMonth(context, hasPayday = RuleStore.get(context).listRules(true).any { it.startsPayCycle })

/** Profile's page for the same two boxes that first-time setup asks. */
@Composable
internal fun MoneyPeriodPage(padding: PaddingValues, back: () -> Unit) {
    val context = LocalContext.current
    var byMonth by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) {
        byMonth = try { withContext(Dispatchers.IO) { countsByMonth(context) }
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (_: Exception) { false }
    }
    PlanFormPage(R.string.count_title, stringResource(R.string.count_line), padding, back, "count-page") {
        byMonth?.let { chosen -> item { MoneyPeriodChoice(chosen) { byMonth = it; MoneyPeriod.choose(context, it) } } }
        item {
            Text(stringResource(R.string.count_after), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** First-time setup: who pays, how much, when, and how to count. It can be skipped, and is when a salary is already set up. */
@Composable
internal fun OnboardingSalaryStep(suggestion: OnboardingSalarySuggestion?, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var accounts by remember { mutableStateOf<List<MoneyAccount>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val failed = stringResource(R.string.salary_save_failed)
    val finish by rememberUpdatedState(onDone)
    BackHandler(enabled = accounts == null) {}
    LaunchedEffect(Unit) {
        val found = try {
            withContext(Dispatchers.IO) {
                if (RuleStore.get(context).listRules(true).any { it.startsPayCycle }) emptyList()
                else {
                    val owned = FinancialUnderstandingStore.get(context).confirmedAccountIds()
                    AccountStore.get(context).listAccounts().filter {
                        com.kedevjimmy.pesatrack.domain.rules.AccountDisplayPolicy.isConfirmedOwned(it, owned, includeCash = true)
                    }
                }
            }
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (_: Exception) { emptyList() }
        if (found.isEmpty()) finish() else accounts = found
    }
    val own = accounts ?: return OnboardingSortingPage(null, null)
    SalarySetupPage(null, suggestion?.label.orEmpty(), suggestion?.representativeAmountMinor, own,
        suggestion?.accountId?.takeIf { id -> own.any { it.id == id } } ?: own.singleOrNull()?.id.orEmpty(), byMonth = false, busy = busy, error = error,
        padding = PaddingValues(), onBack = { if (!busy) onDone() }, onSkip = onDone) { setup ->
        if (busy) return@SalarySetupPage
        busy = true; error = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val rule = SalaryReceiptRepository(context).saveSource(null, setup.payer, setup.accountId, setup.usualMinor, setup.startDay, setup.endDay)
                    // They have just said who pays them, so salary already imported is marked too.
                    TransactionStore.get(context).reapplyRule(rule)
                    MoneyPeriod.choose(context, setup.byMonth)
                }
                onDone()
            } catch (cancelled: CancellationException) { throw cancelled
            } catch (_: Exception) {
                android.util.Log.e("PesaTrackSalary", "Could not save salary during setup")
                error = failed
            } finally { busy = false }
        }
    }
}
