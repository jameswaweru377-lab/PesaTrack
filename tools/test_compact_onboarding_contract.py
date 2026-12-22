"""Source-level regression checks for the approved PesaTrack first-run path."""

from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
SCREENS = ROOT / "app/src/main/java/com/kedevjimmy/pesatrack/ui/screens"
COMPONENTS = ROOT / "app/src/main/java/com/kedevjimmy/pesatrack/ui/components"


def contents(name):
    return (SCREENS / name).read_text(encoding="utf-8")


class CompactOnboardingContract(unittest.TestCase):
    def test_quick_setup_links_existing_routes_after_required_setup(self):
        app = (SCREENS.parent / "PesaTrackApp.kt").read_text(encoding="utf-8")
        quick = contents("PhaseFourQuickSetup.kt")
        self.assertIn('finishSetup(); navController.navigate("quick-setup")', app)
        for route in ("salary", "pay-cycle", "budgets"):
            self.assertIn(f'navController.navigate("{route}")', app[app.index('composable("quick-setup")'):])
        self.assertNotIn("RequestPermission", quick)
        self.assertNotIn("setPin", quick)

    def test_historical_sms_and_live_listener_are_explained_separately(self):
        profile = contents("OnboardingLocalProfilePage.kt")
        self.assertIn("R.string.onboarding_messages_why", profile)
        self.assertIn("R.string.profile_setup_consent_scope", profile)
        self.assertIn("R.string.phase4_live_listener", profile)
        self.assertIn("saveProfile(requestSms = false)", profile)
    def test_v2_welcome_has_no_photo_and_current_logo(self):
        welcome = contents("PesaTrackWelcomePage.kt")
        logo = (COMPONENTS / "PesaComponents.kt").read_text(encoding="utf-8")
        self.assertNotIn("onboarding_cafe_clean", welcome)
        self.assertIn("OnboardingWaveFrame(", welcome)
        self.assertNotIn("onSkip", welcome)
        self.assertIn("ic_pesatrack_home_mark", logo)

    def test_local_profile_pin_and_consent_before_native_sms(self):
        profile = contents("OnboardingLocalProfilePage.kt")
        setup = contents("SmartOnboardingSetupScreen.kt")
        self.assertIn("R.string.profile_setup_full_name", profile)
        self.assertNotIn("R.string.profile_setup_mpesa_phone", profile)
        picker = contents("OnboardingDiscoveryPage.kt")
        self.assertIn('key in selected && row.reference.providerKey == "SAFARICOM_MPESA"', picker)
        self.assertIn("OnboardingTextField(stringResource(R.string.profile_setup_mpesa_phone)", picker)
        self.assertIn("R.string.profile_setup_confirm_pin", profile)
        self.assertIn("AppLockManager", profile)
        self.assertIn("SmsAccessConsentStore.setAccepted", profile)
        self.assertIn("SmartSetupStage.PROFILE", setup)
        self.assertIn("RequestPermission()", setup)
        self.assertNotIn("SmartSmsPermissionPage(", setup)

    def test_profile_setup_uses_theme_grouped_ui_and_an_explicit_agreement(self):
        profile = contents("OnboardingLocalProfilePage.kt")
        strings = (ROOT / "app/src/main/res/values/strings.xml").read_text(encoding="utf-8")
        frame = contents("OnboardingWave.kt")
        self.assertIn("background(MaterialTheme.colorScheme.background)", frame)
        self.assertIn("OnboardingWavePage(", profile)
        # Consent is saved in one place, and only the agree button asks for it.
        self.assertEqual(profile.count("SmsAccessConsentStore.setAccepted("), 1)
        self.assertEqual(profile.count("saveProfile(requestSms = true)"), 1)
        self.assertIn("allow = { saveProfile(requestSms = true) }", profile)
        self.assertIn("I agree, read my messages", strings)
        pin = contents("OnboardingPinPage.kt")
        self.assertIn("PinDots(pin.length)", pin)
        self.assertNotIn("Text(pin", pin)
        self.assertIn("verticalScroll(rememberScrollState())", frame)
        self.assertNotIn("RequestPermission(", profile)
        self.assertIn("profile_setup_consent_scope", strings)
        self.assertIn("only from recognised or approved financial senders", strings)

    def test_profile_validation_resolves_error_messages_in_composition(self):
        profile = contents("OnboardingLocalProfilePage.kt")
        self.assertNotIn("context.getString(", profile)
        self.assertIn("stringResource(errorMessageId)", profile)
        self.assertIn("else error = R.string.profile_setup_error_save", profile)


    def test_manual_profile_route_never_enters_sms_permission_or_replays_history(self):
        profile = contents("OnboardingLocalProfilePage.kt")
        setup = contents("SmartOnboardingSetupScreen.kt")
        self.assertIn("profile_setup_continue_without_sms", profile)
        self.assertIn("SmsAccessConsentStore.setAccepted(context, requestSms)", profile)
        self.assertIn("saveProfile(requestSms = false)", profile)
        self.assertIn("saveProfile(requestSms = true)", profile)
        manual = setup.split("if (!requestSms) {", 1)[1].split("} else {", 1)[0]
        self.assertIn("disclosureAccepted = false", manual)
        self.assertIn("smsGranted = false", manual)
        self.assertIn("accessStarted = false", manual)
        self.assertIn("importMonths = 0", manual)
        self.assertIn("stage = SmartSetupStage.REVIEW", manual)
        self.assertNotIn("SmartSetupStage.SMS_PERMISSION", manual)
        self.assertNotIn("smsPermissionLauncher", manual)

    def test_all_history_with_light_ring_and_no_progress_card(self):
        setup = contents("SmartOnboardingSetupScreen.kt")
        scanning = contents("OnboardingDarkScanPage.kt")
        self.assertIn("ALL_HISTORY_SELECTION", setup)
        self.assertIn("sinceEpochMs = startEpochMs", setup)
        self.assertIn("CircularProgressIndicator", scanning)
        self.assertIn("Receipt", scanning)
        self.assertIn("OnboardingWavePage(", scanning)
        self.assertNotIn("OnboardingProgressPanel", scanning)

    def test_borderless_search_and_explicit_selection_to_home(self):
        picker = contents("OnboardingDiscoveryPage.kt")
        setup = contents("SmartOnboardingSetupScreen.kt")
        self.assertNotIn(".border(", picker)
        self.assertNotIn("OutlinedTextField(", picker)
        self.assertIn("selectedOwnedKeys", picker)
        self.assertIn("onDone()", setup)

    def test_no_legacy_import_completion_or_skip_screen_in_active_route(self):
        setup = contents("SmartOnboardingSetupScreen.kt")
        route = setup.split("fun SmartOnboardingSetupScreen(", 1)[1].split("private fun ImportChoicePage(", 1)[0]
        self.assertNotIn("SetupCompletePage(", route)
        self.assertNotIn("ImportChoicePage(", route)
        self.assertNotIn("SmartSmsPermissionPage(", route)
        self.assertNotIn("private fun ImportChoicePage(", setup)
        self.assertNotIn("private fun SetupCompletePage(", setup)

    def test_transaction_ranking_does_not_count_promotions_or_balance_only_events(self):
        presentation = contents("OnboardingInstitutionPresentationPolicy.kt")
        setup = contents("SmartOnboardingSetupScreen.kt")
        self.assertIn("fun isTransactionEvidence", presentation)
        self.assertIn("insertedTransactions > 0", presentation)
        self.assertIn("isTransactionEvidence(it)", setup)


if __name__ == "__main__":
    unittest.main()
