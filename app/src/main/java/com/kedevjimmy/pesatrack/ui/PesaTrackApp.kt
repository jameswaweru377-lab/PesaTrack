package com.kedevjimmy.pesatrack.ui

import androidx.navigation.compose.currentBackStackEntryAsState

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.ui.screens.NEW_PAYSLIP
import com.kedevjimmy.pesatrack.ui.screens.monthStart
import com.kedevjimmy.pesatrack.ui.screens.readActivityCoreForMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.kedevjimmy.pesatrack.ui.components.AppScaffold
import com.kedevjimmy.pesatrack.ui.components.LocalAppNotificationsDestination
import com.kedevjimmy.pesatrack.ui.components.MainTab
import com.kedevjimmy.pesatrack.ui.screens.AccountDetailsRedesignScreen
import com.kedevjimmy.pesatrack.ui.screens.AccountActivityScreen
import com.kedevjimmy.pesatrack.ui.screens.AccountsScreen
import com.kedevjimmy.pesatrack.ui.screens.InvestmentsScreen
import com.kedevjimmy.pesatrack.ui.screens.MpesaServicesScreen
import com.kedevjimmy.pesatrack.ui.screens.LearntNamesScreen
import com.kedevjimmy.pesatrack.ui.screens.MoneyCheckScreen
import com.kedevjimmy.pesatrack.ui.screens.PutAwayScreen
import com.kedevjimmy.pesatrack.ui.screens.ActivityScreen
import com.kedevjimmy.pesatrack.ui.screens.ActivityScreenCache
import com.kedevjimmy.pesatrack.ui.screens.BillsRemindersScreen
import com.kedevjimmy.pesatrack.ui.screens.BudgetScreen
import com.kedevjimmy.pesatrack.ui.screens.DebtsScreen
import com.kedevjimmy.pesatrack.ui.screens.DataHealthScreen
import com.kedevjimmy.pesatrack.ui.screens.HistoricalImportScreen
import com.kedevjimmy.pesatrack.ui.screens.SortByNamePage
import com.kedevjimmy.pesatrack.ui.screens.FinancialInstitutionsRedesignScreen
import com.kedevjimmy.pesatrack.ui.screens.IdentityReviewScreen
import com.kedevjimmy.pesatrack.ui.screens.SalaryScreen
import com.kedevjimmy.pesatrack.ui.screens.PayrollJournalSheet
import com.kedevjimmy.pesatrack.ui.screens.HomeScreen
import com.kedevjimmy.pesatrack.ui.screens.HomeScreenCache
import com.kedevjimmy.pesatrack.ui.screens.MoneySetupScreen
import com.kedevjimmy.pesatrack.ui.screens.NotificationCenterScreen
import com.kedevjimmy.pesatrack.ui.screens.StatementIntelligenceDashboard
import com.kedevjimmy.pesatrack.ui.screens.MpesaConnectionScreen
import com.kedevjimmy.pesatrack.ui.screens.PayCycleActivityScreen
import com.kedevjimmy.pesatrack.ui.screens.PlanScreen
import com.kedevjimmy.pesatrack.ui.screens.ProfileScreen
import com.kedevjimmy.pesatrack.ui.screens.ReportsInsightsScreen
import com.kedevjimmy.pesatrack.ui.screens.SavingGoalsScreen
import com.kedevjimmy.pesatrack.ui.screens.BackupHomePage
import com.kedevjimmy.pesatrack.ui.screens.SmartOnboardingSetupScreen
import com.kedevjimmy.pesatrack.ui.screens.ReviewQuestionScreen
import com.kedevjimmy.pesatrack.ui.screens.TransactionDetailScreen
import com.kedevjimmy.pesatrack.ui.theme.ThemeMode
import com.kedevjimmy.pesatrack.ui.theme.MoreMonochromeTheme

@Composable
fun PesaTrackApp(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    setupComplete: Boolean,
    onWelcomeVisibilityChange: (Boolean) -> Unit = {},
    onSetupComplete: () -> Unit,
    salaryOpenRequest: Int = 0,
    billsOpenRequest: Int = 0,
    reviewOpenRequest: Int = 0,
    smartOpenRequest: Int = 0, smartKey: String = "", smartAction: String = "review", smartRevision: String = "",
    onSmartRequestHandled: () -> Unit = {},
    planningOpenRequest: Int = 0, planningRoute: String = "budgets",
    phonePageRequest: Int = 0, phonePageRoute: String = "", onPhoneRequestHandled: () -> Unit = {}
) {
    val navController = rememberNavController()
    val planScreenCache = remember { com.kedevjimmy.pesatrack.ui.screens.PlanScreenCache() }
    val accountsScreenCache = remember { com.kedevjimmy.pesatrack.ui.screens.AccountsScreenCache() }
    val debtsScreenCache = remember { com.kedevjimmy.pesatrack.ui.screens.DebtsScreenCache() }
    val homeScreenCache =
        remember {
            HomeScreenCache()
        }
    val activityScreenCache =
        remember {
            ActivityScreenCache()
        }

    LaunchedEffect(salaryOpenRequest, setupComplete) {
        if (salaryOpenRequest > 0 && setupComplete) navController.navigate("salary") { launchSingleTop = true }
    }

    LaunchedEffect(billsOpenRequest, setupComplete) {
        if (billsOpenRequest > 0 && setupComplete) navController.navigate("bills") { launchSingleTop = true }
    }

    LaunchedEffect(planningOpenRequest, setupComplete) {
        if(planningOpenRequest > 0 && setupComplete && planningRoute in setOf("budgets", "saving-goals")) navController.navigate(planningRoute) { launchSingleTop = true }
    }

    LaunchedEffect(phonePageRequest, setupComplete) {
        if (phonePageRequest > 0 && setupComplete && phonePageRoute in setOf(
                "bills", "salary", "budgets", "activity-attention", "saving-goals",
                "debts", "data-health", "backup-reminder", "accounts"
            )) {
            navController.navigate(phonePageRoute) { launchSingleTop = true }
            onPhoneRequestHandled()
        }
    }

    LaunchedEffect(reviewOpenRequest, setupComplete) {
        if (reviewOpenRequest > 0 && setupComplete)
            navController.navigate("activity-attention") { launchSingleTop = true }
    }

    LaunchedEffect(smartOpenRequest, setupComplete) {
        if (smartOpenRequest > 0 && setupComplete && smartKey.isNotBlank()) {
            navController.navigate("smart-review/${android.net.Uri.encode(smartKey)}?action=$smartAction&revision=${android.net.Uri.encode(smartRevision)}") { launchSingleTop = true }
            onSmartRequestHandled()
        }
    }

    fun navigateToTab(tab: MainTab) {
        val alreadyAtTab =
            navController.currentDestination
                ?.route == tab.route
        if (alreadyAtTab) {
            return
        }

        val returnedToExistingTab =
            navController.popBackStack(
                route = tab.route,
                inclusive = false
            )
        if (!returnedToExistingTab) {
            navController.navigate(
                tab.route
            ) {
                launchSingleTop = true
            }
        }
    }

    fun finishSetup() {
        onSetupComplete()
        navController.navigate(MainTab.HOME.route) {
            popUpTo("onboarding") { inclusive = true }
            launchSingleTop = true
        }
    }

    val startDestination =
        if (!setupComplete) {
            "onboarding"
        } else {
            MainTab.HOME.route
        }

    val currentEntry by navController.currentBackStackEntryAsState()
    // Warm Activity only after Home has settled at the current ledger revision.
    // The prefetch is cancelled when leaving Home, and all SQL is off the UI
    // thread. A stale or interrupted prefetch is never used for financial totals.
    val appContext = LocalContext.current.applicationContext
    val warmupRevision by LedgerUpdateBus.state.collectAsState()
    LaunchedEffect(currentEntry?.destination?.route, setupComplete, warmupRevision.revision) {
        if (!setupComplete || currentEntry?.destination?.route != MainTab.HOME.route)
            return@LaunchedEffect
        val revision = warmupRevision.revision
        // Wait for the Home money picture to finish before competing for the
        // shared ledger lock. Stop watching if the screen is too slow or fails.
        for (attempt in 0 until 24) {
            if (homeScreenCache.revision == revision && homeScreenCache.data != null) break
            delay(200L)
        }
        if (homeScreenCache.revision != revision || homeScreenCache.data == null)
            return@LaunchedEffect
        val month = activityScreenCache.selectedMonthEpochMs ?: monthStart(System.currentTimeMillis())
        if (activityScreenCache.coreFor(revision, month) != null ||
            (activityScreenCache.revision == revision &&
                activityScreenCache.selectedMonthEpochMs == month &&
                activityScreenCache.data != null)) return@LaunchedEffect
        try {
            val loaded = withContext(Dispatchers.IO) {
                readActivityCoreForMonth(appContext, month)
            }
            if (LedgerUpdateBus.state.value.revision == revision)
                activityScreenCache.saveCore(revision, month, loaded)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Preloading is best-effort; Activity retains its ordinary loader.
        }
    }


    LaunchedEffect(currentEntry?.destination?.route, setupComplete) {
        onWelcomeVisibilityChange((currentEntry?.destination?.route ?: startDestination) == "onboarding")
    }

    val balanceMask = rememberSaveable { mutableStateOf(false) }
    CompositionLocalProvider(com.kedevjimmy.pesatrack.ui.screens.LocalBalanceMask provides balanceMask,
        LocalAppNotificationsDestination provides {
        navController.navigate("notifications") { launchSingleTop = true }
    }) {
    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        composable("notifications") {
            AppScaffold(currentTab = MainTab.HOME, onTabSelected = ::navigateToTab,
                onProfileClick = { navController.navigate("profile") { launchSingleTop = true } },
                showTopBar = false) { padding ->
                NotificationCenterScreen(padding,
                    onBack = { navController.popBackStack() },
                    onOpen = { route ->
                        navController.navigate(route) { launchSingleTop = true }
                    })
            }
        }
        composable("smart-review/{key}?action={action}&revision={revision}", arguments = listOf(
            navArgument("key") { type = NavType.StringType },
            navArgument("action") { type = NavType.StringType; defaultValue = "review" },
            navArgument("revision") { type = NavType.StringType; defaultValue = "" }
        )) { entry ->
            AppScaffold(onProfileClick = { navController.navigate("profile") { launchSingleTop = true } }, onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } }, currentTab = MainTab.ACCOUNTS, onTabSelected = ::navigateToTab) { padding ->
                com.kedevjimmy.pesatrack.ui.screens.SmartNoticeReviewScreen(
                    padding, entry.arguments?.getString("key").orEmpty(),
                    entry.arguments?.getString("action") ?: "review",
                    onBack = { navController.popBackStack() },
                    onTransaction = { navController.navigate("transaction-detail/$it") },
                    expectedRevision = entry.arguments?.getString("revision").orEmpty())
            }
        }
        composable("onboarding") {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground
            ) {
                SmartOnboardingSetupScreen(
                    scaffoldPadding = PaddingValues(),
                    onDone = { finishSetup(); navController.navigate("quick-setup") }
                )
            }
        }

        composable("quick-setup") {
            com.kedevjimmy.pesatrack.ui.screens.PhaseFourQuickSetup(
                salary = { navController.navigate("salary") },
                payCycle = { navController.navigate("pay-cycle") },
                budget = { navController.navigate("budgets") },
                done = { navController.popBackStack() }
            )
        }

        composable("smart-onboarding-setup") {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground
            ) {
                SmartOnboardingSetupScreen(
                    scaffoldPadding =
                        PaddingValues(),
                    onDone = ::finishSetup
                )
            }
        }

        composable(MainTab.HOME.route) {
            AppScaffold(onProfileClick = { navController.navigate("profile") { launchSingleTop = true } },
                onNotificationsClick = { navController.navigate("notifications") { launchSingleTop = true } },
                onReviewClick = { navController.navigate("review") { launchSingleTop = true } },
                onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } },
                currentTab = MainTab.HOME,
                useBrownHome = true,
                onTabSelected = ::navigateToTab
            ) { padding ->
                HomeScreen(
                    scaffoldPadding = padding,
                    onSalaryClick = { navController.navigate("salary") },
                    onProfileClick = {
                        navController.navigate("profile")
                    },
                    onAttentionClick = {
                        navController.navigate("review") { launchSingleTop = true }
                    },
                    onActivityClick = {
                        navigateToTab(
                            MainTab.ACTIVITY
                        )
                    },
                    onTransactionClick = { id ->
                        navController.navigate(
                            "transaction-detail/$id"
                        )
                    },
                    onPlanClick = {
                        navigateToTab(MainTab.PLAN)
                    },
                    onAccountsClick = {
                        navigateToTab(
                            MainTab.ACCOUNTS
                        )
                    },
                    onAccountClick = { accountId -> navController.navigate("account-detail/$accountId") },
                    onBillsClick = {
                        navController.navigate("bills")
                    },
                    onGoalsClick = {
                        navController.navigate("saving-goals")
                    },
                    onBudgetClick = {
                        navController.navigate("budgets")
                    },
                    onReportsClick = {
                        navController.navigate("reports")
                    },
                    onMoneyCheckClick = { navController.navigate("money-check") { launchSingleTop = true } },
                    stateCache =
                        homeScreenCache
                )
            }
        }

        composable("salary") {
            AppScaffold(onProfileClick = { navController.navigate("profile") { launchSingleTop = true } }, onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } }, currentTab = null, showTopBar = false, onTabSelected = ::navigateToTab) { padding ->
                SalaryScreen(padding, onBack = { navController.popBackStack() },
                    onPayslip = { id -> navController.navigate("paycheck-analysis?payslip=" + android.net.Uri.encode(id ?: NEW_PAYSLIP)) })
            }
        }

        composable("paycheck-analysis?payslip={payslip}",
            arguments = listOf(androidx.navigation.navArgument("payslip") { nullable = true; defaultValue = null })) { entry ->
            AppScaffold(onProfileClick = { navController.navigate("profile") { launchSingleTop = true } }, onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } }, currentTab = null, showTopBar = false, onTabSelected = ::navigateToTab) { padding ->
                PayrollJournalSheet(
                    onDismiss = { navController.popBackStack() },
                    asPage = true,
                    startId = entry.arguments?.getString("payslip"),
                    scaffoldPadding = padding
                )
            }
        }

        composable(MainTab.ACCOUNTS.route) {
            AppScaffold(onProfileClick = { navController.navigate("profile") { launchSingleTop = true } }, onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } }, 
                currentTab = MainTab.ACCOUNTS,
                showTopBar = false,
                onTabSelected = ::navigateToTab
            ) { padding ->
                AccountsScreen(
                    stateCache = accountsScreenCache,
                    scaffoldPadding = padding,
                    onDebtsClick = { navController.navigate("debts") },
                    onOwedClick = { navController.navigate("debts?owed=true") },
                    onAccountClick = { accountId -> navController.navigate("account-detail/$accountId") },
                    onAddAccount = { navController.navigate("financial-institutions") },
                    onInvestments = { navController.navigate("investments") },
                    onPutAway = { navController.navigate("put-away") },
                    onActivity = { navController.navigate("account-activity") },
                    onServices = { navController.navigate("mpesa-services") }
                )
            }
        }

        composable("financial-institutions") {
            AppScaffold(currentTab = null, showTopBar = false, onTabSelected = ::navigateToTab) { padding ->
                FinancialInstitutionsRedesignScreen(padding) { navController.popBackStack() }
            }
        }

        composable("mpesa-services?add={add}", listOf(navArgument("add") { type = NavType.StringType; nullable = true })) { entry ->
            AppScaffold(currentTab = null, showTopBar = false, onTabSelected = ::navigateToTab) { padding ->
                MpesaServicesScreen(padding, entry.arguments?.getString("add"), { navController.popBackStack() },
                    { navController.navigate("account-detail/$it") }, { navController.navigate("debts") })
            }
        }

        composable("investments") {
            AppScaffold(currentTab = null, showTopBar = false, onTabSelected = ::navigateToTab) { padding ->
                InvestmentsScreen(padding) { navController.popBackStack() }
            }
        }

        composable("money-check") {
            AppScaffold(currentTab = null, showTopBar = false, onTabSelected = ::navigateToTab) { padding ->
                MoneyCheckScreen(padding) { navController.popBackStack() }
            }
        }

        composable("learnt-names") {
            AppScaffold(currentTab = null, showTopBar = false, onTabSelected = ::navigateToTab) { padding ->
                LearntNamesScreen(padding, { navController.popBackStack() }) { navController.navigate("review") { launchSingleTop = true } }
            }
        }

        composable("put-away") {
            AppScaffold(currentTab = null, showTopBar = false, onTabSelected = ::navigateToTab) { padding ->
                PutAwayScreen(padding) { navController.popBackStack() }
            }
        }

        composable("account-activity") {
            AppScaffold(currentTab = null, showTopBar = false, onTabSelected = ::navigateToTab) { padding ->
                AccountActivityScreen(padding, { navController.popBackStack() }) { id -> navController.navigate("transaction-detail/$id") }
            }
        }

        composable("debts?owed={owed}", listOf(navArgument("owed") { type = NavType.BoolType; defaultValue = false })) { entry ->
            AppScaffold(currentTab = null, showTopBar = false, onTabSelected = ::navigateToTab) { padding ->
                DebtsScreen(padding, { navController.popBackStack() }, debtsScreenCache, entry.arguments?.getBoolean("owed") == true)
            }
        }

        composable("budgets") {
            AppScaffold(onProfileClick = { navController.navigate("profile") { launchSingleTop = true } }, onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } }, 
                currentTab = null,
                showTopBar = false,
                onTabSelected = ::navigateToTab
            ) { padding ->
                BudgetScreen(
                    scaffoldPadding = padding,
                    onBack = { navController.popBackStack() }
                )
            }
        }

        composable(MainTab.ACTIVITY.route) {
            AppScaffold(onProfileClick = { navController.navigate("profile") { launchSingleTop = true } }, onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } }, 
                currentTab = MainTab.ACTIVITY,
                useBrownHome = true,
                onNotificationsClick = { navController.navigate("notifications") { launchSingleTop = true } },
                onTabSelected = ::navigateToTab,
                onStatementsClick = { navController.navigate("statement-activity") { launchSingleTop = true } }
            ) { padding ->
                ActivityScreen(
                    scaffoldPadding = padding,
                    onSalaryClick = { navController.navigate("salary") },
                    onPaycheckClick = { navController.navigate("paycheck-analysis") },
                    onStatementsClick = { navController.navigate("statement-activity") { launchSingleTop = true } },
                    onTransactionClick = { id ->
                        navController.navigate(
                            "transaction-detail/$id"
                        )
                    },
                    onOpenReview = { navController.navigate("review") { launchSingleTop = true } },
                    onIdentityReviewClick = {
                        navController.navigate(
                            "identity-review"
                        )
                    },
                    stateCache =
                        activityScreenCache
                )
            }
        }

        composable("review") {
            AppScaffold(onProfileClick = { navController.navigate("profile") { launchSingleTop = true } },
                currentTab = MainTab.HOME,
                onTabSelected = ::navigateToTab,
                showTopBar = false,
                useBrownHome = true
            ) { padding ->
                SortByNamePage(
                    scaffoldPadding = padding,
                    onBack = { navController.popBackStack() },
                    onTransactionClick = { id -> navController.navigate("transaction-detail/$id") },
                    onOtherChecks = { navController.navigate("activity-attention") { launchSingleTop = true } }
                )
            }
        }
        composable("activity-attention") {
            AppScaffold(onProfileClick = { navController.navigate("profile") { launchSingleTop = true } }, onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } }, 
                currentTab = MainTab.ACTIVITY,
                useBrownHome = true,
                onNotificationsClick = { navController.navigate("notifications") { launchSingleTop = true } },
                onTabSelected = ::navigateToTab,
                onStatementsClick = { navController.navigate("statement-activity") { launchSingleTop = true } }
            ) { padding ->
                ActivityScreen(
                    scaffoldPadding = padding,
                    onSalaryClick = { navController.navigate("salary") },
                    onPaycheckClick = { navController.navigate("paycheck-analysis") },
                    onStatementsClick = { navController.navigate("statement-activity") { launchSingleTop = true } },
                    onTransactionClick = { id ->
                        navController.navigate(
                            "transaction-detail/$id"
                        )
                    },
                    onIdentityReviewClick = {
                        navController.navigate(
                            "identity-review"
                        )
                    },
                    openNeedsAttention = true,
                    stateCache =
                        activityScreenCache
                )
            }
        }

        // Compatibility-only routes for restored navigation state from older builds.
        // Retired preview features stay inaccessible; old destinations redirect safely.
        composable("community") {
            LaunchedEffect(Unit) {
                navController.navigate(MainTab.MORE.route) {
                    popUpTo("community") { inclusive = true }
                    launchSingleTop = true
                }
            }
        }

        composable("goals") {
            LaunchedEffect(Unit) {
                navController.navigate("saving-goals") {
                    popUpTo("goals") { inclusive = true }
                    launchSingleTop = true
                }
            }
        }

        composable("goal-detail") {
            LaunchedEffect(Unit) {
                navController.navigate(MainTab.PLAN.route) {
                    popUpTo("goal-detail") { inclusive = true }
                    launchSingleTop = true
                }
            }
        }

        composable(MainTab.PLAN.route) {
            AppScaffold(
                onProfileClick = { navController.navigate("profile") { launchSingleTop = true } },
                onNotificationsClick = { navController.navigate("notifications") { launchSingleTop = true } },
                onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } },
                currentTab = MainTab.PLAN,
                onTabSelected = ::navigateToTab
            ) { padding ->
                PlanScreen(
                    onAddBill = { navController.navigate("bills?create=true") },
                    onDebtsClick = { navController.navigate("debts") },
                    stateCache = planScreenCache,
                    scaffoldPadding = padding,
                    onBudgetClick = {
                        navController.navigate(
                            "budgets"
                        )
                    },
                    onGoalsClick = {
                        navController.navigate(
                            "saving-goals"
                        )
                    },
                    onSalaryClick = {
                        navController.navigate(
                            "salary"
                        )
                    },
                    onBillsClick = { navController.navigate("bills") },
                    onPayCycleClick = { navController.navigate("pay-cycle") },
                    onInsightsClick = { navController.navigate("reports") }
                )
            }
        }

        composable("pay-cycle") {
            AppScaffold(
                onProfileClick = { navController.navigate("profile") { launchSingleTop = true } },
                onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } },
                currentTab = null,
                showTopBar = false,
                onTabSelected = ::navigateToTab
            ) { padding ->
                PayCycleActivityScreen(
                    scaffoldPadding = padding,
                    onCalendar = { navController.popBackStack() },
                    onSalaryClick = { navController.navigate("salary") },
                    onTransactionClick = { id -> navController.navigate("transaction-detail/" + id) }
                )
            }
        }

        // Old More deep links now lead to the Profile workspace.
        composable(MainTab.MORE.route) {
            LaunchedEffect(Unit) {
                navController.navigate("profile") {
                    popUpTo(MainTab.MORE.route) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }

        composable("statement-activity") {
            // Read-only PDF statement archive. Never invokes SMS imports or account updates.
            AppScaffold(
                currentTab = MainTab.MORE,
                onTabSelected = ::navigateToTab,
                onProfileClick = { navController.navigate("profile") { launchSingleTop = true } },
                onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } },
                onStatementsClick = { navController.navigate("statement-activity") { launchSingleTop = true } },
                showTopBar = false
            ) { padding ->
                StatementIntelligenceDashboard(
                    onDismiss = { navController.popBackStack() },
                    padding = padding,
                    onActivityTransactionClick = { id ->
                        navController.navigate("transaction-detail/$id")
                    }
                )
            }
        }

        composable("statement-import") {
            // Directly opens the existing issuer chooser and PDF/CSV importer.
            AppScaffold(
                currentTab = MainTab.MORE,
                onTabSelected = ::navigateToTab,
                onProfileClick = {
                    navController.navigate("profile") { launchSingleTop = true }
                },
                onStatementsClick = {
                    navController.navigate("statement-activity") { launchSingleTop = true }
                },
                showTopBar = false
            ) { padding ->
                StatementIntelligenceDashboard(
                    onDismiss = { navController.popBackStack() },
                    padding = padding,
                    startImport = true,
                    onActivityTransactionClick = { id ->
                        navController.navigate("transaction-detail/$id")
                    }
                )
            }
        }

        composable("reports") {
            AppScaffold(onProfileClick = { navController.navigate("profile") { launchSingleTop = true } }, onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } }, 
                currentTab = MainTab.MORE,
                showTopBar = false,
                onTabSelected = ::navigateToTab
            ) { padding ->
                ReportsInsightsScreen(
                    scaffoldPadding = padding,
                    onBack = {
                        navController.popBackStack()
                    },
                    onTransactionClick = { id -> navController.navigate("transaction-detail/$id") },
                    onPaycheckClick = { navController.navigate("paycheck-analysis") },
                    onReviewClick = {
                        navigateToTab(
                            MainTab.ACTIVITY
                        )
                    },
                    onStory = { ofYear, atMs -> navController.navigate("money-story/$ofYear/$atMs") { launchSingleTop = true } }
                )
            }
        }

        // The whole screen, without the tabs.
        composable("money-story/{ofYear}/{atMs}", listOf(navArgument("ofYear") { type = NavType.BoolType }, navArgument("atMs") { type = NavType.LongType })) { entry ->
            com.kedevjimmy.pesatrack.ui.screens.MoneyStoryPage(entry.arguments?.getBoolean("ofYear") == true, entry.arguments?.getLong("atMs") ?: 0L) { navController.popBackStack() }
        }

        composable("bills?create={create}", arguments = listOf(navArgument("create") {
            type = NavType.BoolType
            defaultValue = false
        })) { entry ->
            AppScaffold(onProfileClick = { navController.navigate("profile") { launchSingleTop = true } }, onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } }, 
                currentTab = null,
                showTopBar = false,
                onTabSelected = ::navigateToTab
            ) { padding ->
                BillsRemindersScreen(
                    startAdding = entry.arguments?.getBoolean("create") == true,
                    scaffoldPadding = padding,
                    onBack = { navController.popBackStack() }
                )
            }
        }

        composable("saving-goals") {
            AppScaffold(onProfileClick = { navController.navigate("profile") { launchSingleTop = true } }, onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } }, 
                currentTab = null,
                showTopBar = false,
                onTabSelected = ::navigateToTab
            ) { padding ->
                SavingGoalsScreen(
                    scaffoldPadding = padding,
                    onBack = { navController.popBackStack() }
                )
            }
        }

        composable(
            route = "account-detail/{accountId}",
            arguments = listOf(
                navArgument("accountId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val accountId =
                backStackEntry.arguments
                    ?.getString("accountId")
                    ?: return@composable
            AppScaffold(onProfileClick = { navController.navigate("profile") { launchSingleTop = true } }, onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } }, 
                currentTab = null,
                showTopBar = false,
                onTabSelected = ::navigateToTab
            ) { padding ->
                AccountDetailsRedesignScreen(
                    scaffoldPadding = padding,
                    accountId = accountId,
                    onAccountClick = { childId -> navController.navigate("account-detail/$childId") },
                    onBack = { navController.popBackStack() },
                    onTransactionClick = { id ->
                        navController.navigate("transaction-detail/$id")
                    },
                    onImportStatement = { navController.navigate("statement-import") },
                    onAddAccount = { navController.navigate("financial-institutions") },
                    onServices = { navController.navigate("mpesa-services" + it?.let { service -> "?add=${service.id}" }.orEmpty()) },
                    onInvestments = { navController.navigate("investments") },
                    onDebts = { navController.navigate("debts") }
                )
            }
        }

        composable(
            route = "transaction-detail/{transactionId}",
            arguments = listOf(
                navArgument("transactionId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val transactionId = backStackEntry.arguments?.getLong("transactionId")
                ?: return@composable
            AppScaffold(onProfileClick = { navController.navigate("profile") { launchSingleTop = true } }, onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } }, 
                currentTab = MainTab.ACTIVITY,
                onTabSelected = ::navigateToTab,
                showTopBar = false,
                useBrownHome = true
            ) { padding ->
                TransactionDetailScreen(
                    scaffoldPadding = padding,
                    transactionId = transactionId,
                    onBack = {
                        navController.popBackStack()
                    },
                    onTransactionClick = { id ->
                        navController.navigate(
                            "transaction-detail/$id"
                        )
                    },
                    onAccountClick = { accountId ->
                        navController.navigate(
                            "account-detail/$accountId"
                        )
                    }
                )
            }
        }

        composable(
            route = "profile?section={section}",
            arguments = listOf(navArgument("section") {
                type = NavType.StringType
                defaultValue = "home"
            })
        ) { entry ->
            val initialSection = entry.arguments?.getString("section") ?: "home"
            AppScaffold(
                onProfileClick = { navController.navigate("profile") { launchSingleTop = true } },
                onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } },
                onNotificationsClick = { navController.navigate("notifications") { launchSingleTop = true } },
                currentTab = MainTab.MORE,
                onTabSelected = ::navigateToTab,
                showTopBar = false
            ) { padding ->
                MoreMonochromeTheme { ProfileScreen(
                    scaffoldPadding = padding,
                    themeMode = themeMode,
                    onThemeModeChange = onThemeModeChange,
                    onBack = { navController.popBackStack() },
                    onAccountsClick = { navigateToTab(MainTab.ACCOUNTS) },
                    onDataHealthClick = { navController.navigate("data-health") },
                    onGoalsClick = { navController.navigate("saving-goals") },
                    onHistoricalImportClick = { navController.navigate("historical-import") },
                    onMoneyCheckClick = { navController.navigate("money-check") { launchSingleTop = true } },
                    onLearntNamesClick = { navController.navigate("learnt-names") { launchSingleTop = true } },
                    homeCache = homeScreenCache,
                    onPlanClick = { navigateToTab(MainTab.PLAN) },
                    onPayCycleClick = { navController.navigate("pay-cycle") },
                    onActivityClick = { navigateToTab(MainTab.ACTIVITY) },
                    onStatementsClick = { navController.navigate("statement-activity") { launchSingleTop = true } },
                    onReportsClick = { navController.navigate("reports") { launchSingleTop = true } },
                    onSmartRulesClick = { navController.navigate("smart-rules") },
                    onWellnessRoute = { target ->
                        when (target) {
                            "home" -> navigateToTab(MainTab.HOME)
                            "review" -> navController.navigate("activity-attention")
                            "bills", "debts" -> navController.navigate(target)
                            "reminders" -> navController.navigate("profile?section=notifications")
                            else -> Unit
                        }
                    },
                    initialPage = initialSection
                ) }
            }
        }

        composable("backup-reminder") {
            AppScaffold(
                onProfileClick = { navController.navigate("profile") { launchSingleTop = true } },
                onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } },
                currentTab = MainTab.MORE,
                showTopBar = false,
                onTabSelected = ::navigateToTab
            ) { padding ->
                BackupHomePage(padding, back = { navController.popBackStack() })
            }
        }

        composable("data-health") {
            AppScaffold(onProfileClick = { navController.navigate("profile") { launchSingleTop = true } }, onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } }, 
                currentTab = MainTab.MORE,
                onTabSelected = ::navigateToTab
            ) { padding ->
                MoreMonochromeTheme { DataHealthScreen(
                    scaffoldPadding = padding,
                    onBack = {
                        navController.popBackStack()
                    },
                    onIdentityReviewClick = {
                        navController.navigate(
                            "identity-review"
                        )
                    }
                ) }
            }
        }

        composable("identity-review") {
            AppScaffold(onProfileClick = { navController.navigate("profile") { launchSingleTop = true } }, onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } }, 
                currentTab = MainTab.MORE,
                onTabSelected = ::navigateToTab
            ) { padding ->
                MoreMonochromeTheme { IdentityReviewScreen(
                    scaffoldPadding = padding,
                    onBack = {
                        navController.popBackStack()
                    }
                ) }
            }
        }

        // Every setting now lives on Profile.
        composable("settings") {
            LaunchedEffect(Unit) {
                navController.navigate("profile?section=settings") {
                    popUpTo("settings") { inclusive = true }
                    launchSingleTop = true
                }
            }
        }

        composable("smart-rules") {
            AppScaffold(onProfileClick = { navController.navigate("profile") { launchSingleTop = true } }, onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } }, 
                currentTab = null,
                onTabSelected = ::navigateToTab
            ) { padding ->
                MoreMonochromeTheme { MoneySetupScreen(
                    scaffoldPadding = padding,
                    initialSetup = false,
                    onDone = { navController.popBackStack() },
                    onBack = { navController.popBackStack() }
                ) }
            }
        }

        composable("mpesa-connection") {
            AppScaffold(onProfileClick = { navController.navigate("profile") { launchSingleTop = true } }, onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } }, 
                currentTab = null,
                onTabSelected = ::navigateToTab
            ) { padding ->
                MoreMonochromeTheme { MpesaConnectionScreen(
                    scaffoldPadding = padding,
                    onBack = { navController.popBackStack() },
                    onImportHistoryClick = { navController.navigate("historical-import") }
                ) }
            }
        }

        composable("historical-import") {
            AppScaffold(onProfileClick = { navController.navigate("profile") { launchSingleTop = true } }, onPaycheckClick = { navController.navigate("paycheck-analysis") { launchSingleTop = true } }, 
                currentTab = null,
                onTabSelected = ::navigateToTab
            ) { padding ->
                HistoricalImportScreen(
                    scaffoldPadding = padding,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
    }
}
