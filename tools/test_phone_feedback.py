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
        manager = source('BalanceAccountNotice')
        self.assertIn('archived.isNotEmpty()', manager)
        for mode in ['true', 'false']:
            self.assertIn('archive = '+mode, manager)

    def test_unique_preferences(self):
        hub = source('ProfileWorkspaceAndSettings').split('fun ProfileSettingsHub')[1]
        for page in ['appearance','security','backup']:
            self.assertNotIn('"'+page+'"', hub)
        self.assertNotIn('AppearancePage(',source('SettingsScreen'))
        self.assertIn('AppearanceSwitch("Dark mode"',source('ProfileAppearancePage'))

    def test_planning_forms(self):
        editor = source('SavingGoalEditor')
        for token in ['imePadding()', 'ImeAction.Next', 'ImeAction.Done', 'save(remove)', 'weeklyDueDay', 'totalTarget', 'hasTargetDate', 'verticalScroll']:
            self.assertIn(token, editor)
        self.assertIn('if (upcomingBills.size > 1)', source('BillsReferenceScreen'))
        self.assertIn('if (featured != null)',source('GoalReferenceScreen'))
        self.assertIn('listOf("Overview", "Source", "Add salary")', source('SalaryScreen'))
