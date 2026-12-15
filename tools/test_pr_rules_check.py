import unittest

from tools.pr_rules_check import check_body, check_files, check_lines

UI = "app/src/main/java/com/kedevjimmy/pesatrack/ui/screens/Example.kt"
DATA = "app/src/main/java/com/kedevjimmy/pesatrack/data/local/Example.kt"
GOOD_BODY = """Tracks #772
Chat owner: CHAT-EXAMPLE
Money impact: None
Security impact: None
CI evidence: run 1 on abc1234
Device acceptance: Not verified
"""


def rules(added):
    return [v.rule for v in check_lines(added)]


class LineRuleTest(unittest.TestCase):
    def test_flags_money_shortcuts(self):
        self.assertIn("money-raw-format", rules({UI: [(1, 'Text("KES " + amount)')]}))
        self.assertIn("money-divide-by-100", rules({UI: [(1, "val shillings = minor / 100.0")]}))
        self.assertIn("money-divide-by-100", rules({UI: [(1, "val whole = amountMinor / 100")]}))
        self.assertIn("money-floating-point", rules({UI: [(1, "val balanceKes: Double = 0.0")]}))
        self.assertIn("money-raw-input", rules({UI: [(1, "val v = text.toBigDecimal()")]}))

    def test_flags_raw_errors_and_device_time(self):
        self.assertIn("raw-error-message", rules({UI: [(1, 'error = e.message ?: "Failed"')]}))
        self.assertIn("device-time-zone", rules({DATA: [(1, "val zone = TimeZone.getDefault()")]}))

    def test_flags_new_permissions(self):
        manifest = "app/src/main/AndroidManifest.xml"
        self.assertIn("new-permission", rules({manifest: [(5, '<uses-permission android:name="android.permission.INTERNET" />')]}))

    def test_accepts_the_shared_helpers(self):
        clean = {UI: [
            (1, "Text(KesMoneyFormat.amount(minor))"),
            (2, 'error = UserFacingError.message(e, "Could not save.")'),
            (3, "val minor = KesMoneyInput.parse(text)"),
            (4, "Modifier.padding(100.dp)"),
            (5, "progress = { percent.coerceIn(0, 100) / 100f }"),
        ], DATA: [(1, "PlanningPeriodResolver.resolve(at, 0, LedgerClock.zone)")]}
        self.assertEqual([], rules(clean))

    def test_ignores_comments_and_honours_allow(self):
        self.assertEqual([], rules({UI: [(1, '// old code used "KES " + amount')]}))
        self.assertEqual([], rules({UI: [(1, 'val kes = amountMinor / 100 // rules-allow: money-divide-by-100 chart axis')]}))

    def test_rules_apply_only_to_their_paths(self):
        test_file = "app/src/test/java/com/kedevjimmy/pesatrack/ExampleTest.kt"
        self.assertEqual([], rules({test_file: [(1, 'assertEquals("x", e.message)')]}))
        self.assertEqual([], rules({UI: [(1, "val now = Calendar.getInstance()")]}))


class FileAndBodyRuleTest(unittest.TestCase):
    def test_app_code_needs_tests_and_current_state(self):
        found = [v.rule for v in check_files([UI], {}, GOOD_BODY)]
        self.assertIn("tests-required", found)
        self.assertIn("current-state", found)
        ok = check_files([UI, "app/src/test/java/X.kt", "CURRENT_STATE.md"], {}, GOOD_BODY)
        self.assertEqual([], ok)

    def test_no_test_reason_is_accepted(self):
        found = [v.rule for v in check_files([UI, "CURRENT_STATE.md"], {}, GOOD_BODY + "No-test reason: copy change only\n")]
        self.assertEqual([], found)

    def test_docs_only_changes_need_neither(self):
        self.assertEqual([], check_files(["README.md"], {}, GOOD_BODY))

    def test_schema_bump_needs_backup_compatibility(self):
        db = "app/src/main/java/com/kedevjimmy/pesatrack/data/local/PesaTrackDatabase.kt"
        added = {db: [(1, "        internal const val DATABASE_VERSION = 42")]}
        found = [v.rule for v in check_files([db, "app/src/test/X.kt", "CURRENT_STATE.md"], added, GOOD_BODY)]
        self.assertIn("schema-backup", found)

    def test_body_sections_are_required_and_not_blank(self):
        self.assertEqual([], check_body(GOOD_BODY))
        missing = check_body("Tracks #1\nChat owner: X\n")
        self.assertTrue(any("Money impact" in v.message for v in missing))
        blank = check_body(GOOD_BODY.replace("Money impact: None", "Money impact: <!-- fill -->"))
        self.assertTrue(any("is empty" in v.message for v in blank))
        no_issue = check_body(GOOD_BODY.replace("Tracks #772", "Tracks #"))
        self.assertTrue(any("tracking issue" in v.message for v in no_issue))


if __name__ == "__main__":
    unittest.main()
