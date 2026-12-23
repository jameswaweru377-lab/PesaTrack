package com.kedevjimmy.pesatrack.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.inspector.WindowInspector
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
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
        PesaTrackDatabase.resetForTests()
        context.deleteDatabase("pesatrack.db")
        com.kedevjimmy.pesatrack.ui.theme.AppColorThemes.choose(context,
            com.kedevjimmy.pesatrack.ui.theme.AppColorTheme.WAVE)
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
        store.addEntry("visual-fixture-in", wallet.id, 13500000, now - 86400000,
            "Example income", TransactionCategory.INCOME.name, true)
        store.addEntry("visual-fixture-out", wallet.id, 485000, now,
            "Example supermarket", TransactionCategory.GROCERIES.name, false)
        store.addEntry("visual-fixture-bills", wallet.id, 390000, now - 2 * 86400000L,
            "Example electricity", TransactionCategory.ELECTRICITY.name, false)
        store.addEntry("visual-fixture-transport", bank.id, 225000, now - 4 * 86400000L,
            "Example bus", TransactionCategory.TRANSPORT.name, false)
        BudgetStore.get(context).save(TransactionCategory.GROCERIES.name, 2200000)
        BudgetStore.get(context).save(TransactionCategory.TRANSPORT.name, 1500000)
        context.getSharedPreferences("pesatrack_preferences", Context.MODE_PRIVATE).edit()
            .putString("profile_name", "Example Owner").commit()
        return TransactionStore.get(context).recent().first { it.counterparty == "Example supermarket" }.id
    }

    private fun render(screen: @Composable () -> Unit) {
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
    private fun capture(name: String, overlay: Boolean = false) {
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
        assertTrue("Screenshot must not be a blank surface: $name", colors.size > 20)
        val directory = File("build/emerald-visual-evidence").apply { mkdirs() }
        File(directory, "$name$evidenceSuffix.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val lab = File("build/python-lab").apply { mkdirs() }
        File(lab, "shot-$name$evidenceSuffix.json").writeText("\"" + java.util.Base64.getEncoder().encodeToString(File(directory, "$name$evidenceSuffix.png").readBytes()) + "\"")
    }
    private fun captureModes(name: String, overlay: Boolean = false) {
        capture("$name-light", overlay)
        compose.runOnIdle { dark.value = true }
        capture("$name-dark", overlay)
    }
    private fun ready(text: String) {
        if (narrowLargeText) {
            try { compose.waitUntil(3000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() } }
            catch (_: ComposeTimeoutException) {
                compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText(text, substring = true))
            }
        } else compose.waitUntil(20_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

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
    @Test fun reports() {
        fixture()
        render { ReportsInsightsScreen(PaddingValues(), {}) }
        ready(label(R.string.emerald_pace_title))
        captureModes("10-reports")
    }
    @Test fun profile() {
        fixture()
        render { ProfileScreen(PaddingValues(), {}, {}, themeMode = if (dark.value) ThemeMode.DARK else ThemeMode.LIGHT) }
        ready("Example Owner")
        captureModes("06-profile")
    }
    @Test fun settings() {
        fixture()
        render { ProfileScreen(PaddingValues(), {}, {}, initialPage = "settings") }
        ready(label(R.string.emerald_settings_money))
        captureModes("05-settings")
    }
    @Test fun transactionDetails() {
        val id = fixture()
        render { TransactionDetailScreen(PaddingValues(), id, {}) }
        ready("Example supermarket")
        captureModes("12-transaction")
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
                R.string.nav_home -> ready("Example supermarket")
                R.string.nav_activity -> ready(label(R.string.activity_v2_spent))
                R.string.nav_plan -> ready(label(R.string.plan_how))
                R.string.nav_accounts -> ready("Example bank")
            }
            if (narrowLargeText && id == R.string.nav_home) {
                compose.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(0)
            }
            compose.waitForIdle()
            captureModes(name)
            compose.runOnIdle { dark.value = false }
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
    override val evidenceSuffix = "-360dp-2x"
}
