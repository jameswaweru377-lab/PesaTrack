import unittest
from pathlib import Path

screens = Path(__file__).resolve().parents[1] / 'app/src/main/java/com/kedevjimmy/pesatrack/ui/screens'
def source(name):
    return (screens / (name + '.kt')).read_text()

class PhoneFeedback(unittest.TestCase):
    def test_home_actions_are_distinct(self):
        home = source('HomeScreen')
        self.assertIn('onGoalsClick, onReportsClick)', home)
        self.assertNotIn('trustedRows, onReportsClick', home)
        self.assertIn('showHomeHealthInfo = true', home)
        self.assertNotIn('VIEW REPORT', source('BrownHomeComponents'))
        wellness = source('ProfileEditorialHome').split('fun ProfileNairobiWellnessFeature')[1].split('@Composable')[0]
        for token in ['state.label', 'state.subtitle', 'state.isProvisional', 'onClick = onClick']:
            self.assertIn(token, wellness)

    def test_archive_and_restore_share_one_disclosure(self):
        self.assertNotIn('item(key = "archived-balance-accounts")',source('AccountsAndDebtsScreens'))
        self.assertIn('PutAwayDialog(it, putAway = leaving != null)', source('PutAwayPage'))
        self.assertIn('PutAwayDialog(', source('BalanceAccountNotice'))

    def test_unique_preferences(self):
        # One list: each setting has exactly one row on Profile.
        home = source('ProfileEditorialHome').split('fun ProfileHome(')[1].split('fun ProfileNairobiWellnessFeature')[0]
        for page in ['appearance','security','backup','notifications','access','privacy','support','about']:
            self.assertEqual(1, home.count('open("'+page+'")'), page)
        self.assertIn('ThemeMode.SYSTEM',source('ProfileAppearancePage'))

    def test_planning_forms(self):
        editor = source('SavingGoalEditor')
        for token in ['imePadding()', 'ImeAction.Next', 'ImeAction.Done', 'save(remove)', 'weeklyDueDay', 'totalTarget', 'hasTargetDate', 'verticalScroll']:
            self.assertIn(token, editor)
        self.assertIn('if (upcomingBills.size > 1)', source('BillsReferenceScreen'))
        self.assertIn('GoalJarsPage(', source('GoalReferenceScreen'))
        self.assertIn('if (tab == "Overview") PlanSubPage(', source('SalaryScreen'))
