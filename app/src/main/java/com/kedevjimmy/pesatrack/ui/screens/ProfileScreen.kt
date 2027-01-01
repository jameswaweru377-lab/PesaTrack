package com.kedevjimmy.pesatrack.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.ui.theme.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Counts returns to this page, so choices made in the phone's own settings show at once. */
@Composable
internal fun returnsToPage(): Int {
    var returns by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { returns++; onPauseOrDispose {} }
    return returns
}

/** Profile and the pages inside it. [initialPage] opens one of them directly; Back then leaves Profile. */
@Composable
fun ProfileScreen(
    scaffoldPadding: PaddingValues,
    onBack: () -> Unit,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeModeChange: (ThemeMode) -> Unit = {},
    onAccountsClick: () -> Unit = {},
    onDataHealthClick: () -> Unit = {},
    onGoalsClick: () -> Unit = {},
    onHistoricalImportClick: () -> Unit = {},
    onMoneyCheckClick: () -> Unit = {},
    onLearntNamesClick: () -> Unit = {},
    homeCache: HomeScreenCache? = null,
    onPlanClick: () -> Unit = {},
    onPayCycleClick: () -> Unit = {},
    onActivityClick: () -> Unit = {},
    onStatementsClick: () -> Unit = {},
    onReportsClick: () -> Unit = {},
    onSmartRulesClick: () -> Unit = {},
    initialPage: String = "home",
    onWellnessRoute: (String) -> Unit = {}
) {
    val context = LocalContext.current
    // The pages opened so far, oldest first, so Back always returns to where the person came from.
    var path by rememberSaveable(initialPage) { mutableStateOf(initialPage) }
    val page = path.substringAfterLast('/')
    val open = { next: String -> path = "$path/$next" }
    val back = { if ('/' in path) path = path.substringBeforeLast('/') else onBack() }
    val revision by LedgerUpdateBus.state.collectAsState()
    BackHandler(onBack = back)
    when (page) {
        "personal" -> PersonalDetailsScreen(scaffoldPadding, back)
        "habits", "routine" -> WellnessPage(scaffoldPadding, back, homeCache, revision.revision, page == "routine") { destination ->
            when (destination) {
                "routine" -> open("routine")
                "activity" -> onActivityClick()
                "accounts" -> onAccountsClick()
                "reports" -> onReportsClick()
                "goals" -> onGoalsClick()
                "salary" -> onPayCycleClick()
                "home", "bills", "debts", "review", "reminders" -> onWellnessRoute(destination)
                else -> onPlanClick()
            }
        }
        "security" -> AppLockPage(scaffoldPadding, back, open)
        "backup" -> BackupHomePage(scaffoldPadding, back)
        "count" -> MoneyPeriodPage(scaffoldPadding, back)
        "appearance" -> ProfileAppearancePage(scaffoldPadding, back, themeMode, onThemeModeChange)
        "notifications" -> RemindersPage(scaffoldPadding, back)
        "support" -> HelpPage(scaffoldPadding, back, onDataHealthClick, { open("access") }, { open("privacy") }, onHistoricalImportClick)
        "about" -> ProfileAboutPage(scaffoldPadding, back, open)
        "privacy" -> PrivacyPage(scaffoldPadding, back, open)
        "archive" -> StatementArchivePrivacyPage(scaffoldPadding, back)
        "access" -> MoneyAccessPage(scaffoldPadding, back, onHistoricalImportClick, onMoneyCheckClick, onLearntNamesClick)
        "policy" -> LegalInformationPage(scaffoldPadding, back, LegalNotice.PRIVACY)
        "terms" -> LegalInformationPage(scaffoldPadding, back, LegalNotice.TERMS)
        "financial_notice" -> LegalInformationPage(scaffoldPadding, back, LegalNotice.FINANCIAL)
        else -> {
            val returns = returnsToPage()
            var habits by remember(revision.revision, homeCache) { mutableStateOf<ProfileMoneyHabitsPresentation?>(null) }
            var byMonth by remember { mutableStateOf<Boolean?>(null) }
            LaunchedEffect(revision.revision) {
                byMonth = try { withContext(Dispatchers.IO) { countsByMonth(context) }
                } catch (cancelled: CancellationException) { throw cancelled
                } catch (_: Exception) { null }
            }
            LaunchedEffect(revision.revision, homeCache) {
                habits = try {
                    withContext(Dispatchers.IO) { presentProfileMoneyHabits(profileFinancialSignals(context, homeCache, revision.revision)) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    presentProfileMoneyHabits(null)
                }
            }
            ProfileHome(scaffoldPadding, remember(returns) { readProfileCare(context) }, habits, startAtSettings = initialPage == "settings", open = open,
                onReports = onReportsClick, onStatements = onStatementsClick,
                onPayCycle = onPayCycleClick, onSorting = onSmartRulesClick, byMonth = byMonth)
        }
    }
}
