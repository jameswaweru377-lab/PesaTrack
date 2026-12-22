"""Fast, dependency-free guard for the approved premium Compose palette.

This is a source contract, not an Android rendering or accessibility test.
"""

from pathlib import Path
import re
import unittest


ROOT = Path(__file__).resolve().parents[1]
THEME = ROOT / "app/src/main/java/com/kedevjimmy/pesatrack/ui/theme"
SCREENS = ROOT / "app/src/main/java/com/kedevjimmy/pesatrack/ui/screens"
COMPONENTS = ROOT / "app/src/main/java/com/kedevjimmy/pesatrack/ui/components"


def source(path: Path) -> str:
    return path.read_text(encoding="utf-8")


def contrast_ratio(hex_a: str, hex_b: str) -> float:
    def luminance(hex_rgb: str) -> float:
        values = [int(hex_rgb[offset:offset + 2], 16) / 255 for offset in (0, 2, 4)]
        rgb = [v / 12.92 if v <= .04045 else ((v + .055) / 1.055) ** 2.4 for v in values]
        return sum(v * w for v, w in zip(rgb, (.2126, .7152, .0722)))

    light, dark = sorted((luminance(hex_a), luminance(hex_b)), reverse=True)
    return (light + .05) / (dark + .05)


class PremiumUiContractTest(unittest.TestCase):
    def test_one_reference_palette_owns_approved_sage_colours(self):
        self.assertTrue((THEME / "PremiumVisualTokens.kt").exists(), "PremiumVisualTokens.kt is missing")
        palette = source(THEME / "PremiumVisualTokens.kt") + source(THEME / "AppColorThemes.kt")
        for colour in ("0xFF123D2B", "0xFFF8F8F3", "0xFFFFFFFF", "0xFFE8F1DF", "0xFFE5E9E3", "0xFFD4E8C8", "0xFFFFEBB0"):
            with self.subTest(colour=colour):
                self.assertIn(colour, palette)
        profile = source(THEME / "ProfileVisualColors.kt")
        self.assertIn("PremiumVisualTokens.coffee", profile)
        self.assertIn("PremiumVisualTokens.cream", profile)

    def test_wave_upgrade_and_active_screen_contract(self):
        themes = source(THEME / "AppColorThemes.kt")
        self.assertIn("wave_palette_applied", themes)
        self.assertIn("mutableStateOf(AppColorTheme.WAVE)", themes)
        self.assertIn("0xFFF7F9FC", themes)
        self.assertIn("0xFF059669", themes)
        self.assertGreaterEqual(contrast_ratio("06140E", "059669"), 4.5)
        home = source(SCREENS / "HomeScreen.kt")
        order = [home.index(f'item(key = "{key}")') for key in ("brown-money-hero", "home-actions", "home-spending", "brown-recent", "home-trusted-money-flow", "home-category-spending")]
        self.assertEqual(order, sorted(order))
        shell = source(COMPONENTS / "AppScaffold.kt")
        modal = shell[shell.index("if (toolsOpen)"):]
        self.assertIn("ManualEntrySheet(", modal)
        self.assertIn("StatementImportSheet(", modal)
        self.assertNotIn("ActivityMoneyActions(", modal)
        screen = source(SCREENS / "PesaTrackWelcomePage.kt")
        self.assertIn("MaterialTheme.colorScheme.background", screen)
        self.assertIn("WelcomeExampleCard(", screen)
        consent = source(SCREENS / "OnboardingLocalProfilePage.kt")
        self.assertIn("if (error == null) showConsent = true", consent)
        self.assertIn("saveProfile(requestSms = false)", consent)
        self.assertIn("saveProfile(requestSms = true)", consent)
        self.assertIn("QuickSetupField(", source(SCREENS / "PhaseFourQuickSetup.kt"))

    def test_sage_text_contrast(self):
        for fg, bg in (("202121", "F8F8F3"), ("62615D", "FFFFFF"), ("FFFFFF", "123D2B"), ("195B27", "E7F1D6")):
            self.assertGreaterEqual(contrast_ratio(fg, bg), 4.5)

    def test_transaction_detail_has_single_evidence_group_and_local_images(self):
        screen = source(SCREENS / "TransactionDetailScreen.kt")
        self.assertNotIn('item(key = "transaction-evidence-group")', screen)
        self.assertIn("details = {", screen)
        for label in ("Original message", "Linked evidence", "Merchant history"):
            self.assertIn(f'title = "{label}"', screen)
        components = source(SCREENS / "BrownTransactionDetailsComponents.kt")
        self.assertIn("transactionHeroResource(item.category, category)", components)
        self.assertNotIn('"Receipt", if (hasReceipt)', components)
        arts = ROOT / "app/src/main/res/drawable-nodpi"
        self.assertEqual(len(list(arts.glob("transaction_hero_*.webp"))), 23)
        self.assertTrue((arts / "transaction_grocery_hero.webp").exists())

    def test_material_light_theme_uses_shared_neutral_palette(self):
        theme = source(THEME / "Theme.kt")
        self.assertIn("primary = PremiumVisualTokens.primaryAction", theme)
        self.assertIn("background = PremiumVisualTokens.cream", theme)
        self.assertIn("surface = PremiumVisualTokens.card", theme)
        self.assertNotIn("primary = AuroraIndigo,", theme)

    def test_more_and_plan_no_longer_override_the_premium_identity(self):
        more = source(THEME / "MoreMonochromeTheme.kt")
        self.assertNotIn("primary = Color.Black", more)
        plan = source(SCREENS / "PlanVibrantComponents.kt")
        self.assertIn("val violet get() = PremiumVisualTokens.coffee", plan)
        self.assertIn("val canvas get() = PremiumVisualTokens.cream", plan)
        self.assertNotIn("0xFF6416F5", plan)

    def test_shared_card_geometry_remains_compact_and_tappable(self):
        tokens = source(THEME / "PesaDesignTokens.kt")
        self.assertIn("val minimumTouchTarget = 48.dp", tokens)
        self.assertIn("val sectionGap", tokens)
        self.assertIn("val innerRadius", tokens)

    def test_active_navigation_and_plan_use_the_unified_palette(self):
        navigation = source(SCREENS / "BrownHomeNavigation.kt")
        self.assertIn("val canvas get() = PremiumVisualTokens.cream", navigation)
        self.assertIn("val coffee get() = PremiumVisualTokens.coffee", navigation)
        shell = source(ROOT / "app/src/main/java/com/kedevjimmy/pesatrack/ui/components/AppScaffold.kt")
        self.assertIn("containerColor = MaterialTheme.colorScheme.background", shell)
        self.assertNotIn("currentTab == MainTab.ACCOUNTS -> BrownHomePalette.canvas", shell)
        plan = source(SCREENS / "PlanVibrantComponents.kt")
        self.assertNotIn("0xFF790FFF", plan)
        self.assertNotIn("0xFF6920EF", plan)

    def test_statement_header_and_activity_account_review_have_no_purple_surface(self):
        statements = source(SCREENS / "StatementUnifiedOverviewPage.kt")
        self.assertNotIn("0xFF8B43FF", statements)
        self.assertNotIn("0xFFEDEBFF", statements)
        activity = source(SCREENS / "ActivityScreen.kt")
        self.assertNotIn("0xFFEDE6FF", activity)
        self.assertNotIn("0xFFE9E2FF", activity)

    def test_paycheck_import_action_uses_coffee_instead_of_legacy_purple(self):
        paycheck = source(SCREENS / "PaycheckDashboard.kt")
        self.assertNotIn("0xFF6833DB", paycheck)
        self.assertNotIn("0xFF4B319C", paycheck)
        self.assertIn("PremiumVisualTokens.coffee", paycheck)

    def test_reachable_concept_hero_and_tiles_use_shared_premium_palette(self):
        concepts = source(COMPONENTS / "ReferenceConceptComponents.kt")
        for legacy in ("0xFF5B55E7", "0xFF7C6FF2", "0xFF3933A8", "0xFFA69CFF", "0xFFF0EFFF"):
            with self.subTest(legacy=legacy):
                self.assertNotIn(legacy, concepts)
        self.assertIn("PremiumVisualTokens.coffee", concepts)
        self.assertIn("PremiumVisualTokens.cream", concepts)

    def test_bills_and_goals_illustrated_progress_no_longer_reuses_indigo(self):
        bills = source(SCREENS / "BillsReferenceScreen.kt")
        goals = source(SCREENS / "GoalReferenceScreen.kt")
        self.assertNotIn("0xFF3933A8", bills)
        for legacy in ("0xFF7C6FF2", "0xFF5B55E7", "0xFF4F46D8"):
            with self.subTest(legacy=legacy):
                self.assertNotIn(legacy, goals)

    def test_statement_filters_and_cards_share_premium_surface(self):
        unified = source(SCREENS / "StatementUnifiedOverviewPage.kt")
        overview = source(SCREENS / "StatementOverviewPage.kt")
        self.assertNotIn("Surface(color = Color.White, shape = RoundedCornerShape(14.dp)", unified)
        self.assertNotIn("color = Color.White,\n        shape = RoundedCornerShape(22.dp)", overview)
        self.assertNotIn("color = Color.White,\n        shape = RoundedCornerShape(19.dp)", overview)

    def test_appearance_page_uses_current_theme_options(self):
        appearance = source(SCREENS / "ProfileAppearancePage.kt")
        self.assertIn("LightColorThemePicker()", appearance)
        self.assertNotIn("ThemeMode.entries.forEachIndexed", appearance)
        main = source(ROOT / "app/src/main/java/com/kedevjimmy/pesatrack/MainActivity.kt")
        self.assertIn('displayPrefs.getBoolean("dark_surface", false)', main)
        self.assertIn("val useDark = themeMode == ThemeMode.DARK", main)
        self.assertIn('ProfileBanner("Make PesaTrack feel like yours"', appearance)
        self.assertNotIn(".background(Color(0xFF101310))", appearance)

    def test_onboarding_welcome_is_short_and_uncluttered(self):
        welcome = source(SCREENS / "PesaTrackWelcomePage.kt")
        strings = source(ROOT / "app/src/main/res/values/strings.xml")
        self.assertIn("stringResource(R.string.welcome_safe_spend_description)", welcome)
        self.assertIn("Track supported M-Pesa and bank alerts. Financial processing stays on your phone.", strings)
        self.assertNotIn("onboarding_cafe_clean", welcome)
        self.assertNotIn("onSkip", welcome)
        self.assertNotIn("ApprovedReferenceHero(", welcome)
        self.assertNotIn("Understand spending and debts", welcome)

    def test_first_run_has_one_welcome_instead_of_a_second_setup_welcome(self):
        app = source(ROOT / "app/src/main/java/com/kedevjimmy/pesatrack/ui/PesaTrackApp.kt")
        self.assertNotIn("OnboardingScreen(", app)
        self.assertEqual(app.count("SmartOnboardingSetupScreen("), 2,
                         "Both legacy and current entry routes must use the single setup flow")
        self.assertNotIn('navController.navigate("smart-onboarding-setup")', app)

    def test_premium_splash_and_welcome_use_bundled_visuals(self):
        splash = source(SCREENS / "StartupSplashScreen.kt")
        welcome = source(SCREENS / "PesaTrackWelcomePage.kt")
        for file in (splash, welcome):
            self.assertNotIn("onboarding_cafe_clean", file)
            self.assertIn("PremiumVisualTokens.darkCanvas", file)
        self.assertIn("PesaLogoMark(size = 88.dp)", splash)
        self.assertIn("stringResource(R.string.welcome_safe_spend_title)", welcome)
        self.assertIn("WelcomeExampleHero(", welcome)
        self.assertIn("KesMoneyFormat.signed", welcome)
        self.assertIn("clearAndSetSemantics", welcome)
        self.assertNotIn("WelcomeRings(", welcome)
        self.assertNotIn("painterResource(", welcome)
        self.assertNotIn("viewModel(", welcome)
        self.assertIn("onClick = onGetStarted", welcome)
        self.assertIn("colors = ButtonDefaults.buttonColors(", welcome)
        self.assertIn("onGetStarted", welcome)
        self.assertNotIn("onSkip", welcome)

    def test_onboarding_drops_old_step_dots_and_import_choices(self):
        setup = source(SCREENS / "SmartOnboardingSetupScreen.kt")
        self.assertIn("OnboardingLocalProfilePage(", setup)
        self.assertIn("OnboardingDarkScanPage(", setup)
        self.assertNotIn("StageProgress(stage)", setup)
        self.assertIn("ALL_HISTORY_SELECTION", setup)

    def test_sms_disclosure_preserves_explicit_consent(self):
        privacy = source(SCREENS / "ApprovedPrivacyConsentPage.kt")
        self.assertIn("accepted && !busy", privacy)
        self.assertIn("onContinueWithout", privacy)
        self.assertNotIn("ApprovedReferenceHero(privacy = true)", privacy)

    def test_import_analysis_uses_current_scan_instead_of_retired_hero(self):
        setup = source(SCREENS / "SmartOnboardingSetupScreen.kt")
        scan = source(SCREENS / "OnboardingDarkScanPage.kt")
        self.assertIn("OnboardingDarkScanPage(importing = smsGranted, phase = phase)", setup)
        self.assertIn("Icons.Rounded.ReceiptLong", scan)
        self.assertNotIn("R.drawable.onboarding_analysis_hero", scan)
        self.assertNotIn("ApprovedAnalysisPage(", setup)

    def test_import_progress_is_honest_and_uses_theme_surfaces(self):
        scan = source(SCREENS / "OnboardingDarkScanPage.kt")
        setup = source(SCREENS / "SmartOnboardingSetupScreen.kt")
        self.assertIn("CircularProgressIndicator(", scan)
        self.assertNotIn("progress =", scan)
        self.assertIn("PremiumVisualTokens.cream", scan)
        self.assertIn("Text(phase", scan)
        self.assertIn('"Checking for duplicates…"', setup)

    def test_sms_disclosure_and_account_review_stay_compact_and_explicit(self):
        privacy = source(SCREENS / "OnboardingLocalProfilePage.kt")
        review = source(SCREENS / "OnboardingDiscoveryPage.kt")
        setup = source(SCREENS / "SmartOnboardingSetupScreen.kt")
        self.assertIn("SmsAccessConsentStore.setAccepted", privacy)
        self.assertNotIn("onContinueWithout", privacy)
        self.assertIn("selectedOwnedKeys = emptySet()", setup)
        self.assertNotIn("I’ll choose later", review)

    def test_recent_sms_permission_flows_directly_to_progress(self):
        setup = source(SCREENS / "SmartOnboardingSetupScreen.kt")
        privacy = source(SCREENS / "OnboardingLocalProfilePage.kt")
        sms_result = setup.split("MessageAccessAction.OPEN_NOTIFICATIONS ->", 1)[1].split("LaunchedEffect(", 1)[0]
        self.assertNotIn("stage = SmartSetupStage.IMPORT", sms_result,
                         "After granting SMS permission, a second range page must not interrupt import")
        self.assertIn("stage = SmartSetupStage.ANALYZE", sms_result)
        self.assertIn("RequestPermission()", setup)
        self.assertIn("R.string.profile_setup_start_scan", privacy)
        self.assertIn('name="profile_setup_start_scan">Allow SMS auto-sync</string>',
                      source(ROOT / "app/src/main/res/values/strings.xml"))
        self.assertNotIn("Change dates", privacy)

    def test_local_pin_setup_follows_reference_without_remote_registration(self):
        pin = source(SCREENS / "MandatoryAppLockSetupScreen.kt")
        self.assertIn("OnboardingPinHero(", pin)
        self.assertIn("PasswordVisualTransformation()", pin)
        self.assertIn("manager.setPin(pin)", pin)
        self.assertNotIn("Safaricom phone number", pin)
        self.assertNotIn("Create Account", pin)

    def test_restoration_progress_only_appears_during_a_real_restore(self):
        restore = source(SCREENS / "BackupRestoreFlow.kt")
        self.assertIn('"Restoring your data…"', restore)
        self.assertIn("OnboardingProgressPanel(", restore)
        self.assertIn("RestoreStep.REVIEW -> {\n                            if (busy)", restore)

    def test_account_ownership_search_comes_first(self):
        review = source(SCREENS / "OnboardingDiscoveryPage.kt")
        self.assertIn("Select only the services you personally use.", review)
        self.assertNotIn('Text("Top 5"', review)
        self.assertLess(review.index("Search banks and money services"),
                        review.index("matchingDetected.forEach"))

    def test_profile_replaces_more_with_workspaces_and_settings(self):
        profile = source(SCREENS / "ProfileEditorialHome.kt")
        workspace = source(SCREENS / "ProfileWorkspaceAndSettings.kt")
        navigation = source(SCREENS / "BrownHomeNavigation.kt")
        scaffold = source(COMPONENTS / "AppScaffold.kt")
        app = source(ROOT / "app/src/main/java/com/kedevjimmy/pesatrack/ui/PesaTrackApp.kt")
        self.assertIn("ProfileMoneyWorkspace(statements, imports, reports, payCycle)", profile)
        self.assertIn("ProfileSettingsEntry(settings, security, backup, appearance)", profile)
        for action in ("security", "backup", "appearance", "onSettings"):
            self.assertIn(", " + action + ")", workspace)
        self.assertIn('Text("Preferences"', workspace)
        self.assertNotIn("ProfileShortcutRow(personal, payCycle)", profile)
        for label in ("Statements", "Import statements", "Reports", "Pay cycle"):
            self.assertIn('"' + label + '"', workspace)
        self.assertIn('Text("Settings"', workspace)
        self.assertNotIn("ModalNavigationDrawer(", scaffold)
        self.assertNotIn("BrownHomeDrawerContent(", navigation)
        self.assertIn('navController.navigate("profile")', app)

    def test_plan_spendable_above_week_and_compact_month(self):
        plan = source(SCREENS / "ApprovedCoffeePlanOverview.kt")
        self.assertLess(plan.index("ApprovedPlanMoneyCard(data, onDetails)"),
                        plan.index("ApprovedPlanWeek(days, selected)"))
        self.assertIn("billsOnPlanDate(data.bills, date)", plan)
        self.assertIn("day.hasBill", plan)
        app = source(SCREENS.parent / "PesaTrackApp.kt")
        header = app.split("composable(MainTab.PLAN.route)", 1)[1].split("PlanScreen(", 1)[0]
        self.assertIn("headerAction =", header)
        self.assertIn("MMMM yyyy", header)
        self.assertIn('navController.navigate("reports")', header)
        self.assertIn('navController.navigate("bills?create=true")', app)

    def test_home_no_swipe_hero_and_balance_notices_cover_all_accounts(self):
        home = source(SCREENS / "BrownHomeComponents.kt")
        hero = home.split("private data class BrownShortcut(")[0]
        self.assertIn('SageBalanceCard(stringResource(R.string.home_safe_title)', hero)
        card = source(SCREENS / "SageBalanceCard.kt")
        self.assertIn('if (hidden) "••••••" else amount', card)
        # v2 hero: one solid card, no decorative photography behind the figure.
        self.assertNotIn("painterResource(", card)
        self.assertIn("fun heroColors(dark: Boolean)", card)
        self.assertNotIn("HorizontalPager(", card)
        self.assertNotIn("HorizontalPager(", hero)
        self.assertNotIn("pager.currentPage", hero)
        self.assertNotIn('"YOUR ACCOUNTS"', hero)
        notices = source(SCREENS / "BalanceAccountNotice.kt")
        self.assertIn("balances.filter", notices)
        self.assertNotIn("balances.firstOrNull", notices)
        self.assertIn("visible.forEach", notices)

    def test_income_outgoing_transfer_visuals_share_one_palette(self):
        tokens = source(THEME / "PremiumVisualTokens.kt")
        palette = source(SCREENS / "MoneyMovementColors.kt")
        home = source(SCREENS / "BrownHomeComponents.kt")
        ledger = source(SCREENS / "BrownActivityLedger.kt")
        accounts = source(SCREENS / "ApprovedAccountsSurface.kt")
        for key in ("moneyIn", "moneyOut", "transfer"):
            self.assertIn("val " + key, tokens)
            self.assertIn("PremiumVisualTokens." + key, palette)
        self.assertIn("moneyMovementColor(", home)
        self.assertIn("themeMoneyMovementColor(direction, refund)", ledger)
        self.assertIn("PremiumVisualTokens.transfer", accounts)

    def test_core_text_colours_reach_wcag_aa_contrast(self):
        palette = source(THEME / "PremiumVisualTokens.kt")
        values = dict(re.findall(r"val (\w+) = Color\(0xFF([0-9A-F]{6})\)", palette))
        palettes = source(THEME / "AppColorThemes.kt")
        blocks = re.findall(r'([A-Z]+)\("[^"]+", "[^"]+", LightColorPalette\((.*?)\n    \)(?:, plainCanvas = true)?\)', palettes, re.S)
        self.assertEqual({name for name, _ in blocks}, {"WAVE", "EMERALD", "LIME", "SAGE", "COFFEE", "ROSE", "OCEAN", "PLUM"})
        for name, block in blocks:
            colors = re.findall(r"Color\(0xFF([0-9A-F]{6})\)", block)
            self.assertEqual(len(colors), 9)
            primary, mid, deep, highlight, glow, canvas, soft, border, accent = colors
            for foreground, background in (
                (primary, values["card"]), (values["card"], primary),
                (values["ink"], canvas), (values["muted"], canvas),
                (values["leafReadable"], canvas), (deep, soft),
                (primary, highlight), (primary, glow), (values["ink"], soft),
                (values["muted"], soft), (values["moneyOut"], canvas),
                (values["transfer"], canvas)
            ):
                with self.subTest(theme=name, foreground=foreground, background=background):
                    self.assertGreaterEqual(contrast_ratio(foreground, background), 4.5)
            self.assertLess(contrast_ratio(accent, values["card"]), 4.5)
        for foreground in ("darkText", "darkCoffee", "darkMuted", "darkMoneyIn"):
            self.assertGreaterEqual(contrast_ratio(values[foreground], values["darkCanvas"]), 4.5)
            self.assertGreaterEqual(contrast_ratio(values[foreground], values["darkCard"]), 4.5)
        # v2: dark primary is lime, so text on it must be the near-black canvas.
        self.assertGreaterEqual(contrast_ratio(values["darkCanvas"], values["darkCoffee"]), 4.5)

    def test_v2_font_is_bundled_and_wave_is_the_default_palette(self):
        fonts = ROOT / "app/src/main/res/font"
        for weight in ("regular", "medium", "semibold", "bold", "extrabold"):
            with self.subTest(weight=weight):
                self.assertTrue((fonts / f"plus_jakarta_sans_{weight}.ttf").exists())
        self.assertIn("R.font.plus_jakarta_sans_regular", source(THEME / "Type.kt"))
        self.assertIn("?: WAVE", source(THEME / "AppColorThemes.kt"))

    def test_wave_header_text_and_bars_stay_readable(self):
        tokens = source(THEME / "PesaDesignTokens.kt")
        values = dict(re.findall(r"val (wave\w+) = [\w.]*Color\(0xFF([0-9A-F]{6})\)", tokens))
        for header in ("waveHeader", "waveHeaderDark", "waveTrack"):
            for text in ("waveOnHeader", "waveOnHeaderMuted"):
                with self.subTest(header=header, text=text):
                    self.assertGreaterEqual(contrast_ratio(values[text], values[header]), 4.5)
        for bar in ("waveHeaderBar", "waveHeaderBarNow"):
            self.assertGreaterEqual(contrast_ratio(values[bar], values["waveHeader"]), 3)

    def test_dark_mode_is_detected_by_token_not_by_an_old_hex_value(self):
        home = source(SCREENS / "BrownHomeComponents.kt")
        self.assertNotIn("0xFF080706", home)
        self.assertNotIn("0xFFD5C8C0", home)


    def test_five_tabs_keep_every_destination_reachable(self):
        nav = source(SCREENS / "BrownHomeNavigation.kt")
        shell = source(COMPONENTS / "AppScaffold.kt")
        strings = source(ROOT / "app/src/main/res/values/strings.xml")
        bar = nav[nav.index("internal fun BrownHomeBottomBar("):nav.index("private fun BrownNavTab(")]
        for tab in ("HOME", "ACTIVITY", "PLAN", "ACCOUNTS", "MORE"):
            with self.subTest(tab=tab):
                self.assertIn(f"BrownNavTab(MainTab.{tab}", bar)
        self.assertIn("onProfile = onProfileClick", shell)
        # Add left the tab bar, so Home's first action must open the full sheet with its imports.
        self.assertIn("LocalAppAddDestination provides { toolsOpen = true }", shell)
        self.assertIn("onAdd = LocalAppAddDestination.current", source(SCREENS / "HomeScreen.kt"))
        for key in ("nav_home", "nav_activity", "nav_plan", "nav_accounts", "nav_profile"):
            with self.subTest(key=key):
                self.assertIn(f'name="{key}"', strings)
        self.assertIn("PesaDesignTokens.minimumTouchTarget", nav[nav.index("private fun BrownNavTab("):])

    def test_v2_hero_text_stays_readable_on_its_card(self):
        tokens = source(THEME / "PremiumVisualTokens.kt")
        values = dict(re.findall(r"val (\w+) = Color\(0xFF([0-9A-F]{6})\)", tokens))
        # Dark: near-black on lime. Light: lime and white on near-black (Lime & Night palette).
        self.assertGreaterEqual(contrast_ratio(values["darkCanvas"], "D4F55B"), 4.5)
        self.assertGreaterEqual(contrast_ratio("D4F55B", "0C0F0E"), 4.5)
        self.assertGreaterEqual(contrast_ratio(values["card"], "0C0F0E"), 4.5)


    def test_v2_charts_are_drawn_from_real_data_and_tokens(self):
        charts = source(SCREENS / "V2Charts.kt")
        home = source(SCREENS / "HomeScreen.kt")
        insights = source(SCREENS / "ReportsInsightsScreen.kt")
        strings = source(ROOT / "app/src/main/res/values/strings.xml")
        self.assertNotIn("Color(0x", charts)
        # Daily spending follows the canonical spending rule (Home strip, 22 December 2026).
        self.assertIn("readHomeDays(", home)
        self.assertIn("PeriodSpending.from(", source(SCREENS / "HomeDays.kt"))
        self.assertIn("SpendingRingCard(current.spending", insights)
        for key in ("home_day_spent", "rpt_ring_title", "rpt_ring_other"):
            with self.subTest(key=key):
                self.assertIn(f'name="{key}"', strings)

    def test_v2_plan_and_wallet_cards_use_tokens_and_keep_every_action(self):
        plan = source(SCREENS / "ApprovedCoffeePlanOverview.kt")
        accounts = source(SCREENS / "ApprovedAccountsSurface.kt")
        rings = source(SCREENS / "V2Rings.kt")
        self.assertNotIn("Color(0x", rings)
        self.assertNotIn("ivory_savings", plan)
        # Budget, goals and payday must stay reachable after the ring redesign.
        for call in (
            "onBudget, Modifier.weight(1f)",
            "onGoals, Modifier.weight(1f)",
            "R.string.phase3_bills to onBills",
            "R.string.phase3_payday to onPayday",
            "FilterChip(selected = label == R.string.phase3_budget, onClick = action",
            "TextButton(onClick = onSalary) { Text(stringResource(R.string.phase3_salary_settings)) }",
        ):
            with self.subTest(call=call):
                self.assertIn(call, plan)
        self.assertIn("ringOverLimit(percent)", plan)
        self.assertIn("categoryIconVisual(bill.label)", plan)
        self.assertNotIn("RoundedCornerShape(22.dp)", accounts)
        self.assertIn("private fun AccountCard(", accounts)

    def test_v2_lock_keypad_keeps_pin_behaviour_and_touch_targets(self):
        keypad = source(SCREENS / "AppLockKeypadSurface.kt")
        self.assertIn("PesaDesignTokens.lockKeypadKeySize", keypad)
        self.assertIn('onClickLabel = "Enter $digit"', keypad)
        self.assertIn("lockPinProgressDescription(enteredDigits)", keypad)
        self.assertIn("CircleShape", keypad[keypad.index("private fun RowScope.LockDigitKey("):])
        self.assertIn('"Unlock with fingerprint"', keypad)

    def test_v2_polish_removes_old_artwork(self):
        switch = source(THEME / "PesaSwitch.kt")
        self.assertIn("uncheckedThumbColor", switch)
        for name in ("ReportCategoryDetail", "ProfileCoverHeader", "WellnessPage"):
            text = source(SCREENS / (name + ".kt"))
            self.assertNotIn("ivory_skyline", text)
            self.assertNotIn("profile_default_nairobi_cover", text)
        home = source(SCREENS / "BrownHomeComponents.kt")
        self.assertIn("categories.labelFor(row.category)", home)
        charts = source(SCREENS / "V2Charts.kt")
        self.assertIn("fun ringColors(", charts)

    def test_v2_home_cards_goals_and_salary_use_tokens_and_rings(self):
        home = source(SCREENS / "BrownHomeComponents.kt")
        self.assertIn("RoundedCornerShape(PesaDesignTokens.iconRadius)", home[home.index("fun BrownHomeShortcuts("):])
        goals = source(SCREENS / "SelectedGoalsDesign.kt")
        self.assertIn("ProgressRing(", goals)
        self.assertNotIn("LinearProgressIndicator(", goals)
        vib = source(SCREENS / "PayCycleActivityScreen.kt")
        self.assertNotIn("PlanVibrant.violet, PremiumVisualTokens.coffee", vib)
        cycle = source(SCREENS / "PlanVibrantComponents.kt")
        self.assertIn(".background(PremiumVisualTokens.forestDeep)", cycle)

    def test_v2_home_follows_approved_layout_with_existing_figures(self):
        screen = source(SCREENS / "HomeScreen.kt")
        for key in ("brown-money-hero", "home-actions", "home-upcoming"):
            self.assertIn(key, screen)
        # Home and Plan share one money-left figure (owner decision, 22 December 2026).
        plan = source(SCREENS / "PlanScreen.kt")
        for text in (screen, plan):
            self.assertIn("MoneyLeftPolicy.calculate(", text)
            self.assertNotIn("PlanSpendableBalancePolicy.calculate(", text)
        for field in ("availableToLiveMinor", "safeTodayMinor", "estimatedDaysRemaining"):
            self.assertNotIn("cycleSnapshot." + field, screen)
        # The set-aside part of the rule needs a way in.
        self.assertIn("showProtectionDialog = true", screen)
        # Everything that used to sit on Home is still reachable below the new top section.
        for key in ("brown-accounts", "brown-recent", "home-debts", "brown-monthly-snapshot", "money-wellness"):
            self.assertIn(key, screen)
        v2 = source(SCREENS / "HomeV2.kt")
        wave = source(SCREENS / "HomeWave.kt")
        self.assertIn("fun HomeMoneyHero(", wave)
        self.assertIn("fun HomeSpending(", wave)
        self.assertNotIn("Color(0x", wave)
        self.assertIn("fun HomeQuickActions(", v2)
        self.assertIn("fun HomeUpcoming(", v2)

    def test_emerald_wallets_use_separate_cards_that_keep_every_action(self):
        accounts = source(SCREENS / "ApprovedAccountsSurface.kt")
        for needle in ("fun WalletCard(", "lines.forEachIndexed", "line.accountId?.let", "savings.forEachIndexed",
                       "onBalanceClick", "R.string.emerald_accounts_protected", "onAccountClick?.invoke(it)"):
            self.assertIn(needle, accounts)
        # Unknown balances stay unknown: no guessed amount is drawn on a card.
        unknown_label = "stringResource(R.string.phase3_balance_unknown)"
        self.assertIn(f"evidence == WalletEvidence.UNKNOWN -> {unknown_label}", accounts)
        self.assertIn(f"line.balanceMinor?.let(::formatKesAmount) ?: {unknown_label}", accounts)

    def test_v2_statement_import_preserves_review_and_protected_workspace(self):
        workspace = source(SCREENS / "StatementImportWorkspace.kt")
        screen = source(SCREENS / "StatementImportScreens.kt")
        for needle in ("rememberCaptureAwareDialogPolicy()", "securePolicy = securePolicy",
                       "if (!busy) onDismiss()", "enabled = !busy",
                       "PesaDesignTokens.iconRadius", "StatementImportEvidenceRow"):
            self.assertIn(needle, workspace)
        for needle in ("statementPdfApproved", "SecureFlagPolicy.SecureOn",
                       "StatementImportDates.requireReviewed", "StatementBankArchiveStore(c).save",
                       "StatementActivityStore(c).save", "store.importRows",
                       "StatementImportSectionHeading", "StatementImportEvidenceRow",
                       "record.balanceMinor", "row.runningBalanceMinor", "!p.duplicate"):
            self.assertIn(needle, screen)
        self.assertNotIn("RoundedCornerShape(12.dp)", workspace)

    def test_secondary_v2_keeps_existing_actions_and_form_guards(self):
        salary = source(SCREENS / "SalaryScreen.kt")
        payroll = source(SCREENS / "PayrollJournalSheet.kt")
        goal = source(SCREENS / "SavingGoalEditor.kt")
        pay = source(SCREENS / "PaycheckDashboard.kt")
        profile = source(SCREENS / "ProfileWorkspaceAndSettings.kt")
        self.assertIn('label != "Add salary" || hasSource', salary)
        self.assertIn("repository.recordManualSalary(minor, date, active)", salary)
        self.assertIn("SalaryDatePickerPolicy.toReceiptMillis", source(SCREENS / "SalaryUiComponents.kt"))
        self.assertIn("payroll-reviewed", payroll)
        self.assertIn("payroll-save", payroll)
        self.assertIn("paycheck-import", pay)
        self.assertIn("paycheck-manual", pay)
        self.assertNotIn("Brush.horizontalGradient", pay)
        self.assertIn("imePadding()", goal)
        self.assertIn("save(remove)", goal)
        self.assertIn("onDestination(item.route)", profile)
        self.assertIn("SecondaryTile(icon)", profile)
        self.assertIn("SecondaryHeading(headline, illustration)", source(SCREENS / "ProfilePremiumComponents.kt"))
        self.assertNotIn("Color(0x", source(SCREENS / "SecondaryV2.kt"))


if __name__ == "__main__":
    unittest.main()
