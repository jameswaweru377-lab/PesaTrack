#!/usr/bin/env bash
set -euo pipefail
root_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
screens="$root_dir/app/src/main/java/com/kedevjimmy/pesatrack/ui/screens"
app="$root_dir/app/src/main/java/com/kedevjimmy/pesatrack/ui/PesaTrackApp.kt"

! rg -q 'Add goal by voice' "$screens/GoalReferenceScreen.kt"
! rg -q 'App preview' "$screens/ProfileAppearancePage.kt"
! rg -q 'Period in progress' "$screens/ReportsInsightsScreen.kt"
! rg -q 'Available money uses only balances PesaTrack can verify' "$screens/BalanceAccountNotice.kt"
rg -q 'showTopBar = false' "$app"
rg -q 'MoneyGroupingVisualTransformation' "$screens/SavingGoalEditor.kt"
rg -q 'MoneyGroupingVisualTransformation' "$screens/BudgetScreen.kt"
rg -q 'ModalBottomSheet' "$screens/BudgetScreen.kt"
rg -q 'Choose a budget category' "$screens/BudgetScreen.kt"
! rg -q 'if \(categoryExpanded \|\| budgets.isEmpty\(\)\)' "$screens/BudgetScreen.kt"
rg -q 'LightColorThemePicker' "$screens/ProfileAppearancePage.kt"
rg -q 'PaymentScene\(' "$screens/TransactionDetailScreen.kt"
# The match questions, given answers and unsure hints all stay reachable from the statement shelf.
rg -Fq 'TransferReconciliationStore(context).read(year)' "$screens/StatementIntelligenceDashboard.kt"
rg -Fq 'StatementMatchDecisionStore(context).read(year)' "$screens/StatementIntelligenceDashboard.kt"
rg -Fq 'go(StatementRoute.Twins)' "$screens/StatementPages.kt"
rg -Fq 'unmatchedRoutes' "$screens/StatementTwinsPage.kt"
rg -Fq 'accountMentions' "$screens/StatementTwinsPage.kt"
echo 'Batch 1 UI source contracts passed'
