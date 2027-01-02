package com.kedevjimmy.pesatrack.ui

import com.kedevjimmy.pesatrack.data.local.StatementShelf
import com.kedevjimmy.pesatrack.data.local.StatementShelfReader
import com.kedevjimmy.pesatrack.domain.everyday.StatementRange
import com.kedevjimmy.pesatrack.domain.everyday.StatementRow
import com.kedevjimmy.pesatrack.domain.statements.StatementEvidenceCorrelationPolicy
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.inspector.WindowInspector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import android.content.res.Configuration
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.kedevjimmy.pesatrack.R
import com.kedevjimmy.pesatrack.data.local.AccountOwnershipConsentStore
import com.kedevjimmy.pesatrack.data.local.BudgetStore
import com.kedevjimmy.pesatrack.data.local.PaydaySnapshotStore
import com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase
import com.kedevjimmy.pesatrack.domain.model.AccountType
import com.kedevjimmy.pesatrack.data.local.AccountStore
import com.kedevjimmy.pesatrack.data.local.EverydayMoneyStore
import com.kedevjimmy.pesatrack.data.local.FinancialProgress
import com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus
import com.kedevjimmy.pesatrack.data.local.PayCycleSnapshot
import com.kedevjimmy.pesatrack.data.local.ProgressItem
import com.kedevjimmy.pesatrack.data.local.SalaryReceipt
import com.kedevjimmy.pesatrack.data.local.TransactionStore
import com.kedevjimmy.pesatrack.domain.model.TransactionCategory
import com.kedevjimmy.pesatrack.ui.screens.*
import com.kedevjimmy.pesatrack.ui.theme.PesaTrackTheme
import com.kedevjimmy.pesatrack.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Actual native Compose screens rendered against synthetic local data, never a concept redraw. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33], qualifiers = "w390dp-h844dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
open class EmeraldRenderEvidenceTest {
    protected open val narrowLargeText = false
    protected open val evidenceSuffix = ""
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val dark = mutableStateOf(false)

    private fun label(id: Int) = context.getString(id)
    @Before fun freshSyntheticDatabase() {
        if (narrowLargeText) RuntimeEnvironment.setFontScale(2f)
        // Some stores are kept for the whole app run, so without this they would read the previous test's database.
        com.kedevjimmy.pesatrack.ingestion.resetIngestionStores()
        context.getSharedPreferences("balance_account_visibility", Context.MODE_PRIVATE).edit().clear().commit()
        context.deleteDatabase("pesatrack.db")
        context.deleteDatabase("pesatrack_statement_activity.db")
        com.kedevjimmy.pesatrack.ui.theme.AppColorThemes.choose(context,
            com.kedevjimmy.pesatrack.ui.theme.AppColorTheme.WAVE)
    }

    /** Stores kept for the whole run would otherwise hand this test's database to the next class. */
    @org.junit.After fun leaveNothingBehind() = com.kedevjimmy.pesatrack.ingestion.resetIngestionStores()

    /**
     * Keeps a recent made-up payment inside this month, in the same order, on the first days of a month. Some pages
     * follow the computer's zone and some follow Kenya, so it is this month in both.
     */
    private fun thisMonth(at: Long): Long {
        val start = listOf(java.util.TimeZone.getDefault(), com.kedevjimmy.pesatrack.domain.rules.LedgerClock.zone).maxOf { zone ->
            java.util.Calendar.getInstance(zone).apply {
                set(java.util.Calendar.DAY_OF_MONTH, 1); set(java.util.Calendar.HOUR_OF_DAY, 0)
                set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
        return if (at >= start) at else start + (at - (start - 40 * 86_400_000L)) / 100_000
    }

    private fun fixture(): Long {
        val consent = AccountOwnershipConsentStore(context)
        val wallet = consent.createOwnedAccount("Example M-Pesa wallet", AccountType.MOBILE_WALLET)
        val bank = consent.createOwnedAccount("Example bank", AccountType.BANK)
        val savings = consent.createOwnedAccount("Example savings", AccountType.SAVINGS)
        val now = System.currentTimeMillis() - 60_000
        val accounts = AccountStore.get(context)
        accounts.updateDetails(wallet.id, "0700000000", 4230000, now + 1000)
        accounts.updateDetails(bank.id, "SYNTHETIC001", 8120000, now + 1000)
        accounts.updateDetails(savings.id, "SYNTHETIC002", 2500000, now + 1000)
        val store = EverydayMoneyStore(context)
        store.addEntry("visual-fixture-in", wallet.id, 13500000, thisMonth(now - 86400000),
            "Example income", TransactionCategory.INCOME.name, true)
        store.addEntry("visual-fixture-out", wallet.id, 485000, thisMonth(now),
            "Example supermarket", TransactionCategory.GROCERIES.name, false)
        store.addEntry("visual-fixture-bills", wallet.id, 390000, thisMonth(now - 2 * 86400000L),
            "Example electricity", TransactionCategory.ELECTRICITY.name, false)
        store.addEntry("visual-fixture-transport", bank.id, 225000, thisMonth(now - 4 * 86400000L),
            "Example bus", TransactionCategory.TRANSPORT.name, false)
        BudgetStore.get(context).save(TransactionCategory.GROCERIES.name, 2200000)
        BudgetStore.get(context).save(TransactionCategory.TRANSPORT.name, 1500000)
        context.getSharedPreferences("pesatrack_preferences", Context.MODE_PRIVATE).edit()
            .putString("profile_name", "Example Owner").commit()
        return TransactionStore.get(context).recent().first { it.counterparty == "Example supermarket" }.id
    }

    protected fun render(screen: @Composable () -> Unit) {
        compose.setContent {
            val density = LocalDensity.current
            val configuration = Configuration(LocalConfiguration.current).apply { if (narrowLargeText) fontScale = 2f }
            CompositionLocalProvider(LocalConfiguration provides configuration,
                LocalDensity provides (if (narrowLargeText) Density(density.density, 2f) else density)) {
                PesaTrackTheme(darkTheme = dark.value) { Surface { screen() } }
            }
        }
        compose.waitForIdle()
    }
    private fun capture(name: String, overlay: Boolean = false, colours: Int = 20) {
        compose.waitForIdle()
        val bitmap = compose.runOnIdle {
            // PixelCopy requests a hardware redraw that Robolectric cannot complete;
            // draw the actual attached Android window's Compose view to native Canvas.
            val decor = compose.activity.window.decorView
            val view = if (overlay) WindowInspector.getGlobalWindowViews().lastOrNull { it.width > 100 && it.height > 100 } ?: decor else decor
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                view.draw(Canvas(it))
            }
        }
        assertTrue("Nonempty rendering required", bitmap.width > 100 && bitmap.height > 100)
        val colors = HashSet<Int>()
        for (y in 0 until bitmap.height step 8) for (x in 0 until bitmap.width step 8) colors.add(bitmap.getPixel(x,y))
        assertTrue("Screenshot must not be a blank surface: $name", colors.size > colours)
        val directory = File("build/emerald-visual-evidence").apply { mkdirs() }
        File(directory, "$name$evidenceSuffix.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun captureModes(name: String, overlay: Boolean = false) {
        capture("$name-light", overlay)
        compose.runOnIdle { dark.value = true }
        capture("$name-dark", overlay)
    }
    protected fun ready(text: String) {
        val shown = { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
        if (narrowLargeText) {
            // Text that loads on screen is left where it is; only text still missing is looked for by scrolling.
            try { compose.waitUntil(3000) { shown() } }
            catch (_: ComposeTimeoutException) { compose.waitUntil(20_000) { shown() || scrolledTo(text) } }
        } else compose.waitUntil(20_000) { shown() }
    }
    /** False while the page is still loading: there is nothing to scroll yet, or the text is not in it. */
    private fun scrolledTo(text: String) =
        try { compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText(text, substring = true)); true }
        catch (_: AssertionError) { false }

    @Test fun welcome() {
        val talk = mutableIntStateOf(0)
        render { PesaTrackWelcomePage(talk.intValue) {} }
        ready(label(R.string.welcome_safe_spend_get_started))
        captureModes("07-welcome")
        for (next in 1 until moneyTalkCount) {
            compose.runOnIdle { talk.intValue = next; dark.value = next % 2 == 0 }
            capture("07-welcome-talk-${next + 1}")
        }
    }
    @Test fun smsConsent() {
        render { OnboardingMessagesPage(null, {}, {}, {}) }
        ready(label(R.string.emerald_sms_title))
        captureModes("08-sms-consent")
    }
    @Test fun profileSetup() {
        render { OnboardingLocalProfilePage {} }
        ready(label(R.string.profile_setup_title))
        captureModes("13-profile-setup")
    }
    @Test fun createPin() {
        render { OnboardingPinPage(R.string.profile_setup_pin, R.string.profile_setup_pin_hint, "2468", {}, null,
            R.string.profile_setup_pin_next, onBack = {}, fingerprint = true) {} }
        captureModes("16-create-pin")
    }
    @Test fun readingMessages() {
        render { OnboardingDarkScanPage(importing = true, phase = "Finding your accounts…") }
        captureModes("14-reading-messages")
    }
    @Test fun accountsFound() {
        val wallet = com.kedevjimmy.pesatrack.domain.model.FinancialInstitutionDirectory.options
            .first { it.reference.providerKey == "SAFARICOM_MPESA" }.reference
        val sources = listOf(DetectedSetupSource("M-Pesa", "Wallet", 320, wallet)) + listOf("Equity" to 14, "KCB" to 1).map { (name, count) ->
            val found = com.kedevjimmy.pesatrack.domain.model.FinancialInstitutionDirectory.search(name)
                .first { !OnboardingInstitutionPresentationPolicy.isSafaricomProduct(it.reference.providerKey) }
            DetectedSetupSource(found.reference.displayName, "Bank", count, found.reference)
        }
        render { ReviewDiscoveryPage(sources, sources.take(2).map { it.reference.entityKey }.toSet(),
            onToggleAccount = { _, _ -> }, onSelectInstitution = { _, _ -> }, onContinue = {}, mpesaPhone = "+254712345678") }
        ready(label(R.string.onboarding_accounts_title))
        captureModes("15-accounts-found")
    }
    private val halfRead = com.kedevjimmy.pesatrack.ingestion.HistoricalImportProgress(212, 1_339, 0, 0, 0, 0)
    @Test fun sortingPayments() {
        render { OnboardingSortingPage(halfRead, 2) }
        ready(label(R.string.onboarding_sorting_title))
        captureModes("17-sorting-payments")
    }
    @Test fun importStopped() {
        render { OnboardingStoppedPage(halfRead, {}, {}) }
        ready(label(R.string.onboarding_stopped_title))
        captureModes("18-import-stopped")
    }
    @Test fun quickSetup() {
        render { PhaseFourQuickSetup({}, {}, {}, {}) }
        ready(label(R.string.emerald_quick_title))
        captureModes("09-quick-setup")
    }
    /** Plan reads only this cache, so every name, amount and date here is made up. */
    private fun showPlan(cash: Long, planned: Boolean, isNew: Boolean = false) {
        val day = 86_400_000L
        val now = System.currentTimeMillis()
        fun bill(name: String, amount: Long, inDays: Int) = com.kedevjimmy.pesatrack.domain.rules.SalaryForecastBill(name, name, amount,
            com.kedevjimmy.pesatrack.domain.rules.SalaryForecastBillCadence.MONTHLY,
            dayOfMonth = java.util.Calendar.getInstance(com.kedevjimmy.pesatrack.domain.rules.LedgerClock.zone)
                .apply { timeInMillis = now + inDays * day }.get(java.util.Calendar.DAY_OF_MONTH))
        fun budget(name: String, spent: Long, limit: Long) = ProgressItem(name, name, spent, limit, isCalendarMonthBudget = true)
        val empty = PayCycleSnapshot(null, 0, 0, 0, 0, 0, 0, 0, null, null, emptyList(), null,
            unexplainedFundingGapMinor = if (isNew) 0L else 145_000L)
        val cache = PlanScreenCache().apply {
            revision = LedgerUpdateBus.state.value.revision
            data = PlanReferenceData(empty,
                recurring = if (isNew) emptyList() else listOf(com.kedevjimmy.pesatrack.domain.recurring.RecurringPatternCandidate(
                    "example", "example", "Example TV", TransactionCategory.OTHER.name, 280_000L, 4, 30, now, now + 9 * day,
                    com.kedevjimmy.pesatrack.domain.recurring.RecurringPatternConfidence.HIGH, 1L, null, null, null)),
                budgets = emptyList(), goals = emptyList(), bills = emptyList(),
                financialProgress = if (isNew) FinancialProgress(1, emptyList(), emptyList()) else FinancialProgress(1,
                    listOf(budget("Home", 1_750_000, 2_000_000), budget("Shopping", 1_420_000, 1_800_000),
                        budget("Transport", 460_000, 600_000), budget("Eating out", 390_000, 350_000)),
                    listOf(ProgressItem("laptop", "Laptop", 1_200_000, 4_000_000))),
                debts = if (isNew) PlanDebts(PlanDebtState.NONE) else PlanDebts(PlanDebtState.OWED, 770_000),
                salaries = if (isNew) emptyList() else listOf(65, 65, 62, 60, 60, 60).mapIndexed { index, thousand ->
                    SalaryReceipt(index.toLong(), thousand * 100_000L, now - (13 + 30L * index) * day, "Example employer", null, false) },
                hasBills = !isNew,
                accountBalances = listOf(com.kedevjimmy.pesatrack.domain.rules.PlanSpendableAccount("wallet", cash, false)),
                moneyLeftCommitments = com.kedevjimmy.pesatrack.domain.rules.MoneyLeftCommitments(
                    bills = if (isNew) emptyList() else listOf(bill("Home Wi-Fi", 250_000, 5), bill("Water", 120_000, 7), bill("School club", 250_000, 13)),
                    setAsideMinor = if (isNew) 0L else 200_000L,
                    confirmedPaydayEpochMs = if (planned) now + 17 * day else null,
                    cycleStartEpochMs = if (planned) now - 13 * day else null))
        }
        render { PlanScreen(PaddingValues(), stateCache = cache) }
    }
    private var tapped: String? = null
    private var held: String? = null

    /** Home in one moment. Every name, amount and date is made up. */
    private fun showHome(data: HomeSafeHeroData, spent: List<Long?>, hidden: Boolean = false, ask: Boolean = false) {
        val starts = homeDayStarts(System.currentTimeMillis())
        val week = spent.mapIndexed { index, amount -> HomeDay(starts[index], amount, 0L, emptyList(), true) }
        val month = homeMonth(mapOf("Home" to 1_750_000L, "Shopping" to 1_270_000L, "Transport" to 460_000L, "Eating out" to 390_000L,
            "OTHER" to 150_000L), { it }, homeWeekSpent(week), 0L)
        render {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.verticalScroll(rememberScrollState())) {
                HomeMoneyHero(data, week, false, com.kedevjimmy.pesatrack.ui.screens.HomeSpent(3_275_000L, 28_640_000L), hidden, {}, question = if (!ask) null else ({ com.kedevjimmy.pesatrack.ui.screens.HomeSalaryQuestion({}, {}) })) { HomeQuickActions(3, {}, {}, {}, {}) }
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(horizontal = 16.dp).padding(top = 10.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                    com.kedevjimmy.pesatrack.ui.screens.HomeAccounts(listOf("M-Pesa" to 624_000L, "Equity Bank Kenya" to null, "I&M Bank Kenya" to 1_987_055L)
                        .map { com.kedevjimmy.pesatrack.ui.screens.HomeAccount(it.first, it.first, it.second, starts.last() - 3 * 86_400_000L) }, hidden,
                        {}, { tapped = it }) { held = it }
                    HomeUpcoming(hidden, listOf(ReferenceUpcomingEntry("Home Wi-Fi", "Mon 28 December", "KES 2,500", false),
                        ReferenceUpcomingEntry("Payday", "24 to 28 January", "In 23 days", true, amountIsWords = true)), {}, {}, {})
                    com.kedevjimmy.pesatrack.ui.screens.HomeWeekCard(week,
                        com.kedevjimmy.pesatrack.ui.screens.HomeWeek(month, 1_290_000L, emptyList()), hidden) {}
                }
            }
        }
        compose.waitForIdle()
    }
    private val homeWeek = listOf<Long?>(90_000, 140_000, 230_000, 310_000, 50_000, 176_000, 64_000)
    private val homeKnown = HomeSafeHeroData(1_845_000, 17, 108_500, null, false, false)
    @Test fun homeJars() {
        showHome(homeKnown, homeWeek)
        captureModes("98-home")
        compose.runOnIdle { dark.value = false }
        compose.onNodeWithText("Payday").performScrollTo()
        captureModes("98-home-lower")
    }
    @Test fun planKeepsTheAmountWhileScrolling() {
        showPlan(2_665_000, planned = true)
        val bar = hasContentDescription(label(R.string.home_safe_title) + ", KES", substring = true)
        compose.onNode(bar).assertDoesNotExist()
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText(label(R.string.saying_plan)))
        compose.onNode(bar).assertIsDisplayed()
        captureModes("30-plan-scrolled")
        compose.onNode(bar).performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(bar).fetchSemanticsNodes().isEmpty() }
    }
    @Test fun homeAccountCards() {
        showHome(homeKnown, homeWeek)
        val cards = listOf("M-Pesa", "Equity Bank", "I&M Bank").map { compose.onNode(hasText(it) and hasClickAction()).performScrollTo() }
        val heights = cards.map { it.fetchSemanticsNode().size.height }
        assertEquals("One height", 1, heights.toSet().size)
        compose.onAllNodesWithText("Kenya", substring = true).assertCountEquals(0)
        cards[1].performClick()
        compose.runOnIdle { assertEquals("Equity Bank Kenya", tapped) }
        cards[2].performTouchInput { longClick() }
        compose.runOnIdle { assertEquals("I&M Bank Kenya", held) }
        capture("98-home-accounts")
    }
    @Test fun homeCountdownIsNotHiddenWithTheAmounts() {
        showHome(homeKnown, homeWeek, hidden = true)
        compose.onNodeWithText("In 23 days").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("KES 2,500").assertCountEquals(0)
    }
    @Test fun homeWithoutPayday() { showHome(homeKnown.copy(daysToPayday = null, perDayMinor = null), homeWeek); captureModes("98-home-no-payday") }
    @Test fun homeHeavyDay() { showHome(homeKnown.copy(daysToPayday = null, perDayMinor = null, partial = true), homeWeek.dropLast(1) + 430_000L); captureModes("98-home-heavy-day") }
    @Test fun homeShort() { showHome(homeKnown.copy(moneyLeftMinor = 0, perDayMinor = 0, shortfallMinor = 320_000), homeWeek); captureModes("98-home-short") }
    @Test fun homeHidden() { showHome(homeKnown, homeWeek, hidden = true); captureModes("98-home-hidden") }
    @Test fun homeLongAmounts() { showHome(homeKnown.copy(moneyLeftMinor = 124_845_050), listOf(0, null, 23_045_050, 1_231_000, 0, 1_045_075, 11_250_025)); captureModes("98-home-long") }
    private val usualDays = com.kedevjimmy.pesatrack.domain.rules.ExpectedPayWindow(
        java.time.Instant.parse("2027-01-24T21:00:00Z").toEpochMilli(), java.time.Instant.parse("2027-01-28T20:00:00Z").toEpochMilli())
    @Test fun homeUsualDays() { showHome(homeKnown.copy(payday = usualDays, stage = com.kedevjimmy.pesatrack.domain.rules.SalaryStage.WAITING), homeWeek); captureModes("98-home-usual-days") }
    @Test fun homeSalaryDue() { showHome(homeKnown.copy(payday = usualDays, stage = com.kedevjimmy.pesatrack.domain.rules.SalaryStage.DUE), homeWeek, ask = true); captureModes("98-home-salary-due") }
    @Test fun homeSalaryLate() { showHome(homeKnown.copy(daysToPayday = null, perDayMinor = null, stage = com.kedevjimmy.pesatrack.domain.rules.SalaryStage.LATE), homeWeek, ask = true); captureModes("98-home-salary-late") }
    @Test fun homeByMonth() { showHome(homeKnown.copy(daysToPayday = null, daysLeftInMonth = 17), homeWeek); captureModes("98-home-by-month") }
    @Test fun homeSheets() {
        val left = com.kedevjimmy.pesatrack.domain.rules.MoneyLeftPolicy.calculate(
            listOf(com.kedevjimmy.pesatrack.domain.rules.PlanSpendableAccount("wallet", 2_665_000, false)),
            com.kedevjimmy.pesatrack.domain.rules.MoneyLeftCommitments(undatedMinor = listOf(620_000), setAsideMinor = 200_000), System.currentTimeMillis())
        render { HomeMoneyLeftSheet(left, false, {}, {}, {}) }
        captureModes("98-home-sheet", overlay = true)
    }
    @Test fun planRoadToPayday() {
        showPlan(2_665_000, planned = true)
        ready(label(R.string.home_safe_title))
        captureModes("19-plan-road")
        compose.runOnIdle { dark.value = false }
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText(label(R.string.saying_plan)))
        captureModes("20-plan-lower")
    }
    @Test fun planWithoutPayday() {
        showPlan(2_665_000, planned = false, isNew = true)
        ready(label(R.string.plan_tell_payday))
        captureModes("21-plan-new")
    }
    @Test fun planShortOfMoney() {
        showPlan(500_000, planned = true)
        ready(label(R.string.home_safe_title))
        captureModes("22-plan-short")
    }
    @Test fun planPaydayForm() {
        showPlan(2_665_000, planned = true)
        compose.onNodeWithContentDescription(label(R.string.plan_change_payday)).performClick()
        ready(label(R.string.planning_salary))
        captureModes("23-plan-payday")
    }
    @Test fun planBudgets() {
        fixture()
        val wallet = AccountStore.get(context).listAccounts(false).first { it.type == AccountType.MOBILE_WALLET }.id
        EverydayMoneyStore(context).addEntry("visual-fixture-lunch", wallet, 390_000, System.currentTimeMillis() - 60_000,
            "Example cafe", TransactionCategory.EATING_OUT.name, false)
        BudgetStore.get(context).save(TransactionCategory.EATING_OUT.name, 350_000)
        BudgetStore.get(context).save(TransactionCategory.ELECTRICITY.name, 450_000)
        render { BudgetScreen(PaddingValues(), {}) }
        ready("3,900 of 3,500")
        captureModes("24-plan-budgets")
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Eating out", substring = true))
        compose.onAllNodesWithText("Eating out").onFirst().performClick()
        ready(label(R.string.plan_remove))
        capture("24-plan-budget-sheet", overlay = true)
    }
    @Test fun planBudgetsEmpty() {
        render { BudgetScreen(PaddingValues(), {}) }
        ready(label(R.string.budgets_none))
        captureModes("25-plan-budgets-new")
    }
    @Test fun planBills() {
        fixture()
        val rules = com.kedevjimmy.pesatrack.data.local.PlanningRuleRepository(context)
        val prefs = context.getSharedPreferences("bill_schedules", Context.MODE_PRIVATE).edit()
        listOf(Triple("Home Wi-Fi", 250_000L, 28), Triple("Water", 120_000L, 30), Triple("Example electricity", 390_000L, 4))
            .forEach { (name, amount, day) -> prefs.putInt("day:${rules.save(name, name, amount, true, null).id}", day) }
        prefs.commit()
        render { BillsRemindersScreen(scaffoldPadding = PaddingValues(), onBack = {}) }
        ready("Home Wi-Fi")
        captureModes("26-plan-bills")
        compose.runOnIdle { dark.value = false }
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Add bill by voice"))
        captureModes("27-plan-bills-lower")
    }
    @Test fun planGoals() {
        val jars = listOf(
            GoalJar("laptop", "New laptop", 900_000, 300_000, 4_500_000, completedSavings = listOf(300_000, 300_000, 300_000)),
            GoalJar("rainy", "Emergency money", 300_000, 100_000, 3_000_000),
            GoalJar("trip", "Diani trip", 120_000, 60_000, null))
        render { GoalJarsPage(jars, null, PaddingValues(), {}, {}, {}, {}) }
        ready("New laptop")
        captureModes("28-plan-goals")
    }
    /** Six invented salaries, the last one 13 days ago, and a payday 17 days away. */
    private fun salaryFixture() {
        fixture()
        val day = 86_400_000L
        val now = System.currentTimeMillis()
        val rules = com.kedevjimmy.pesatrack.data.local.RuleStore.get(context)
        val bank = AccountStore.get(context).listAccounts(false).first { it.name == "Example bank" }.id
        val rule = rules.save(name = "Salary", counterpartyContains = "", counterpartyExact = "SAVANNA TRADERS", displayLabel = "Savanna Traders",
            category = TransactionCategory.INCOME, direction = com.kedevjimmy.pesatrack.domain.model.MoneyDirection.INCOME,
            preset = com.kedevjimmy.pesatrack.domain.model.RulePreset.SALARY, startsPayCycle = true, accountId = bank,
            payWindowStartDay = 8, payWindowEndDay = 12, plannedAmountMinor = 6_500_000)
        val water = com.kedevjimmy.pesatrack.data.local.PlanningRuleRepository(context).save("Example water", "Example water", 120_000, true, null)
        context.getSharedPreferences("bill_schedules", Context.MODE_PRIVATE).edit().putInt("day:${water.id}",
            java.util.Calendar.getInstance(com.kedevjimmy.pesatrack.domain.rules.LedgerClock.zone).apply { timeInMillis = now + 5 * day }
                .get(java.util.Calendar.DAY_OF_MONTH)).commit()
        val salaries = com.kedevjimmy.pesatrack.data.local.SalaryReceiptRepository(context)
        listOf(65, 65, 62, 60, 60, 60).forEachIndexed { index, thousand ->
            val extra = com.kedevjimmy.pesatrack.data.local.SalaryExtra(500_000, com.kedevjimmy.pesatrack.data.local.SalaryExtraKind.BONUS).takeIf { index == 0 }
            val at = now - (13 + 30L * index) * day
            val amount = thousand * 100_000L + (extra?.amountMinor ?: 0L)
            assertTrue(salaries.recordManualSalary(amount, at, rule, extra))
            if (index < 2) {
                val off = listOf(com.kedevjimmy.pesatrack.domain.payroll.PayrollLineType.TAX to 1_095_000L, com.kedevjimmy.pesatrack.domain.payroll.PayrollLineType.NSSF to 432_000L,
                    com.kedevjimmy.pesatrack.domain.payroll.PayrollLineType.HEALTH to 243_000L, com.kedevjimmy.pesatrack.domain.payroll.PayrollLineType.HOUSING_LEVY to 133_000L)
                // The older payslip says 5,000 more than what came in.
                val net = amount + if (index == 1) 500_000L else 0L
                com.kedevjimmy.pesatrack.data.local.PayrollJournalStore(context).save(com.kedevjimmy.pesatrack.domain.payroll.PayrollDraft("Savanna Traders",
                    com.kedevjimmy.pesatrack.domain.payroll.PayslipMatchPolicy.salaryMonth(at, 8, 12), net + off.sumOf { it.second }, net,
                    com.kedevjimmy.pesatrack.domain.payroll.PayrollSource.MANUAL, off.map { com.kedevjimmy.pesatrack.domain.payroll.PayrollLine(it.first.title,
                        it.first, com.kedevjimmy.pesatrack.domain.payroll.PayrollLineRole.EMPLOYEE_DEDUCTION, it.second) }), true, null)
            }
        }
        com.kedevjimmy.pesatrack.data.local.SalaryForecastRepository(context).confirm(now + 17 * day, 6_500_000, null, 0,
            com.kedevjimmy.pesatrack.data.local.PayCycleStore.get(context).snapshot(now).cycle?.startTransactionId)
    }
    @Test fun planPayday() {
        salaryFixture()
        render { PayCycleActivityScreen(PaddingValues(), {}, {}, {}) }
        ready(label(R.string.cycle_not_balance))
        captureModes("29-plan-payday-page")
        compose.runOnIdle { dark.value = false }
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Example supermarket"))
        captureModes("30-plan-payday-lower")
    }
    @Test fun planSalary() {
        salaryFixture()
        render { SalaryScreen(PaddingValues()) }
        ready(label(R.string.salary_last))
        captureModes("31-plan-salary")
        lower("31-plan-salary-lower", label(R.string.salary_add_payslip))
    }
    @Test fun planSalarySetup() {
        fixture()
        val bank = AccountStore.get(context).listAccounts(false).filter { it.name == "Example bank" }
        render { com.kedevjimmy.pesatrack.ui.screens.SalarySetupPage(com.kedevjimmy.pesatrack.ui.screens.SalarySetup("", "", 0, 25, 28, false), "Savanna Traders",
            6_500_000, bank, bank.first().id, false, false, null, PaddingValues(), {}) {} }
        ready(label(R.string.salary_who))
        captureModes("32-salary-setup")
        lower("32-salary-setup-lower", label(R.string.salary_save))
    }
    @Test fun salaryQuestion() {
        val rule = com.kedevjimmy.pesatrack.domain.model.SmartRule("salary", "", TransactionCategory.INCOME, displayLabel = "Savanna Traders", plannedAmountMinor = 6_500_000)
        render { com.kedevjimmy.pesatrack.ui.screens.SalaryQuestion(rule, "Example bank", emptyList(), null, false, null, {}, {}, {},
            java.time.Instant.parse("2026-12-26T04:42:00Z").toEpochMilli()) }
        compose.onNodeWithText("Bonus").performScrollTo().performClick()
        compose.onNodeWithTag("salary-extra").performTextInput("5000")
        compose.onNodeWithText(label(R.string.salary_ask)).performScrollTo()
        captureModes("33-salary-question")
        compose.runOnIdle { dark.value = false }
        compose.onNodeWithText(label(R.string.salary_not_yet)).performScrollTo()
        captureModes("33-salary-question-lower")
    }
    @Test fun payslip() {
        salaryFixture()
        render { com.kedevjimmy.pesatrack.ui.screens.PayrollJournalSheet({}, asPage = true) }
        ready(label(R.string.payslip_says))
        captureModes("34-payslip")
        lower("34-payslip-lower", label(R.string.payslip_type))
    }
    @Test fun moneyPeriod() {
        salaryFixture()
        render { com.kedevjimmy.pesatrack.ui.screens.MoneyPeriodPage(PaddingValues()) {} }
        ready(label(R.string.count_payday))
        captureModes("35-count-money")
    }
    @Test fun planDebts() {
        fun lender(name: String) = com.kedevjimmy.pesatrack.domain.interpretation.FinancialAccountReference(entityKey = "synthetic:$name",
            displayName = name, providerKey = "synthetic:$name", accountTypeHint = AccountType.OTHER,
            ownershipHint = com.kedevjimmy.pesatrack.domain.interpretation.AccountOwnershipHint.USER_OWNED,
            nature = com.kedevjimmy.pesatrack.domain.interpretation.FinancialAccountNature.LIABILITY)
        fun repay(name: String, amount: Long, left: Long, at: Long) = com.kedevjimmy.pesatrack.data.local.DebtStore.get(context).recordRepayment(
            com.kedevjimmy.pesatrack.domain.interpretation.DebtRepaymentEventFact(amountMinor = amount, liability = lender(name), fundingAccount = null,
                completion = if (left == 0L) com.kedevjimmy.pesatrack.domain.interpretation.DebtCompletion.FULL
                    else com.kedevjimmy.pesatrack.domain.interpretation.DebtCompletion.PARTIAL, outstandingAfterMinor = left,
                availableCreditAfterMinor = null, walletBalanceAfterMinor = null,
                confidence = com.kedevjimmy.pesatrack.domain.interpretation.InterpretationConfidence.HIGH), null, "invented-$name", null, "TEST", at)
        val now = System.currentTimeMillis()
        val store = com.kedevjimmy.pesatrack.data.local.DebtStore.get(context)
        store.recordObservedOutstanding(lender("Example loans"), 850_000, now - 20 * 86_400_000L)
        repay("Example loans", 200_000, 650_000, now - 11 * 86_400_000L)
        store.recordObservedOutstanding(lender("Example overdraft"), 120_000, now - 2 * 86_400_000L)
        store.recordObservedOutstanding(lender("Example lender"), 400_000, now - 20 * 86_400_000L)
        repay("Example lender", 400_000, 0, now - 5 * 86_400_000L)
        render { DebtsScreen(PaddingValues(), {}) }
        ready("Example loans")
        captureModes("33-plan-debts")
        compose.runOnIdle { dark.value = false }
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText(label(R.string.saying_debt)))
        capture("34-plan-debts-lower")
    }
    private val today get() = System.currentTimeMillis()
    private fun daysAgo(days: Long) = today - days * 86_400_000L

    /** Real account names with invented numbers and amounts. */
    private fun ownedAccount(key: String, number: String?, balance: Long?, days: Long = 0): String {
        val option = com.kedevjimmy.pesatrack.domain.model.FinancialInstitutionDirectory.options.first { it.reference.providerKey == key }
        val id = com.kedevjimmy.pesatrack.data.local.FinancialUnderstandingStore.get(context).setInstitutionOwned(option.reference, number)!!
        AccountStore.get(context).updateDetails(id, number, balance, daysAgo(days) - 60_000)
        return id
    }
    private fun entry(token: String, account: String, amount: Long, days: Long, name: String, category: TransactionCategory, income: Boolean = false) =
        EverydayMoneyStore(context).addEntry(token, account, amount,
            (daysAgo(days) - 3_600_000).let { if (days < 28) thisMonth(it) else it }, name, category.name, income)
    private fun sql(statement: String) = PesaTrackDatabase.get(context).writableDatabase.execSQL(statement)
    private fun invest(ticker: String, shares: Long, days: Long, stage: com.kedevjimmy.pesatrack.domain.interpretation.SemanticInvestmentStage, code: String) {
        val span = com.kedevjimmy.pesatrack.domain.interpretation.MessageSpan(0, 1)
        com.kedevjimmy.pesatrack.data.local.InvestmentStore.get(context).record(com.kedevjimmy.pesatrack.domain.interpretation.SemanticInvestmentFact(
            com.kedevjimmy.pesatrack.domain.interpretation.SemanticInvestmentAction.BUY, stage, shares * 1_000_000, ticker, ticker, shares * 1_900, span, span),
            setOf(code), "invented-$code", null, "TEST", daysAgo(days))
    }
    private fun accountsFixture(): String {
        val mpesa = ownedAccount("SAFARICOM_MPESA", "0700000000", 1_245_000)
        val equity = ownedAccount("KENYAN_BANK_EQUITY", "0100000000000", 4_820_000)
        val coop = ownedAccount("KENYAN_BANK_COOPERATIVE", "0110000000000", 231_000, 130)
        val saving = ownedAccount("NCBA_MSHWARI_SAVINGS", null, 1_500_000)
        ownedAccount("KCB_MPESA_SAVINGS", null, null)
        entry("invented-shop", mpesa, 85_000, 0, "Example supermarket", TransactionCategory.GROCERIES)
        entry("invented-bus", mpesa, 10_000, 1, "Example bus", TransactionCategory.TRANSPORT)
        entry("invented-move", mpesa, 500_000, 1, "Example move", TransactionCategory.OTHER)
        entry("invented-save", mpesa, 200_000, 2, "Example save", TransactionCategory.OTHER)
        entry("invented-pay", equity, 6_500_000, 3, "Savanna Traders", TransactionCategory.INCOME, true)
        entry("invented-old", coop, 40_000, 125, "Example shop", TransactionCategory.GROCERIES)
        sql("UPDATE transactions SET direction = 'TRANSFER', linked_account_id = '$equity', fee_minor = 2500 WHERE counterparty = 'Example move'")
        sql("UPDATE transactions SET direction = 'TRANSFER', linked_account_id = '$saving' WHERE counterparty = 'Example save'")
        sql("UPDATE transactions SET category = 'SALARY' WHERE counterparty = 'Savanna Traders'")
        val executed = com.kedevjimmy.pesatrack.domain.interpretation.SemanticInvestmentStage.EXECUTED
        invest("SCOM", 100, 90, executed, "FAKEA1"); invest("SCOM", 30, 60, executed, "FAKEA2"); invest("SCOM", 20, 30, executed, "FAKEA3")
        invest("KPLC", 200, 50, executed, "FAKEB1"); invest("KPLC", 100, 20, executed, "FAKEB2")
        invest("ZIIDI", 5_000, 10, executed, "FAKEC1")
        invest("KCB", 40, 1, com.kedevjimmy.pesatrack.domain.interpretation.SemanticInvestmentStage.ORDER_SUBMITTED, "FAKED1")
        com.kedevjimmy.pesatrack.data.local.DebtStore.get(context).recordObservedOutstanding(
            com.kedevjimmy.pesatrack.domain.interpretation.FinancialAccountReference(entityKey = "synthetic:lender", displayName = "Example loans",
                providerKey = "synthetic:lender", accountTypeHint = AccountType.OTHER,
                ownershipHint = com.kedevjimmy.pesatrack.domain.interpretation.AccountOwnershipHint.USER_OWNED,
                nature = com.kedevjimmy.pesatrack.domain.interpretation.FinancialAccountNature.LIABILITY), 650_000, daysAgo(4))
        lend("Brian Sample", "0700000001", 300_000, 20, 100_000)
        lend("Achieng Sample", null, 150_000, 8, 0)
        lend("Otieno Sample", null, 80_000, 40, 80_000)
        return mpesa
    }
    private fun lend(name: String, phone: String?, amount: Long, days: Long, back: Long) {
        val store = com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore(context)
        store.record(null, name, phone, com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore.LENT, amount, daysAgo(days))
        val id = store.people().first { it.name == name }.id
        if (back > 0) store.record(id, name, phone, com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore.REPAID, back, daysAgo(days - 5))
    }
    private fun lower(name: String, text: String) {
        compose.runOnIdle { dark.value = false }
        compose.onAllNodes(hasScrollAction() and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.ScrollToIndex)).onFirst()
            .performScrollToNode(hasText(text, substring = true))
        capture(name)
    }

    @Test fun accountsPage() {
        accountsFixture()
        render { AccountsScreen(PaddingValues()) }
        ready("Equity")
        captureModes("40-accounts")
        compose.runOnIdle { dark.value = false }
        compose.onAllNodesWithText(label(R.string.acc_put_away)).assertCountEquals(0)
        compose.onNode(hasText("Equity") and hasClickAction()).performScrollTo().performTouchInput { longClick() }
        ready(label(R.string.acc_open))
        val choices = listOf(R.string.acc_open, R.string.acc_archive).map { compose.onNode(hasText(label(it)) and hasClickAction()) }
        assertEquals("Two buttons of one size", 1, choices.map { it.fetchSemanticsNode().size }.toSet().size)
        capture("40-accounts-held", overlay = true, colours = 4)
        choices[1].performClick()
        compose.onNodeWithText(context.getString(R.string.acc_put_away_title, "Equity Bank")).assertExists()
        compose.onNode(hasText(label(R.string.acc_archive)) and hasClickAction()).performClick()
        // The row was on screen when it was held, so it is waited for there before looking further down.
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Equity").fetchSemanticsNodes().isEmpty() }
        ready(label(R.string.acc_put_away))
        compose.onAllNodesWithText("Equity").assertCountEquals(0)
        compose.onAllNodesWithText(label(R.string.acc_open)).assertCountEquals(0)
        lower("40-accounts-archived", label(R.string.acc_put_away))
        lower("40-accounts-scrolled", label(R.string.acc_adds_up))
        compose.onNode(hasContentDescription(label(R.string.acc_all) + ", KES", substring = true)).assertIsDisplayed()
        lower("41-accounts-debts", label(R.string.acc_owed))
        lower("42-accounts-asleep", label(R.string.acc_still_use))
        compose.onNodeWithText(label(R.string.acc_still_use)).performScrollTo().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText(label(R.string.acc_still_use)).fetchSemanticsNodes().isEmpty() }
    }
    private fun checkedBalance(account: String, balance: Long, days: Long) =
        sql("INSERT INTO account_balance_observations (observation_key, entity_key, account_id, balance_minor, confidence, observed_at_epoch_ms, source_kind, created_at_epoch_ms) " +
            "VALUES ('check-$account-$days', 'user-account:$account', '$account', $balance, 'HIGH', ${daysAgo(days)}, 'user_balance_check', ${daysAgo(days)})")
    private fun accountNamed(part: String) = AccountStore.get(context).listAccounts(true).first { part in it.name }.id
    @Test fun accountsCheckedList() {
        val mpesa = accountsFixture()
        ownedAccount("KENYAN_BANK_KCB", "0120000000000", 90_000)
        checkedBalance(mpesa, 1_245_000, 5)
        checkedBalance(accountNamed("Equity"), 4_820_000, 1)
        checkedBalance(accountNamed("Co-op"), 231_000, 50)
        render { AccountsScreen(PaddingValues()) }
        ready(label(R.string.chk_yesterday))
        ready(label(R.string.chk_never))
        compose.onNodeWithText(context.getString(R.string.chk_count, 1, 3)).assertExists()
        compose.onAllNodesWithText(label(R.string.acc_worked_out)).assertCountEquals(0)
        captureModes("128-accounts-checked")
    }
    @Test fun accountsCheckBalance() {
        accountsFixture()
        val equity = accountNamed("Equity")
        checkedBalance(equity, 11_320_000, 40)
        checkedBalance(equity, 4_820_000, 1)
        val page = { compose.onAllNodes(hasScrollAction() and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.ScrollToIndex)).onFirst() }
        render { AccountDetailsRedesignScreen(PaddingValues(), equity, {}, {}, {}, {}) }
        val no = hasText(label(R.string.chk_no)) and hasClickAction()
        ready(context.getString(R.string.chk_ask, "your bank", "48,200"))
        captureModes("129-account-check-ask")
        compose.runOnIdle { dark.value = false }
        // Hidden amounts can be shown, never agreed to.
        compose.onNodeWithContentDescription(label(R.string.plan_hide_amounts)).performClick()
        compose.onAllNodes(no).assertCountEquals(0)
        page().performScrollToNode(hasText(label(R.string.plan_show_amounts)))
        compose.onNode(hasText(label(R.string.plan_show_amounts)) and hasClickAction()).performClick()
        page().performScrollToNode(no)
        compose.onNode(no).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("47600")
        compose.onNodeWithText(context.getString(R.string.chk_less, "600")).assertExists()
        capture("130-account-check-sheet", overlay = true, colours = 4)
        compose.onNode(hasText(label(R.string.chk_save)) and hasClickAction()).performScrollTo().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText(label(R.string.chk_today)).fetchSemanticsNodes().isNotEmpty() }
        captureModes("131-account-checked")
        compose.runOnIdle { dark.value = false }
        page().performScrollToNode(hasText(context.getString(R.string.chk_unexplained, "600")))
        lower("132-account-past-checks", context.getString(R.string.chk_less_had, "600"))
        page().performScrollToNode(hasText(label(R.string.chk_add_it)))
        compose.onNode(hasText(label(R.string.chk_add_it)) and hasClickAction()).performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasSetTextAction() and hasText("600")).fetchSemanticsNodes().isNotEmpty() }
        capture("133-account-check-add", overlay = true, colours = 4)
    }
    @Test fun accountsCheckYes() {
        accountsFixture()
        val equity = accountNamed("Equity")
        render { AccountDetailsRedesignScreen(PaddingValues(), equity, {}, {}, {}, {}) }
        ready(label(R.string.chk_yes))
        compose.onNode(hasText(label(R.string.chk_yes)) and hasClickAction()).performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText(label(R.string.chk_today)).fetchSemanticsNodes().isNotEmpty() }
        val checks = com.kedevjimmy.pesatrack.data.local.BalanceChecks(context)
            .history(AccountStore.get(context).listAccounts(true).single { it.id == equity })
        assertEquals(0L, checks.single().differenceMinor)
    }
    @Test fun accountsMpesaPage() {
        val id = accountsFixture()
        render { AccountDetailsRedesignScreen(PaddingValues(), id, {}, {}, {}, {}) }
        ready(label(R.string.acc_inside))
        captureModes("43-account-mpesa")
        compose.onNodeWithContentDescription(label(R.string.acc_more)).performClick()
        compose.onNodeWithText(label(R.string.acc_archive)).assertIsDisplayed().performClick()
        compose.onNodeWithText(context.getString(R.string.acc_put_away_title, "M-Pesa")).assertExists()
        compose.onNodeWithText(label(R.string.acc_cancel)).performClick()
        lower("44-account-mpesa-lower", label(R.string.acc_put_this_away))
    }
    private fun service(name: String, add: com.kedevjimmy.pesatrack.domain.model.MpesaService?, wait: String) {
        render { MpesaServicesScreen(PaddingValues(), add?.id, {}, {}, {}) }
        ready(wait)
        if (add != null) compose.waitUntil(20_000) {
            compose.onAllNodes(hasText(context.getString(R.string.acc_add_named, add.title)) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        captureModes(name)
    }
    private fun addService(service: com.kedevjimmy.pesatrack.domain.model.MpesaService, amount: Long? = null) =
        kotlinx.coroutines.runBlocking { com.kedevjimmy.pesatrack.ui.screens.saveMpesaService(context, service, true, amount) }
    @Test fun servicesMpesaPage() {
        val id = accountsFixture()
        entry("invented-ziidi", id, 100_000, 2, "Ziidi", TransactionCategory.OTHER)
        addService(com.kedevjimmy.pesatrack.domain.model.MpesaService.RATIBA)
        render { AccountDetailsRedesignScreen(PaddingValues(), id, {}, {}, {}, {}) }
        ready(label(R.string.acc_inside))
        captureModes("120-services-mpesa")
        lower("121-services-ask", label(R.string.svc_no))
    }
    @Test fun servicesMarket() {
        accountsFixture()
        service("122-services-market", null, label(R.string.svc_holds_money))
        lower("123-services-market-lower", label(R.string.svc_other))
    }
    @Test fun servicesAddFund() = service("124-services-add-ziidi", com.kedevjimmy.pesatrack.domain.model.MpesaService.ZIIDI, label(R.string.acc_balance_now))
    @Test fun servicesAddHelper() = service("125-services-add-ratiba", com.kedevjimmy.pesatrack.domain.model.MpesaService.RATIBA, context.getString(R.string.acc_add_named, "Ratiba"))
    @Test fun servicesFundPage() {
        val mpesa = accountsFixture()
        addService(com.kedevjimmy.pesatrack.domain.model.MpesaService.ZIIDI, 1_404_000)
        val ziidi = AccountStore.get(context).listAccounts(true).single { it.name == "Ziidi" }.id
        entry("invented-in", mpesa, 300_000, 0, "Example in", TransactionCategory.OTHER)
        entry("invented-out", mpesa, 100_000, 0, "Example out", TransactionCategory.OTHER)
        sql("UPDATE transactions SET direction = 'TRANSFER', linked_account_id = '$ziidi' WHERE counterparty = 'Example in'")
        sql("UPDATE transactions SET direction = 'TRANSFER', account_id = '$ziidi', linked_account_id = '$mpesa' WHERE counterparty = 'Example out'")
        render { AccountDetailsRedesignScreen(PaddingValues(), ziidi, {}, {}, {}, {}) }
        ready(label(R.string.svc_put_in))
        captureModes("126-services-ziidi")
        lower("127-services-ziidi-lower", label(R.string.saying_little))
    }
    @Test fun accountsAddPage() {
        accountsFixture()
        render { FinancialInstitutionsRedesignScreen(PaddingValues(), {}) }
        ready(label(R.string.acc_others_tile))
        compose.onNode(hasText(label(R.string.acc_others_tile)) and hasClickAction()).performClick()
        ready(label(R.string.acc_search))
        capture("45-account-search")
        compose.onNodeWithText(label(R.string.acc_search)).performTextInput("absa")
        compose.waitForIdle()
        val absa = hasText("Absa Bank", substring = true) and hasClickAction()
        compose.onAllNodes(hasScrollAction() and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.ScrollToIndex)).onFirst().performScrollToNode(absa)
        compose.onNode(absa).performClick()
        ready(label(R.string.acc_balance_now))
        captureModes("46-account-add")
        compose.onNodeWithTag("account-balance").performTextInput("abc")
        compose.onNodeWithText(context.getString(R.string.acc_add_named, "Absa")).assertIsNotEnabled()
        compose.onNodeWithTag("account-balance").performTextReplacement("2500")
        compose.onNodeWithTag("account-number").performTextInput("0120000000000")
        compose.onNodeWithText(context.getString(R.string.acc_add_named, "Absa")).performClick()
        compose.waitUntil(10_000) { EverydayMoneyStore(context).ownedAccounts().any { it.name.contains("Absa") &&
            PaydaySnapshotStore.get(context).currentAccountSnapshot(it).balanceMinor == 250_000L } }
    }
    @Test fun accountsPutAwayPage() {
        accountsFixture()
        val coop = AccountStore.get(context).listAccounts(false).first { it.name.contains("Co-op") }
        com.kedevjimmy.pesatrack.data.local.BalanceAccountVisibility(context).setArchived(coop.id, true)
        render { PutAwayScreen(PaddingValues(), {}) }
        ready(label(R.string.acc_bring_back))
        captureModes("47-put-away")
        compose.onNode(hasText(label(R.string.acc_bring_back)) and hasClickAction()).performScrollTo().performClick()
        compose.onAllNodesWithText(label(R.string.acc_bring_back)).onLast().performClick()
        compose.waitUntil(10_000) { com.kedevjimmy.pesatrack.data.local.BalanceAccountVisibility(context).archivedAccountIds().isEmpty() }
    }
    @Test fun accountsActivityPage() {
        accountsFixture()
        render { AccountActivityScreen(PaddingValues(), {}, {}) }
        ready("M-Pesa to Equity")
        captureModes("48-account-activity")
    }
    @Test fun accountsInvestmentsPage() {
        accountsFixture()
        render { InvestmentsScreen(PaddingValues(), {}) }
        ready(label(R.string.inv_hold))
        captureModes("49-investments")
        lower("50-investments-lower", label(R.string.inv_no_prices))
    }
    @Test fun accountsOwedPages() {
        accountsFixture()
        render { DebtsScreen(PaddingValues(), {}, startOwedToMe = true) }
        ready("Brian Sample")
        captureModes("51-owed")
        compose.runOnIdle { dark.value = false }
        compose.onNode(hasText("Brian Sample") and hasClickAction()).performScrollTo().performClick()
        ready(context.getString(R.string.owed_remind, "Brian"))
        captureModes("52-owed-person")
        lower("53-owed-person-lower", label(R.string.owed_find))
    }
    @Test fun findLoansPages() {
        accountsFixture()
        val mpesa = AccountStore.get(context).listAccounts(true).first { it.type == AccountType.MOBILE_WALLET }.id
        listOf(50_000L to 16, 120_000L to 23, 30_000L to 80, 200_000L to 143, 15_000L to 183).forEachIndexed { index, (amount, days) ->
            entry("invented-lent-$index", mpesa, amount, days.toLong(), "Njeri Example", TransactionCategory.OTHER) }
        listOf(100_000L to 12, 50_000L to 57, 25_000L to 98).forEachIndexed { index, (amount, days) ->
            entry("invented-back-$index", mpesa, amount, days.toLong(), "Njeri Example", TransactionCategory.OTHER, true) }
        sql("UPDATE transactions SET type = 'SENT_MONEY', source_kind = 'sms', counterparty_phone = '0700000003' WHERE counterparty = 'Njeri Example'")
        render { ReceivableHistoryReview(null, onDismiss = {}, onSaved = {}, readMessage = { row ->
            val amount = com.kedevjimmy.pesatrack.domain.model.KesMoneyFormat.number(row.amountMinor)
            com.kedevjimmy.pesatrack.ingestion.TransactionMessageEvidenceResult(com.kedevjimmy.pesatrack.ingestion.TransactionMessageEvidence("MPESA",
                "TST0XX01 Confirmed. Ksh$amount.00 " + (if (row.direction == "EXPENSE") "sent to" else "received from") +
                    " NJERI EXAMPLE 0700000003 on this day at 6:12 PM. New M-PESA balance is Ksh1,000.00.", row.occurredAtEpochMs, null, listOf(row.amountMinor)))
        }) }
        ready(label(R.string.find_often))
        captureModes("130-find-people", overlay = true)
        compose.runOnIdle { dark.value = false }
        compose.onNodeWithTag("find-loans-people").performScrollToNode(hasAnyDescendant(hasText("Njeri Example")))
        compose.onNode(hasText("Njeri Example") and hasClickAction()).performScrollTo().performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText(context.getString(R.string.find_ticked, 0, 5)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("receivable-history-list").performScrollToNode(hasTestTag("select-page-loans"))
        compose.onNodeWithTag("select-page-loans").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("TST0XX01", substring = true).fetchSemanticsNodes().isNotEmpty() || narrowLargeText }
        captureModes("131-find-sent", overlay = true)
        compose.runOnIdle { dark.value = false }
        if (narrowLargeText) return
        compose.onNode(hasText("1,200") and hasClickAction()).performClick()
        ready(label(R.string.find_was_gift))
        captureModes("132-find-payment", overlay = true)
        compose.runOnIdle { dark.value = false }
        compose.onNode(hasText(label(R.string.find_was_gift)) and hasClickAction()).performClick()
        compose.onNode(hasText(label(R.string.find_done)) and hasClickAction()).performClick()
        compose.onNode(hasText(label(R.string.find_next_back)) and hasClickAction()).performClick()
        ready(label(R.string.find_which_back))
        compose.onAllNodes(isToggleable()).onFirst().performClick()
        captureModes("133-find-back", overlay = true)
        compose.runOnIdle { dark.value = false }
        compose.onNode(hasText(label(R.string.find_next)) and hasClickAction()).performClick()
        ready(label(R.string.find_nothing_saved))
        captureModes("134-find-check", overlay = true)
    }
    @Test fun learntNamesPages() {
        accountsFixture()
        val mpesa = AccountStore.get(context).listAccounts(true).first { it.type == AccountType.MOBILE_WALLET }.id
        val decisions = com.kedevjimmy.pesatrack.ui.screens.TransactionCategoryDecisions(context)
        listOf("Kwa Sample Cafe" to TransactionCategory.EATING_OUT, "Mary Example" to TransactionCategory.EATING_OUT, "Sample Supermarket" to TransactionCategory.GROCERIES,
            "Example Greens" to TransactionCategory.GROCERIES, "Example Shuttle" to TransactionCategory.TRANSPORT).forEachIndexed { index, (name, group) ->
            repeat(4 + index) { entry("invented-learnt-$index-$it", mpesa, 20_000L + 5_000L * it, 3L + 9 * it, name, TransactionCategory.OTHER) }
            sql("UPDATE transactions SET review_state = 'NEEDS_REVIEW', rule_id = NULL WHERE counterparty = '$name'")
            val first = TransactionStore.get(context).categoryLearningCandidates().last { it.counterparty == name }.id
            check(!decisions.sortOne(first, group.name, remember = true)!!.onlyThis)
        }
        render { com.kedevjimmy.pesatrack.ui.screens.LearntNamesScreen(androidx.compose.foundation.layout.PaddingValues(), {}, {}) }
        ready(context.resources.getQuantityString(R.plurals.learnt_names, 5, 5))
        captureModes("140-learnt-names")
        compose.runOnIdle { dark.value = false }
        compose.onNodeWithTag("learnt-names").performScrollToNode(hasAnyDescendant(hasText("Mary Example")))
        compose.onNode(hasText("Mary Example") and hasClickAction()).performScrollTo().performClick()
        val change = hasText(label(R.string.learnt_change)) and hasClickAction()
        compose.waitUntil(20_000) { compose.onAllNodes(change and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        captureModes("141-learnt-name", overlay = true)
        compose.runOnIdle { dark.value = false }
        compose.onNode(change).performScrollTo().performClick()
        ready(label(R.string.learnt_only_new))
        compose.onNode(hasText("Family", substring = true) and isSelectable()).performScrollTo().performClick()
        captureModes("142-learnt-change", overlay = true)
        compose.runOnIdle { dark.value = false }
        compose.onNode(hasText(label(R.string.check_save)) and hasClickAction()).performScrollTo().performClick()
        compose.waitUntil(20_000) { compose.onAllNodesWithText(label(R.string.slide_undo)).fetchSemanticsNodes().isNotEmpty() }
        captureModes("143-learnt-done")
    }
    @Test fun learntNamesEmptyAndFailed() {
        val failed = mutableStateOf(false)
        render { com.kedevjimmy.pesatrack.ui.screens.LearntNamesPage(if (failed.value) null else emptyList(), failed.value, "", {}, androidx.compose.foundation.layout.PaddingValues(), {}, {}, {}, {}) }
        captureModes("144-learnt-empty")
        compose.runOnIdle { dark.value = false; failed.value = true }
        compose.onNodeWithText(label(R.string.planning_again)).assertExists()
        compose.onNodeWithText(label(R.string.learnt_none)).assertDoesNotExist()
    }
    @Test fun updateCheckFailures() {
        val error = mutableStateOf<Exception>(java.io.IOException())
        var flow: com.kedevjimmy.pesatrack.ui.screens.AppUpdateFlow? = null
        render {
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val made = androidx.compose.runtime.remember { com.kedevjimmy.pesatrack.ui.screens.AppUpdateFlow(context, scope) { throw error.value }.also { flow = it } }
            com.kedevjimmy.pesatrack.ui.screens.AppUpdateDialog(made)
        }
        compose.runOnIdle { flow!!.check(quiet = true) }
        compose.onNodeWithText(label(R.string.upd_failed_title)).assertDoesNotExist()
        fun status(code: Int, limited: Boolean) = com.kedevjimmy.pesatrack.update.GitHubStatusException(code, limited)
        listOf(Triple("busy", status(403, true), label(R.string.upd_busy)), Triple("code", status(503, false), context.getString(R.string.upd_github_error, 503)),
            Triple("secure", javax.net.ssl.SSLHandshakeException("invented detail"), label(R.string.upd_secure)),
            Triple("offline", java.net.UnknownHostException("invented detail"), label(R.string.upd_failed))).forEach { (name, thrown, words) ->
            compose.runOnIdle { dark.value = false; error.value = thrown; flow!!.check(quiet = false) }
            ready(words)
            compose.onAllNodesWithText("invented detail", substring = true).assertCountEquals(0)
            captureModes("150-update-$name", overlay = true)
        }
    }
    @Test fun accountsLenderPage() {
        accountsFixture()
        render { DebtsScreen(PaddingValues(), {}) }
        ready("Example loans")
        compose.onNode(hasText("Example loans") and hasClickAction()).performScrollTo().performClick()
        ready(label(R.string.owed_what_happened))
        captureModes("54-lender")
    }
    @Test fun accountsNewUserPage() {
        render { AccountsScreen(PaddingValues()) }
        ready(label(R.string.acc_adds_up))
        captureModes("55-accounts-new")
    }
    @Test fun reports() {
        fixture()
        val store = EverydayMoneyStore(context)
        val wallet = AccountStore.get(context).listAccounts().first().id
        listOf(Triple("rent", TransactionCategory.RENT, 1100000L), Triple("water", TransactionCategory.WATER, 90000L)).forEachIndexed { i, (name, group, amount) ->
            store.addEntry("visual-fixture-$name", wallet, amount, System.currentTimeMillis() - 3_600_000L * (i + 2), "Example $name", group.name, false)
        }
        render { ReportsInsightsScreen(PaddingValues(), {}) }
        ready(label(R.string.rpt_chapati))
        captureModes("10-reports")
        compose.runOnIdle { dark.value = false }
        val receipt = hasText(label(R.string.rpt_receipt)) and hasClickAction()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(receipt)
        capture("56-reports-lower-light")
        compose.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp() }
        capture("56-reports-lowest-light")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(receipt)
        compose.onNode(receipt).performClick()
        ready("PESATRACK")
        captureModes("57-receipt")
    }
    @Test fun reportMonths() {
        fixture()
        val store = EverydayMoneyStore(context)
        val wallet = AccountStore.get(context).listAccounts().first().id
        val now = System.currentTimeMillis()
        val start = { back: Int -> java.util.Calendar.getInstance().apply { timeInMillis = now; set(java.util.Calendar.DAY_OF_MONTH, 1); add(java.util.Calendar.MONTH, -back) }.timeInMillis }
        listOf(1 to 2600000L, 2 to 2900000L, 3 to 4400000L, 4 to 2100000L).forEach { (back, food) ->
            store.addEntry("visual-rent-$back", wallet, 2400000L, start(back), "Example Homes", TransactionCategory.RENT.name, false)
            store.addEntry("visual-food-$back", wallet, food, start(back) + 1_000L, "Example Market", TransactionCategory.GROCERIES.name, false)
        }
        listOf(Triple("Example Hardware", 1550000L, 1), Triple("Example Hardware", 240000L, 2), Triple("Example Clinic", 870000L, 2), Triple("Example Hotel", 720000L, 1)).forEachIndexed { i, (name, amount, back) ->
            store.addEntry("visual-unsorted-$i", wallet, amount, start(back) + 5_000L * (i + 1), name, TransactionCategory.SHOPPING.name, false)
        }
        com.kedevjimmy.pesatrack.data.local.PesaTrackDatabase.get(context).writableDatabase.execSQL(
            "UPDATE transactions SET category = 'UNCATEGORIZED', review_state = 'AUTO_CLASSIFIED' WHERE category = 'SHOPPING'")
        render { ReportsInsightsScreen(PaddingValues(), {}) }
        ready(label(R.string.rpt_chapati))
        compose.onNodeWithContentDescription(label(R.string.rpt_earlier)).performClick()
        ready(label(R.string.rpt_not_sorted_biggest))
        captureModes("98-reports-month")
        compose.runOnIdle { dark.value = false }
        compose.onNode(hasScrollToNodeAction()).performScrollToIndex(1)
        compose.onNodeWithText(label(R.string.stm_six)).performClick()
        ready("Rent is the biggest")
        captureModes("99-reports-six")
        compose.runOnIdle { dark.value = false }
        compose.onNode(hasScrollToNodeAction()).performScrollToIndex(1)
        compose.onNodeWithText(label(R.string.stm_year)).performClick()
        ready("Rent is the biggest")
        capture("100-reports-year-light")
        // A month opens from the list, and going back returns to the list.
        val month = compose.onAllNodes(hasText("Rent is the biggest", substring = true) and hasClickAction()).onFirst()
        month.performScrollTo().performClick()
        ready(label(R.string.rpt_receipt))
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        ready("Rent is the biggest")

        val waiting = hasText(label(R.string.rpt_not_sorted_biggest)) and hasClickAction()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(waiting)
        compose.onNode(waiting).performClick()
        ready("Example Hardware")
        captureModes("101-not-sorted")
        compose.runOnIdle { dark.value = false }
        compose.onNodeWithText(label(R.string.stm_start_one)).performClick()
        ready(label(R.string.det_what_for))
        captureModes("102-sort-name")
        compose.runOnIdle { dark.value = false }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Groceries"))
        compose.onNodeWithText("Groceries").performClick()
        compose.onNode(hasText("Save as Groceries") and hasClickAction()).performClick()
        ready("Example Clinic")
        val saved = TransactionStore.get(context).transactionsBetween(0L, Long.MAX_VALUE).filter { it.counterparty == "Example Hardware" }
        assertEquals(listOf("GROCERIES", "GROCERIES"), saved.map { it.category })
        assertEquals(1790000L, saved.sumOf { it.amountMinor })
    }
    private fun profilePage(page: String, shows: Int, name: String) {
        fixture()
        render { ProfileScreen(PaddingValues(), {}, themeMode = if (dark.value) ThemeMode.DARK else ThemeMode.LIGHT, initialPage = page) }
        ready(label(shows))
        captureModes(name)
        compose.runOnIdle { dark.value = false }
        compose.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp() }
        capture("$name-lower-light")
    }
    private fun lookedAfter() {
        com.kedevjimmy.pesatrack.security.AppLockManager(context).setPin("258036")
        com.kedevjimmy.pesatrack.planning.BackupReminders.recordVerifiedBackup(context)
    }
    @Test fun profileTop() {
        context.getSharedPreferences("pesatrack_preferences", 0).edit().putString("profile_name", "Amani Baraka Otieno").commit()
        val care = ProfileCare(locked = true, fingerprint = true, backupMs = System.currentTimeMillis(), reminders = 4,
            alertsAllowed = true, smsOn = true, bankAlertsOn = false)
        render { ProfileHome(PaddingValues(), care, null, false, {}, {}, {}, {}, {}) }
        compose.waitForIdle()
        captureModes("57-profile-top")
    }
    @Test fun profile() = profilePage("home", R.string.pro_money, "06-profile")
    @Test fun profileLookedAfter() { lookedAfter(); profilePage("home", R.string.pro_money, "58-profile-good") }
    @Test fun settings() = profilePage("settings", R.string.pro_make_yours, "05-settings")
    @Test fun profileDetails() = profilePage("personal", R.string.me_name, "59-details")
    @Test fun profileLockOff() = profilePage("security", R.string.pro_askari_is, "60-lock-off")
    @Test fun profileLockOn() { lookedAfter(); profilePage("security", R.string.pro_on_duty, "61-lock-on") }
    @Test fun profileBackupEmpty() = profilePage("backup", R.string.pro_granary_is, "62-backup-empty")
    @Test fun profileBackup() { lookedAfter(); profilePage("backup", R.string.pro_last_stored, "63-backup") }
    @Test fun profileReminders() = profilePage("notifications", R.string.rem_crows, "64-reminders")
    @Test fun profileMessages() = profilePage("access", R.string.msg_reads, "65-messages")
    @Test fun profilePrivacy() = profilePage("privacy", R.string.prv_nothing, "66-privacy")
    @Test fun profileHelp() = profilePage("support", R.string.help_missing, "67-help")
    @Test fun profileLook() = profilePage("appearance", R.string.look_line, "68-look")
    @Test fun profileAbout() = profilePage("about", R.string.abt_version, "69-about")
    @Test fun profileWellness() = profilePage("habits", R.string.well_one, "70-wellness")
    @Test fun profileWellnessWithRecords() {
        if (narrowLargeText) return // profileWellness covers this page at the largest text size
        fixture()
        render { PesaTrackApp(themeMode = ThemeMode.LIGHT, onThemeModeChange = {}, setupComplete = true, onSetupComplete = {}) }
        ready("Groceries")
        val tab = label(R.string.nav_profile)
        compose.onNode((hasText(tab) or hasContentDescription(tab)) and hasClickAction()).performClick()
        ready(label(R.string.pro_money))
        captureModes("72-profile-in-app")
        compose.runOnIdle { dark.value = false }
        val row = hasText(label(R.string.home_wellness)) and hasClickAction()
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(row)
        compose.onNode(row).performClick()
        ready(label(R.string.well_one))
        captureModes("73-wellness-records")
    }
    @Test fun profileRoutine() = profilePage("routine", R.string.w_routine, "71-routine")
    @Test fun transactionDetails() {
        val id = fixture()
        render { TransactionDetailScreen(PaddingValues(), id, {}) }
        ready("Example supermarket")
        captureModes("12-transaction")
    }

    private val sampleMpesa = AccountStore.DEFAULT_MPESA_ID
    /** One invented payment, saved the way the message reader saves it. */
    private fun payment(name: String, direction: String, category: String, account: String?, values: android.content.ContentValues.() -> Unit = {}): Long {
        val at = System.currentTimeMillis() - 60_000
        return PesaTrackDatabase.get(context).writableDatabase.insertOrThrow("transactions", null, android.content.ContentValues().apply {
            put("fingerprint", "picture-$name-$direction"); put("transaction_code", "SAMPLE" + name.length + direction.take(2)); put("type", "BUY_GOODS")
            put("amount_minor", 124_000L); put("fee_minor", 0L); put("counterparty", name)
            put("occurred_at_epoch_ms", at); put("received_at_epoch_ms", at); put("created_at_epoch_ms", at)
            put("source_kind", "live_sms"); put("direction", direction); put("category", category); put("review_state", "AUTO_CLASSIFIED")
            put("account_id", account); values()
        })
    }
    private fun paymentPage(id: Long, picture: String, wait: String) {
        render { TransactionDetailScreen(PaddingValues(), id, {}) }
        ready(wait)
        captureModes(picture)
    }
    private fun ownBank(): String = AccountOwnershipConsentStore(context).createOwnedAccount("Example bank", AccountType.BANK).id
    /** Opens one of the page's small buttons or rows. */
    private fun openMore(text: Int) = openMore(label(text))
    private fun openMore(text: String) {
        compose.onNodeWithTag("transaction-details-list").performScrollToNode(hasText(text))
        compose.onNode(hasText(text) and hasClickAction()).performClick()
    }

    @Test fun paymentScrolledDown() {
        val earlier = System.currentTimeMillis() - 9 * 86_400_000L
        repeat(4) { index -> payment("Sample Mart", "EXPENSE", "SHOPPING", sampleMpesa) {
            put("fingerprint", "picture-before-$index"); put("transaction_code", "BEFORE$index"); put("occurred_at_epoch_ms", earlier - index * 86_400_000L) } }
        val id = payment("Sample Mart", "EXPENSE", "SHOPPING", sampleMpesa) { put("balance_minor", 815_000L); put("review_state", "USER_CLASSIFIED") }
        com.kedevjimmy.pesatrack.data.local.TransactionAnnotationStore.get(context).saveNote(id, "Snacks for the office")
        paymentPage(id, "80-payment", "Sample Mart")
        compose.runOnIdle { dark.value = false }
        openMore(R.string.det_paid_before)
        ready(context.getString(R.string.det_before, "Sample Mart"))
        ready(context.getString(R.string.det_times_total, "4 times", "KES 4,960"))
        captureModes("81-payment-before", overlay = true)
        com.kedevjimmy.pesatrack.data.local.TransactionAnnotationStore.get(context).saveNote(id, "")
    }
    @Test fun scanMyMessages() {
        render { com.kedevjimmy.pesatrack.ui.screens.HistoricalImportScreen(PaddingValues(), {}) }
        ready(label(R.string.scan_how_far))
        captureModes("123-scan-first")
        compose.runOnIdle { dark.value = false }
        val list = compose.onAllNodes(hasScrollToNodeAction()).onFirst()
        list.performScrollToNode(hasText(label(R.string.scan_start)))
        compose.onNodeWithText(label(R.string.scan_start)).assertIsNotEnabled()
        list.performScrollToNode(hasText(label(R.string.scan_two_months)))
        compose.onNodeWithText(label(R.string.scan_two_months)).performClick()
        captureModes("123-scan-choose")
        compose.runOnIdle { dark.value = false }
        list.performScrollToNode(hasText(label(R.string.scan_all)))
        compose.onNodeWithText(label(R.string.scan_all)).performClick()
        compose.onNodeWithText(label(R.string.scan_two_months)).assertDoesNotExist()
        captureModes("123-scan-all")
    }
    @Test fun whatTheMoneyWasReallyFor() {
        val ids = listOf(
            payment("Notebuddy", "EXPENSE", "UNCATEGORIZED", sampleMpesa),
            payment("ZIIDI TRADER", "TRANSFER", "INVESTMENT", sampleMpesa) { put("type", "RECEIVED"); put("relation_type", "INVESTMENT_SELL")
                put("evidence_label", "Investment sale • EQTY"); put("evidence_source", "investment_shared_reference"); put("evidence_confidence", "HIGH") },
            payment("", "TRANSFER", "DEBT_LOAN", sampleMpesa) { put("type", "OTHER"); putNull("counterparty"); put("relation_type", "DEBT_REPAYMENT")
                put("evidence_label", "Debt repayment • M-Shwari Loan"); put("evidence_source", "liability_payment_match"); put("evidence_confidence", "HIGH") })
        val rows = ids.map { requireNotNull(TransactionStore.get(context).getById(it)) }
        val open = mutableStateOf<Long?>(null)
        render {
            open.value?.let { TransactionDetailScreen(PaddingValues(), it, {}) } ?: androidx.compose.foundation.layout.Column {
                rows.forEach { com.kedevjimmy.pesatrack.ui.screens.BrownActivityRow(it, com.kedevjimmy.pesatrack.ui.screens.ActivityGroupPosition.MIDDLE, null, "M-Pesa") {} }
            }
        }
        ready("Ziidi Trader - Equity shares sold")
        captureModes("122-real-names")
        compose.runOnIdle { dark.value = false; open.value = ids[1] }
        ready("Shares sold")
        compose.onNodeWithTag("transaction-details-list").performScrollToNode(hasText(label(R.string.det_reached)))
        compose.onNode(hasText(label(R.string.det_reached)) and hasAnySibling(hasText("M-Pesa")), useUnmergedTree = true).assertExists()
        captureModes("122-shares-sold")
        compose.runOnIdle { dark.value = false; open.value = ids[2] }
        ready("Loan repayment")
        compose.onNodeWithText(label(R.string.det_still_yours), useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText(label(R.string.det_loan_less), useUnmergedTree = true).assertExists()
        captureModes("122-loan-repaid")
    }
    @Test fun paymentNeedsAnswer() = paymentPage(payment("Sample Mart", "EXPENSE", "UNCATEGORIZED", sampleMpesa) {
        put("review_state", "NEEDS_REVIEW"); put("balance_minor", 815_000L) }, "82-payment-question", label(R.string.det_what_for))
    @Test fun paymentDetailsOpenFromTheBottom() {
        val id = payment("Sample Mart", "EXPENSE", "UNCATEGORIZED", sampleMpesa) { put("balance_minor", 815_000L) }
        render { TransactionDetailScreen(PaddingValues(), id, {}) }
        ready(label(R.string.det_what_for))
        assertTrue("The code waits until Details is opened", compose.onAllNodesWithText("SAMPLE11EX").fetchSemanticsNodes().isEmpty())
        if (!narrowLargeText) compose.onNodeWithText("Transport").performClick()
        captureModes("82-payment-chosen")
        compose.runOnIdle { dark.value = false }
        openMore(R.string.det_details)
        ready(label(R.string.det_left_after))
        compose.onNodeWithText("SAMPLE11EX").assertExists()
        captureModes("82-payment-details", overlay = true)
    }
    @Test fun paymentFixListsWhatCanBePutRight() {
        val id = payment("Sample Mart", "EXPENSE", "SHOPPING", sampleMpesa) { put("review_state", "USER_CLASSIFIED") }
        render { TransactionDetailScreen(PaddingValues(), id, {}) }
        ready("Sample Mart")
        openMore(R.string.det_action_fix)
        ready(label(R.string.det_not_spending))
        captureModes("82-payment-fix", overlay = true)
        assertTrue(TransactionStore.get(context).getById(id)?.direction == "EXPENSE")
    }
    @Test fun paymentAnswerIsSavedWithoutChangingMoney() {
        val id = payment("Sample Mart", "EXPENSE", "UNCATEGORIZED", sampleMpesa) { put("review_state", "NEEDS_REVIEW") }
        render { TransactionDetailScreen(PaddingValues(), id, {}) }
        ready(label(R.string.det_what_for))
        // The button comes with the first choice, so there is never one that does nothing.
        assertTrue(compose.onAllNodesWithText(context.getString(R.string.det_save_as, ""), substring = true).fetchSemanticsNodes().isEmpty())
        val list = compose.onNodeWithTag("transaction-details-list")
        list.performScrollToNode(hasText("Transport"))
        compose.onNodeWithText("Transport").performClick()
        list.performScrollToNode(hasText(context.getString(R.string.det_remember, "Sample Mart")))
        compose.onNode(isToggleable()).performClick()
        compose.onNodeWithText(context.getString(R.string.det_save_as, "Transport")).performClick()
        compose.waitUntil(20_000) { TransactionStore.get(context).getById(id)?.category == "TRANSPORT" }
        assertTrue(TransactionStore.get(context).getById(id)?.amountMinor == 124_000L)
    }
    @Test fun paymentSplitCountsOnlyTheirShareAsOwed() {
        val id = payment("Sample Mart", "EXPENSE", "SHOPPING", sampleMpesa) { put("review_state", "USER_CLASSIFIED") }
        var saved = false
        render { ReceivableEntryDialog(emptyList(), null, "LENT", TransactionStore.get(context).getById(id)!!, true, {}, { saved = true }) }
        val page = compose.onNodeWithTag("split-bill-page")
        page.performScrollToNode(hasTestTag("shared-person-name"))
        compose.onNodeWithTag("shared-person-name").performTextInput("Asha Sample")
        page.performScrollToNode(hasTestTag("receivable-entry-amount"))
        compose.onNodeWithTag("receivable-entry-amount").performTextInput("1240")
        compose.onNodeWithText(label(R.string.det_split_save)).assertIsNotEnabled()
        compose.onNodeWithTag("receivable-entry-amount").performTextReplacement("410")
        compose.onNodeWithText(label(R.string.det_split_save)).performClick()
        compose.waitUntil(20_000) { saved }
        val event = com.kedevjimmy.pesatrack.data.local.PersonalReceivableStore(context).eventForTransaction(id)!!
        assertTrue(event.sharedBill && event.amountMinor == 41_000L)
        assertTrue(TransactionStore.get(context).getById(id)?.amountMinor == 124_000L)
    }
    @Test fun paymentAccountMissingIsAskedAndSaved() {
        ownBank()
        val id = payment("Sample Mart", "EXPENSE", "SHOPPING", null)
        paymentPage(id, "83-payment-account", label(R.string.det_which_out))
        compose.runOnIdle { dark.value = false }
        openMore(R.string.det_which_out)
        ready(label(R.string.det_save_account))
        compose.onNodeWithText(label(R.string.det_save_account)).assertIsNotEnabled()
        compose.onNodeWithText("Example").performScrollTo().performClick()
        captureModes("83-payment-account-open", overlay = true)
        compose.onNodeWithText(label(R.string.det_save_account)).performScrollTo().performClick()
        compose.waitUntil(20_000) { TransactionStore.get(context).getById(id)?.accountId != null }
        assertTrue(TransactionStore.get(context).getById(id)?.amountMinor == 124_000L)
        compose.waitUntil(20_000) { compose.onAllNodesWithText(label(R.string.det_which_out)).fetchSemanticsNodes().isEmpty() }
    }
    @Test fun paymentMoneyIn() = paymentPage(payment("Asha Sample", "INCOME", "INCOME", sampleMpesa) {
        put("type", "RECEIVED"); put("amount_minor", 250_000L); put("balance_minor", 1_065_000L) }, "84-money-in", "Asha Sample")
    @Test fun paymentSavingsPaidBackAreNotCalledIncome() {
        val id = payment("Sample Chama", "INCOME", "SAVINGS", sampleMpesa) { put("type", "RECEIVED"); put("review_state", "USER_CLASSIFIED") }
        render { TransactionDetailScreen(PaddingValues(), id, {}) }
        ready(label(R.string.det_not_income))
        assertTrue(compose.onAllNodesWithText(label(R.string.det_counted_in)).fetchSemanticsNodes().isEmpty())
    }
    @Test fun paymentMoved() = paymentPage(payment("M-PESA", "TRANSFER", "TRANSFER", ownBank()) {
        put("type", "OTHER"); put("amount_minor", 500_000L); put("fee_minor", 3_500L); put("linked_account_id", sampleMpesa); put("review_state", "USER_CLASSIFIED") },
        "85-moved-money", label(R.string.det_still_yours))
    private fun withdrawal() = payment("Sample Agent", "TRANSFER", "TRANSFER", sampleMpesa) {
        put("type", "WITHDRAWAL"); put("amount_minor", 500_000L); put("fee_minor", 6_900L); put("linked_account_id", "account-cash")
        put("occurred_at_epoch_ms", System.currentTimeMillis() - 3 * 86_400_000L) }
    @Test fun withdrawnCashIsAskedAboutAndAddedToItsGroup() {
        val id = withdrawal()
        val store = com.kedevjimmy.pesatrack.data.local.CashUseStore(context)
        paymentPage(id, "88-cash-question", label(R.string.cash_question))
        compose.runOnIdle { dark.value = false }
        assertTrue(compose.onAllNodesWithText(label(R.string.det_still_yours)).fetchSemanticsNodes().isEmpty())
        openMore("Transport")
        ready(label(R.string.cash_how_much))
        val page = compose.onNodeWithTag("cash-use-page")
        compose.onNodeWithText(label(R.string.cash_save)).assertIsNotEnabled()
        page.performScrollToNode(hasTestTag("cash-amount"))
        compose.onNodeWithTag("cash-amount").performTextInput("5000.01")
        compose.onNodeWithText(label(R.string.cash_save)).assertIsNotEnabled()
        compose.onNodeWithTag("cash-amount").performTextReplacement("4200")
        page.performScrollToNode(hasTestTag("cash-what"))
        compose.onNodeWithTag("cash-what").performTextInput("Sample ride")
        captureModes("88-cash-add")
        compose.runOnIdle { dark.value = false }
        compose.onNodeWithText(label(R.string.cash_save)).assertIsEnabled().performClick()
        compose.waitUntil(20_000) { store.cashFrom(id)?.leftMinor == 80_000L }
        ready(label(R.string.cash_add))
        captureModes("88-cash-used")
        val use = store.cashFrom(id)!!.uses.single()
        assertTrue(use.category == "TRANSPORT" && use.direction == "EXPENSE" && use.accountId == "account-cash" && use.counterparty == "Sample ride")
        assertTrue(TransactionStore.get(context).getById(id)?.direction == "TRANSFER")
        compose.runOnIdle { dark.value = false }
        compose.onNodeWithTag("transaction-details-list").performScrollToNode(hasText("Sample ride", substring = true))
        compose.onNode(hasText("Sample ride", substring = true) and hasClickAction()).performClick()
        ready(label(R.string.cash_how_much))
        page.performScrollToNode(hasText(label(R.string.cash_remove)))
        compose.onNodeWithText(label(R.string.cash_remove)).performClick()
        compose.onNodeWithText(label(R.string.plan_remove)).performClick()
        compose.waitUntil(20_000) { store.cashFrom(id)?.leftMinor == 500_000L }
    }
    @Test fun activityRowSaysWhatIsStillCashUnlessAmountsAreHidden() {
        val row = TransactionStore.get(context).getById(withdrawal())!!
        val left = mutableStateOf<Long?>(80_000L)
        val mask = mutableStateOf(false)
        render { CompositionLocalProvider(LocalBalanceMask provides mask) {
            com.kedevjimmy.pesatrack.ui.screens.BrownActivityRow(row, com.kedevjimmy.pesatrack.ui.screens.ActivityGroupPosition.ONLY, null, "M-Pesa", cashLeftMinor = left.value) {} } }
        ready("KES 800 still in cash")
        compose.runOnIdle { left.value = 0L }; ready(label(R.string.cash_all_used))
        compose.runOnIdle { left.value = null }; ready("Transfer")
        compose.runOnIdle { left.value = 80_000L; mask.value = true }; ready("Transfer")
        assertTrue(compose.onAllNodesWithText("800", substring = true).fetchSemanticsNodes().isEmpty())
    }
    @Test fun addEntryAsksWhichCashAndChoosesNone() {
        val id = withdrawal()
        render { com.kedevjimmy.pesatrack.ui.screens.ManualEntrySheet({}, {}) }
        ready(label(R.string.cash_which_none))
        capture("88-cash-entry-light", overlay = true)
        compose.onNodeWithText(label(R.string.cash_which_none)).performScrollTo().performClick()
        compose.onNode(hasText("5,000", substring = true) and hasClickAction()).performClick()
        assertTrue(com.kedevjimmy.pesatrack.data.local.CashUseStore(context).cashFrom(id)!!.uses.isEmpty())
    }
    @Test fun paymentWithFuliza() = paymentPage(payment("Sample Mart", "EXPENSE", "SHOPPING", sampleMpesa) {
        put("amount_minor", 150_000L); put("fuliza_financed_minor", 60_000L); put("fuliza_access_fee_minor", 600L); put("fuliza_outstanding_minor", 60_600L) },
        "86-fuliza", label(R.string.det_two_pockets))
    @Test fun paymentHidden() {
        val id = payment("Sample Mart", "EXPENSE", "SHOPPING", sampleMpesa)
        val mask = mutableStateOf(true)
        render { CompositionLocalProvider(LocalBalanceMask provides mask) { TransactionDetailScreen(PaddingValues(), id, {}) } }
        ready(label(R.string.det_hidden))
        assertTrue(compose.onAllNodesWithText("Sample Mart", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithText("1,240", substring = true).fetchSemanticsNodes().isEmpty())
        captureModes("87-payment-hidden")
    }
    @Test fun budgetInThreeSteps() {
        fixture()
        val store = EverydayMoneyStore(context)
        val wallet = AccountStore.get(context).listAccounts().first().id
        val month = { back: Int -> java.util.Calendar.getInstance(com.kedevjimmy.pesatrack.domain.rules.LedgerClock.zone).apply { set(java.util.Calendar.DAY_OF_MONTH, 2); add(java.util.Calendar.MONTH, -back) }.timeInMillis }
        store.addEntry("plan-in-1", wallet, 8200000L, month(1), "Example Employer", TransactionCategory.INCOME.name, true)
        store.addEntry("plan-in-2", wallet, 7700000L, month(2), "Example Employer", TransactionCategory.INCOME.name, true)
        store.addEntry("plan-rent", wallet, 2400000L, month(1) + 1_000L, "Example Homes", TransactionCategory.RENT.name, false)
        store.addEntry("plan-family", wallet, 1400000L, month(1) + 2_000L, "Example Person", TransactionCategory.FAMILY.name, false)
        render { BudgetScreen(PaddingValues(), {}) }
        ready(label(R.string.bplan_open))
        compose.onNodeWithText(label(R.string.bplan_open)).performClick()
        ready("79,500")
        captureModes("114-budget-in")
        compose.runOnIdle { dark.value = false }
        compose.onNodeWithTag("budget-plan-1").performScrollToNode(hasContentDescription(label(R.string.bplan_erase)))
        compose.onNodeWithContentDescription(label(R.string.bplan_erase)).performClick()
        compose.onNodeWithTag("budget-plan-1").performScrollToNode(hasText("0"))
        compose.onNodeWithText("0").performClick()
        compose.onNodeWithText(label(R.string.bplan_next_share)).performClick()
        ready(label(R.string.bplan_step_two))
        captureModes("115-budget-share")
        compose.runOnIdle { dark.value = false }
        val rent = compose.onNodeWithContentDescription("Rent")
        rent.performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(2_112_000f) }
        compose.onNodeWithText("21,000").assertExists()
        compose.onNodeWithText(label(R.string.bplan_next_check)).performClick()
        ready("Mpango si matumizi")
        captureModes("116-budget-check")
        compose.runOnIdle { dark.value = false }
        org.junit.Assert.assertTrue("Nothing is saved before the last button", BudgetStore.get(context).list().none { it.categoryId == TransactionCategory.RENT.name })
        compose.onNodeWithText(label(R.string.bplan_save)).performClick()
        ready(label(R.string.bplan_open))
        org.junit.Assert.assertEquals(2_100_000L, BudgetStore.get(context).list().single { it.categoryId == TransactionCategory.RENT.name }.baseLimitMinor)
    }
    @Test fun moneyStory() {
        fixture()
        val store = EverydayMoneyStore(context)
        val wallet = AccountStore.get(context).listAccounts().first().id
        val month = { back: Int -> java.util.Calendar.getInstance(com.kedevjimmy.pesatrack.domain.rules.LedgerClock.zone).apply { set(java.util.Calendar.DAY_OF_MONTH, 2); add(java.util.Calendar.MONTH, -back) }.timeInMillis }
        val last = month(1)
        store.addEntry("story-in", wallet, 11800000L, last, "Example Employer", TransactionCategory.INCOME.name, true)
        store.addEntry("story-rent", wallet, 2400000L, last + 1_000L, "Example Homes", TransactionCategory.RENT.name, false)
        store.addEntry("story-food", wallet, 1900000L, last + 86_400_000L, "Example Market", TransactionCategory.GROCERIES.name, false)
        store.addEntry("story-bus", wallet, 640000L, last + 3 * 86_400_000L, "Example Shuttle", TransactionCategory.TRANSPORT.name, false)
        payment("Example Academy", "EXPENSE", "SHOPPING", wallet) { put("fee_minor", 10_800L); put("amount_minor", 4_800_000L); put("occurred_at_epoch_ms", last + 2 * 86_400_000L) }
        // The file provider remembers its folder for the whole process, but every test here gets a new one.
        (androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null) as MutableMap<*, *>).clear()
        val whole = mutableStateOf(true)
        render { androidx.compose.runtime.key(whole.value) { MoneyStoryPage(whole.value, last) {} } }
        val page = compose.onNodeWithTag("money-story")
        fun on() { page.performTouchInput { click(percentOffset(.8f, .5f)) }; compose.waitForIdle() }
        val stops = listOf(R.string.story_start, R.string.story_in_joke, R.string.story_out_joke, R.string.story_biggest_joke, R.string.rpt_chapati, R.string.story_busy, R.string.story_fees_joke, R.string.story_share)
        stops.forEachIndexed { index, words ->
            if (index > 0) on()
            ready(label(words))
            capture("${104 + index}-story")
        }
        // Back a page from the left side, and never past the end from the right.
        page.performTouchInput { click(percentOffset(.1f, .3f)) }
        ready(label(R.string.story_fees_joke))
        on()
        ready(label(R.string.story_share))
        val share = compose.onNodeWithText(label(R.string.story_share))
        compose.waitUntil(20_000) { runCatching { share.performScrollTo().assertIsEnabled() }.isSuccess }
        // The paper was never drawn covered here, so nothing may be sent.
        share.performClick()
        ready(label(R.string.story_not_shared))
        assertTrue(org.robolectric.Shadows.shadowOf(compose.activity).peekNextStartedActivity() == null)
        share.performScrollTo()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        share.performClick()
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        capture("111-story-shared")
        assertTrue("Covered while its picture is taken", compose.onAllNodes(hasText("253,000", substring = true)).fetchSemanticsNodes().isEmpty())
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        compose.mainClock.autoAdvance = true
        // Android's file provider cannot match Windows paths, so the last step is checked where paths use "/".
        if (java.io.File.separatorChar == '/') {
            compose.waitUntil(20_000) { org.robolectric.Shadows.shadowOf(compose.activity).peekNextStartedActivity() != null }
            val sent = org.robolectric.Shadows.shadowOf(compose.activity).nextStartedActivity
            @Suppress("DEPRECATION") val inside = sent.getParcelableExtra<android.content.Intent>(android.content.Intent.EXTRA_INTENT)!!
            org.junit.Assert.assertEquals(android.content.Intent.ACTION_SEND, inside.action)
            assertTrue(inside.extras!!.keySet().toString(), inside.extras!!.keySet() == setOf(android.content.Intent.EXTRA_STREAM))
        } else ready(label(R.string.story_not_shared))
        assertTrue(java.io.File(context.cacheDir, "shared/PesaTrack.png").length() > 0L)
        compose.runOnIdle { whole.value = false }
        ready(label(R.string.story_month_title))
        capture("112-month-story")
        on()
        ready(label(R.string.story_out_joke))
        // Amounts hidden from the top of the page are hidden on every page after it.
        compose.onNodeWithContentDescription(label(R.string.plan_hide_amounts)).performClick()
        on(); on()
        ready(label(R.string.rpt_chapati))
        capture("113-month-story-hidden")
        assertTrue(compose.onAllNodes(hasText("24,000", substring = true) or hasText("48,000", substring = true)).fetchSemanticsNodes().isEmpty())
    }
    @Test fun paymentSlip() {
        val id = payment("Sample Mart and General Supplies", "EXPENSE", "SHOPPING", sampleMpesa) { put("review_state", "USER_CLASSIFIED"); put("fee_minor", 2_300L); put("counterparty_phone", "0700000000") }
        render { TransactionDetailScreen(PaddingValues(), id, {}) }
        ready("Sample Mart")
        val entry = hasText(label(R.string.det_action_slip)) and hasClickAction()
        compose.onNodeWithTag("transaction-details-list").performScrollToNode(hasText(label(R.string.det_action_slip)))
        compose.onNode(entry).performClick()
        ready(label(R.string.slip_paid))
        compose.onNodeWithText(label(R.string.rcp_save)).assertIsEnabled()
        assertTrue(compose.onAllNodes(hasText("SAMPLE", substring = false) or hasText("0700000000", substring = true)).fetchSemanticsNodes().isEmpty())
        captureModes("103-payment-slip")
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        ready("Sample Mart")
        compose.onNodeWithTag("transaction-details-list").assertExists()
    }
    @Test fun paymentInnerPages() {
        val id = payment("Sample Mart", "EXPENSE", "SHOPPING", sampleMpesa) { put("review_state", "USER_CLASSIFIED") }
        val row = TransactionStore.get(context).getById(id)!!
        val page = mutableIntStateOf(0)
        render { when (page.intValue) {
            0 -> ReceivableEntryDialog(emptyList(), null, "LENT", row, true, {}, {})
            1 -> TransactionReceiptPreview(row, com.kedevjimmy.pesatrack.data.local.TransactionAnnotation(), {}, {}, {}, {})
            else -> TransactionCategoryChooser(row, "SHOPPING", false, {}, { _, _ -> }, {}, {}, allowCorrections = true)
        } }
        compose.waitUntil(20_000) { compose.onAllNodesWithTag("shared-person-name").fetchSemanticsNodes().isNotEmpty() || narrowLargeText }
        if (!narrowLargeText) {
            compose.onNodeWithTag("split-bill-page").performScrollToNode(hasTestTag("receivable-entry-amount"))
            compose.onNodeWithTag("receivable-entry-amount").performTextInput("410")
            compose.onNodeWithTag("split-bill-page").performScrollToIndex(0)
        }
        captureModes("88-split-bill", overlay = true)
        compose.runOnIdle { page.intValue = 1; dark.value = false }
        captureModes("89-receipt-note", overlay = true)
        compose.runOnIdle { page.intValue = 2; dark.value = false }
        compose.waitUntil(20_000) { compose.onAllNodesWithTag("category-selection-list").fetchSemanticsNodes().isNotEmpty() }
        captureModes("90-choose-group", overlay = true)
    }
    private fun statements(): StatementShelf {
        val samples = StatementSamples(context)
        samples.saveMpesa(listOf(5))
        samples.saveMpesa(6..9)
        samples.saveMpesa(10..11)
        samples.saveBank()
        samples.saveBank(limited = true, month = 7)
        val reader = StatementShelfReader(context)
        val shelf = reader.read()
        reader.sort(shelf.lines.filter { "SAMPLE HOMES" in it.description && it.month < "2026-10" }, "RENT", remember = false)
        reader.sort(shelf.lines.filter { "SAMPLE MART" in it.description && it.month < "2026-10" }, "GROCERIES", remember = false)
        return reader.read()
    }
    private fun statementHost() = render { StatementIntelligenceDashboard({}, PaddingValues()) }
    private fun tapLabel(id: Int) { ready(label(id)); compose.onAllNodesWithText(label(id)).onFirst().performClick() }

    private fun scrollTo(tag: String, id: Int) { compose.onNodeWithTag(tag).performScrollToNode(hasText(label(id))); compose.waitForIdle() }
    @Test fun statementsShelf() {
        statements(); statementHost(); ready(label(R.string.stm_your_accounts)); captureModes("80-statements")
        compose.runOnIdle { dark.value = false }; scrollTo("statement-shelf", R.string.stm_more); captureModes("80-statements-end")
    }
    @Test fun statementsWent() { val shelf = statements(); render { StatementWentPage(shelf, StatementRoute.Went(), 2026, StatementRange.SIX_MONTHS, {}, PaddingValues(), {}, {}) }; ready(label(R.string.stm_by_name)); captureModes("81-went") }
    @Test fun statementsName() { val shelf = statements(); render { StatementNamePage(shelf, "SAMPLE HOMES", null, false, false, { _, _ -> null }, PaddingValues(), {}, {}, {}) {} }; ready(label(R.string.stm_tap_saves)); captureModes("82-name") }
    @Test fun statementsSorting() {
        val shelf = statements()
        render { androidx.compose.foundation.layout.Box {
            StatementNamePage(shelf, "SAMPLE HOMES", null, true, false, { _, _ -> null }, PaddingValues(), {}, {}, {}, "GROCERIES") {}
            WorkingNote("Sorting 40 payments into Groceries…", androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(bottom = 78.dp))
        } }
        captureModes("82-name-sorting")
    }
    @Test fun statementsMonth() { val shelf = statements(); render { StatementMonthPage(shelf, "2026-09", PaddingValues(), {}, {}, {}) }; ready(label(R.string.stm_you_spent)); captureModes("83-month") }
    @Test fun statementsBank() {
        val shelf = statements(); val bank = shelf.accounts.entries.first { "Equity" in it.value }.key
        render { StatementBankPage(shelf, bank, 2026, {}, StatementRange.SIX_MONTHS, {}, "2026-12", PaddingValues(), {}, {}, {}) }; ready(label(R.string.stm_last_balance)); captureModes("84-bank")
    }
    @Test fun statementsToActivity() {
        fun each(key: String, duplicate: Boolean = false, maybe: Boolean = false) = ToAdd(key, EverydayMoneyStore.Preview(StatementRow(1_790_000_000_000L, "Customer Transfer to - ASHA SAMPLE", -350_00, null), duplicate, maybe))
        val rows = listOf(each("a"), each("b"), each("c", maybe = true), each("d", duplicate = true))
        render { AddToActivityPage(rows, setOf("a", "b"), {}, false, null, PaddingValues(), {}, {}, { emptyList() }) }; captureModes("85-to-activity")
    }
    @Test fun statementsAdd() { statements(); render { StatementImportSheet({}, {}, statementOnly = true) }; compose.waitForIdle(); captureModes("85-add-statement", overlay = true) }
    @Test fun statementsCheck() {
        val check = PaperCheck("Sample M-Pesa", 142, "1 October to 31 December 2026", "96,200", "93,870", true, false, listOf(label(R.string.stm_whose_mpesa)), emptyList())
        render { CheckPaperPage(check, 12, ActivityCheck(118, 3, 9), false, null, PaddingValues(), {}, {}, {}, {}) {} }; captureModes("86-check-paper")
    }
    @Test fun statementsTwins() {
        fun seen(id: String, source: StatementEvidenceCorrelationPolicy.Source) = StatementEvidenceCorrelationPolicy.Observation(id, source, id, "w", "KES", 1_790_000_000_000L, -120_000, "SAMPLE0001", true, sourceTotalsVerified = true)
        val rows = listOf(seen("activity:4", StatementEvidenceCorrelationPolicy.Source.ACTIVITY), seen("p", StatementEvidenceCorrelationPolicy.Source.MPESA_STATEMENT))
        render { StatementTwinsContent(2026, mapOf("w" to "Sample M-Pesa"), listOf("a", "b").map { TwinQuestion(it, false, rows, null, true, false, true, false, false) }, null, null, emptyList(), false, false, null,
            PaddingValues(), {}, {}, {}, null) { _, _, _ -> } }; captureModes("87-twins")
    }
    @Test fun statementsEmpty() { statementHost(); ready(label(R.string.stm_can_tell)); captureModes("88-no-books") }
    @Test fun statementsLocked() { render { LockedPaperPage("sample-statement.pdf", "", false, {}, PaddingValues(), {}, {}) }; captureModes("89-locked") }
    @Test fun statementsPapers() { val shelf = statements(); render { SavedPapersPage(shelf, PaddingValues(), {}, {}, {}, {}) }; captureModes("90-papers") }
    @Test fun statementsLines() {
        val shelf = statements(); val route = mutableStateOf<StatementRoute?>(StatementRoute.Lines(setOf("2026-09")))
        render { route.value.let { if (it is StatementRoute.Lines) StatementLinesPage(shelf, it, PaddingValues(), {}, {}) else StatementLinePage(shelf, shelf.lines.first { each -> each.outMinor > 0L }, 4L, PaddingValues(), {}, {}, {}) } }
        captureModes("91-lines"); compose.runOnIdle { route.value = null }; captureModes("92-line")
    }
    @Test fun receiptPrinting() {
        val now = mutableStateOf(0f)
        val slip = MonthReceipt(1_796_100_000_000L, true, 6_500_000, listOf("Rent" to 3_000_000L, "Food" to 1_000_000L), 48_000, 4_048_000, 2_452_000, null, "Sample Shop", 4)
        render { Box(Modifier.padding(20.dp)) { ReceiptPrinter({ now.value }) { ReceiptSlip(slip, false) { stampLanded(now.value) } } } }
        listOf(20, 45, 70, 93, 100).forEach { frame -> compose.runOnIdle { now.value = frame / 100f }; capture("97-print-$frame-light", colours = 2) }
    }
    @Test fun lockPage() {
        render { AppLockKeypadSurface("12", 2, 4, false, null, false, true, true, false, {}, {}, {}, {}, {}, {}) }; captureModes("94-pin")
    }
    @Test fun lockPageWrongPin() {
        render { AppLockKeypadSurface("", 0, 4, false, "That PIN is not correct.", false, false, true, true, {}, {}, {}, {}, {}, {}) }; captureModes("95-pin-wrong")
    }
    @Test fun reviewSortsSpending() {
        val id = payment("Example Shop", "EXPENSE", "UNCATEGORIZED", sampleMpesa)
        val text = "TST00XXX01 Confirmed. Ksh1,240.00 sent to Equity Paybill Account for account 1234567. New M-PESA balance is Ksh1,720.00."
        val bank = "Confirmed. Payment of KES. 1,240.00 to EXAMPLE NAME Till No. 1234567 has been received. Ref. TST00XXX01."
        render {
            com.kedevjimmy.pesatrack.ui.screens.ReviewQuestionScreen(PaddingValues(), {}, {}, {},
                readMessages = { _, _ -> listOf("MPESA" to text, "Equity Bank" to bank).map { (sender, body) ->
                    com.kedevjimmy.pesatrack.ingestion.TransactionMessageEvidence(sender, body, 0L, "TST00XXX01", emptyList()) } })
        }
        val mpesa = context.getString(R.string.review_message, "M-Pesa")
        ready(mpesa)
        compose.onNodeWithText(text).assertDoesNotExist()
        captureModes("139-review-closed")
        compose.onNodeWithText(mpesa).performClick()
        compose.onNodeWithText(context.getString(R.string.review_message, "Equity Bank")).performClick()
        ready(bank)
        captureModes("140-review-message")
        compose.runOnIdle { dark.value = false }
        compose.onNodeWithText(label(R.string.review_answer_savings)).performScrollTo().performClick()
        ready(label(R.string.review_not_spending_line))
        captureModes("141-review-not-spending", overlay = true)
        fun row() = com.kedevjimmy.pesatrack.data.local.TransactionStore.get(context).getById(id)!!
        assertEquals("Nothing is saved before Save", "EXPENSE", row().direction)
        compose.onNodeWithText(label(R.string.review_repay_save)).performClick()
        compose.waitUntil(20_000) { row().category == "SAVINGS" }
        assertEquals("TRANSFER", row().direction)
    }
    @Test fun reviewKeepsItsMessageDropDown() {
        payment("Example Shop", "EXPENSE", "UNCATEGORIZED", sampleMpesa)
        val found = java.util.concurrent.CountDownLatch(1)
        val reads = java.util.concurrent.atomic.AtomicInteger()
        render {
            com.kedevjimmy.pesatrack.ui.screens.ReviewQuestionScreen(PaddingValues(), {}, {}, {},
                readMessages = { _, _ -> reads.incrementAndGet(); found.await()
                    listOf(com.kedevjimmy.pesatrack.ingestion.TransactionMessageEvidence("MPESA", "TST00XXX01 Confirmed.", 0L, "TST00XXX01", emptyList())) })
        }
        ready(label(R.string.det_message_loading))
        found.countDown()
        val mpesa = context.getString(R.string.review_message, "M-Pesa")
        ready(mpesa)
        compose.runOnIdle { com.kedevjimmy.pesatrack.data.local.LedgerUpdateBus.notifyChanged() }
        compose.waitForIdle()
        compose.onNodeWithText(mpesa).assertExists()
        assertEquals("A ledger change does not read the inbox again", 1, reads.get())
    }
    @Test fun sortByName() {
        var n = 0
        fun add(name: String, times: Int, direction: String = "EXPENSE") = repeat(times) {
            n++
            payment(name, direction, "UNCATEGORIZED", sampleMpesa) {
                put("fingerprint", "by-name-$n"); put("transaction_code", "BYNAME$n")
                if (direction == "INCOME") put("review_state", "NEEDS_REVIEW")
            }
        }
        add("Sample Foods", 5); add("Sample Petrol Station", 4); add("Sample Person", 3); add("Example Sender", 1, "INCOME")
        render { com.kedevjimmy.pesatrack.ui.screens.SortByNamePage(PaddingValues(), {}, {}, {}) }
        ready("Sample Foods")
        captureModes("150-sort-by-name")
        compose.runOnIdle { dark.value = false }
        compose.onNodeWithText(label(R.string.name_choose)).performScrollTo().performClick()
        ready(label(R.string.name_usual))
        capture("151-sort-name-sheet", overlay = true)
    }

    @Test fun reviewMoneyIn() {
        payment("Example Sender", "INCOME", "UNCATEGORIZED", sampleMpesa) { put("review_state", "NEEDS_REVIEW") }
        render { com.kedevjimmy.pesatrack.ui.screens.ReviewQuestionScreen(PaddingValues(), {}, {}, {}) }
        ready(label(R.string.review_answer_other))
        captureModes("130-review-money-in")
    }
    @Test fun activityPeriodsAndFilters() {
        fixture()
        val wallet = AccountStore.get(context).listAccounts().first().id
        repeat(6) { payment("Example Duka ${it + 1}", "EXPENSE", "SHOPPING", wallet) { put("fingerprint", "polish-$it"); put("transaction_code", "POLISH$it") } }
        render { ActivityScreen(PaddingValues(), onTransactionClick = {}) }
        ready(label(R.string.activity_v2_income))
        compose.onNodeWithContentDescription(label(R.string.activity_later)).assertIsNotEnabled()
        compose.onNodeWithContentDescription(label(R.string.activity_earlier)).performClick()
        compose.waitUntil(20_000) { compose.onAllNodes(hasContentDescription(label(R.string.activity_later)) and isEnabled()).fetchSemanticsNodes().size == 1 }
        compose.onNodeWithContentDescription(label(R.string.activity_later)).performClick()
        listOf(R.string.activity_v2_week to "132-activity-week", R.string.activity_v2_year to "133-activity-year").forEach { (period, name) ->
            compose.runOnIdle { dark.value = false }
            ready(label(period))
            compose.onNodeWithText(label(period)).performClick()
            ready(label(R.string.activity_v2_income))
            captureModes(name)
        }
        compose.runOnIdle { dark.value = false }
        compose.onNodeWithContentDescription("Advanced filters and tools").performClick()
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("M-Pesa"))
        captureModes("131-activity-filters")
    }
    @Test fun homeShowsTheWholePicture() {
        val wallet = AccountOwnershipConsentStore(context).createOwnedAccount("Example M-Pesa", AccountType.MOBILE_WALLET)
        AccountStore.get(context).updateDetails(wallet.id, "0700000000", 624_000, System.currentTimeMillis())
        val old = System.currentTimeMillis() - 40L * 86_400_000L
        payment("Example Old Duka", "EXPENSE", "SHOPPING", wallet.id) { put("occurred_at_epoch_ms", old); put("fingerprint", "old-one") }
        payment("Example Supermarket", "EXPENSE", "GROCERIES", wallet.id) { put("transaction_code", "WHOLE1") }
        render { PesaTrackApp(themeMode = if (dark.value) ThemeMode.DARK else ThemeMode.LIGHT,
            onThemeModeChange = {}, setupComplete = true, onSetupComplete = {}) }
        ready(label(R.string.home_accounts_title))
        captureModes("143-home-top")
        compose.runOnIdle { dark.value = false }
        val home = compose.onAllNodes(hasScrollToNodeAction()).onFirst()
        home.performScrollToNode(hasText(label(R.string.home_week_title)))
        home.performScrollToNode(hasText("Example Old Duka", substring = true))
        captureModes("144-home-lower")
    }
    @Test fun openingFrames() {
        val now = mutableStateOf(0f)
        render { StartupOpening { now.value } }
        listOf(14, 20, 28, 36, 46, 56, 62, 68, 74, 80, 88, 100).forEach { frame -> compose.runOnIdle { now.value = frame / 100f; dark.value = false }; // Some moments are one blue and the logo, so they hold few colours.
            capture("93-opening-$frame-light", colours = 2); compose.runOnIdle { dark.value = true }; capture("93-opening-$frame-dark", colours = 2) }
    }
    @Test fun billQuestionCardPicture() {
        render { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(16.dp)) {
            com.kedevjimmy.pesatrack.ui.screens.BillQuestionCard("Rent", "KES 15,000", "Example Caretaker", {}, {})
        } }
        ready("Was this your Rent?")
        captureModes("125-bill-question")
    }
    @Test fun billMarkSheetPicture() {
        render { androidx.compose.material3.Surface {
            com.kedevjimmy.pesatrack.ui.screens.BillMarkContent("Rent", "KES 15,000", false, {}, "See all bills", {}, {})
        } }
        ready("Already paid")
        captureModes("126-bill-already-paid")
    }
    // A short screen, so Home still scrolls far enough with its amounts hidden.
    @org.robolectric.annotation.Config(qualifiers = "+h560dp")
    @Test fun slimHeader() {
        fixture()
        val wallet = AccountStore.get(context).listAccounts().first().id
        repeat(12) { payment("Example Duka ${it + 1}", "EXPENSE", "SHOPPING", wallet) { put("fingerprint", "slim-$it"); put("transaction_code", "SLIM$it") } }
        render { PesaTrackApp(themeMode = if (dark.value) ThemeMode.DARK else ThemeMode.LIGHT,
            onThemeModeChange = {}, setupComplete = true, onSetupComplete = {}) }
        ready(label(R.string.home_safe_title))
        val top = label(R.string.home_safe_title) + ", "
        fun slim(start: String) = compose.onAllNodes(hasContentDescription(start, substring = true) and hasClickAction()).fetchSemanticsNodes()
        val home = compose.onAllNodes(hasScrollToNodeAction()).onFirst()
        home.performScrollToIndex(0)
        assertTrue("The big amount is on screen, so the bar keeps the greeting", slim(top).isEmpty())
        home.performTouchInput { swipeUp(bottom, bottom - 150 * density, 400) }
        capture("117-home-halfway-light")
        home.performScrollToNode(hasText("Example Duka 1", substring = true))
        compose.waitUntil(20_000) { slim(top).size == 1 }
        captureModes("117-home-slim")
        compose.runOnIdle { dark.value = false }
        compose.onNodeWithContentDescription(label(R.string.hero_hide_balances)).performClick()
        // Hidden amounts make Home shorter, which can bring the big figure back on screen.
        home.performTouchInput { swipeUp() }
        compose.waitUntil(20_000) { slim(top + HOME_MASK).size == 1 }
        capture("117-home-slim-hidden-light")
        compose.onNodeWithContentDescription(label(R.string.hero_show_balances)).performClick()
        compose.onNode(hasContentDescription(top, substring = true) and hasClickAction()).performClick()
        compose.waitUntil(20_000) { slim(top).isEmpty() }
        compose.onNode((hasText(label(R.string.nav_activity)) or hasContentDescription(label(R.string.nav_activity))) and hasClickAction()).performClick()
        ready(label(R.string.activity_v2_spent))
        val spent = label(R.string.slim_spent).substringBefore("%")
        val list = compose.onAllNodes(hasScrollToNodeAction()).onFirst()
        list.performScrollToIndex(0)
        assertTrue(slim(spent).isEmpty())
        list.performScrollToNode(hasText("Example Duka 4", substring = true))
        compose.waitUntil(20_000) { slim(spent).size == 1 }
        captureModes("118-activity-slim")
        compose.runOnIdle { dark.value = false }
        // The filters stay within reach under the bar.
        compose.onNodeWithText(label(R.string.activity_chip_in)).assertIsDisplayed().performClick()
        compose.waitUntil(20_000) { compose.onAllNodes(hasText("Example Duka", substring = true)).fetchSemanticsNodes().isEmpty() }
        list.performScrollToNode(hasText("Example income", substring = true))
    }
    @Test fun slideToSort() {
        fixture()
        val wallet = AccountStore.get(context).listAccounts().first().id
        val ids = List(3) { payment("Example Duka", "EXPENSE", "UNCATEGORIZED", wallet) { put("fingerprint", "slide-$it"); put("transaction_code", "SLIDE$it") } }
        val opened = mutableListOf<Long>()
        val group = { id: Long -> TransactionStore.get(context).getById(id)!!.category }
        render { ActivityScreen(PaddingValues(), onTransactionClick = { opened += it }) }
        ready(label(R.string.slide_hint))
        val list = compose.onAllNodes(hasScrollToNodeAction()).onFirst()
        list.performScrollToNode(hasText(label(R.string.slide_hint)))
        captureModes("119-slide-hint")
        compose.runOnIdle { dark.value = false }
        // Content above the hint can finish loading after the first scroll and push Close off screen, where a tap is lost.
        list.performScrollToNode(hasContentDescription(label(R.string.slide_hint_close)))
        compose.onNodeWithContentDescription(label(R.string.slide_hint_close)).performClick()
        compose.waitUntil(20_000) { compose.onAllNodesWithText(label(R.string.slide_hint)).fetchSemanticsNodes().isEmpty() }
        val row = { compose.onAllNodes(hasText("Example Duka", substring = true) and hasClickAction()).onFirst() }
        list.performScrollToNode(hasText("Example Duka", substring = true))
        // Let go early: it slides back and asks nothing.
        row().performTouchInput { down(center); moveBy(Offset(60 * density, 0f)); moveBy(Offset(10 * density, 0f)) }
        capture("119-slide-early-light")
        row().performTouchInput { up() }
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithText(label(R.string.slide_guesses)).fetchSemanticsNodes().isEmpty())
        // Far enough, to the left this time.
        row().performTouchInput { down(center); repeat(8) { moveBy(Offset(-20 * density, 0f)) }; up() }
        ready(label(R.string.slide_guesses))
        captureModes("120-slide-ask", overlay = true)
        compose.runOnIdle { dark.value = false }
        assertEquals("Nothing is saved until a group is tapped", listOf("UNCATEGORIZED", "UNCATEGORIZED", "UNCATEGORIZED"), ids.map(group))
        compose.onNode(hasText("Shopping") and hasClickAction()).performScrollTo().performClick()
        ready(label(R.string.slide_done))
        assertEquals(listOf("SHOPPING", "SHOPPING", "SHOPPING"), ids.map(group))
        captureModes("121-slide-done")
        compose.runOnIdle { dark.value = false }
        compose.onNodeWithText(label(R.string.slide_undo)).performClick()
        compose.waitUntil(20_000) { ids.map(group) == listOf("UNCATEGORIZED", "UNCATEGORIZED", "UNCATEGORIZED") }
        compose.waitUntil(20_000) { compose.onAllNodesWithText(label(R.string.slide_done)).fetchSemanticsNodes().isEmpty() }
        assertTrue("Sliding never opens the payment", opened.isEmpty())
        // The list draws the three payments again without a group.
        compose.waitUntil(20_000) { runCatching {
            list.performScrollToNode(hasText("Example Duka", substring = true) and hasText("Uncategorized", substring = true))
        }.isSuccess }
        compose.waitUntil(20_000) { compose.onAllNodes(hasText("Example Duka", substring = true) and hasText("Shopping", substring = true) and hasClickAction()).fetchSemanticsNodes().isEmpty() &&
            compose.onAllNodes(hasText("Example Duka", substring = true) and hasText("Uncategorized", substring = true) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        list.performScrollToNode(hasText("Example Duka", substring = true))
        row().performClick()
        compose.runOnIdle { assertEquals("Tapping still does", 1, opened.size) }
    }
    @Test fun mainDestinationScreens() {
        fixture()
        render { PesaTrackApp(themeMode = if (dark.value) ThemeMode.DARK else ThemeMode.LIGHT,
            onThemeModeChange = {}, setupComplete = true, onSetupComplete = {}) }
        val screens = listOf("01-home" to R.string.nav_home, "02-activity" to R.string.nav_activity,
            "03-plan" to R.string.nav_plan, "04-accounts" to R.string.nav_accounts)
        for ((name,id) in screens) {
            compose.onNode((hasText(label(id)) or hasContentDescription(label(id))) and hasClickAction()).performClick()
            when (id) {
                R.string.nav_home -> ready("Groceries")
                R.string.nav_activity -> ready(label(R.string.activity_v2_spent))
                R.string.nav_plan -> ready(label(R.string.plan_how))
                R.string.nav_accounts -> ready(label(R.string.acc_banks))
            }
            if (narrowLargeText && id == R.string.nav_home) {
                compose.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(0)
            }
            compose.waitForIdle()
            captureModes(name)
            compose.runOnIdle { dark.value = false }
            if (id == R.string.nav_home) {
                val list = compose.onAllNodes(hasScrollToNodeAction()).onFirst()
                list.performScrollToNode(hasText("Example supermarket"))
                captureModes("01-home-lower")
                compose.runOnIdle { dark.value = false }
            }
        }
        compose.onNode((hasText(label(R.string.nav_home)) or hasContentDescription(label(R.string.nav_home))) and hasClickAction()).performClick()
        ready(label(R.string.home_action_add))
        compose.onNode(hasText(label(R.string.home_action_add)) and hasClickAction()).performScrollTo().performClick()
        ready(label(R.string.emerald_quick_log_title))
        if (narrowLargeText) ready(label(R.string.emerald_quick_log_amount))
        compose.onNode(hasText(label(R.string.emerald_quick_log_amount)) and hasSetTextAction()).performTextInput("1250")
        captureModes("11-quick-log", overlay = true)
    }
}


/** Repeat the real layout at 360dp with the largest 2x font scale. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33], qualifiers = "w360dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EmeraldNarrowEvidenceTest : EmeraldRenderEvidenceTest() {
    override val narrowLargeText = true

    /** A busy computer can take longer than three seconds to load a page; until then there is nothing to scroll. */
    @Test fun readyWaitsForAPageThatLoadsSlowly() {
        val loaded = mutableStateOf(false)
        render {
            androidx.compose.runtime.LaunchedEffect(Unit) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Thread.sleep(4_000) }
                loaded.value = true
            }
            if (loaded.value) androidx.compose.foundation.lazy.LazyColumn {
                items(60) { androidx.compose.material3.Text("Row $it") }
            }
        }
        ready("Row 59")
        compose.onNodeWithText("Row 59").assertIsDisplayed()
    }
    override val evidenceSuffix = "-360dp-2x"
}
