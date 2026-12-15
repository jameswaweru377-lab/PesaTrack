# PesaTrack development handover

Updated 15 December 2026, Nairobi. [Tracker and merge evidence](https://github.com/jameswaweru377-lab/PesaTrack/issues/772).
Start by reading AGENTS.md and AGENT_WORKING_METHOD.md. Check the tracker for the last verified release, open branches and remaining acceptance work. Add a dated row here and a progress comment on #772 after every phase. Record the base and merge SHA, test command, counts, signed version, device evidence, decisions and next safe task. Keep all examples synthetic.

| Phase | Scope | Status and next action |
| --- | --- | --- |
| 1 | Financial accuracy and reconciliation | Implemented in this change against 5fb222f. See #772 for CI, merge and release. Device acceptance pending. |
| 2 | Capture and duplicates | Pending. Verify #731 against ListenerHealthPolicy, prolonged offline capture and catch-up on a Redmi. Check #769 and #757 for identical same-minute purchases without codes, multiple sources, conflicting codes and replay. Coordinate #770 before changing date handling. |
| 3 | Merchant learning | Pending. Preview matching rows, preserve explicit corrections, support undo and test uncertain payees. |
| 4 | Privacy and recovery | Pending. Restore encrypted test backups on a spare device, compare counts, links and totals, then test interruption and upgrade. |
| 5 | Performance and extraction | Pending. Measure cold start, report read time, lock contention and memory on 10,000 synthetic records before extracting more store logic. |
| 6 | Analytics | Pending. Reuse the reconciliation definitions for fee analysis, recurring payments and comparable trends. Review #697 for overlapping work. |
| 7 | Device acceptance | Pending. Validate signed in-place upgrade, dark and light themes, large text, offline use, accessibility, PDF output and screenshot acceptance. |

## Phase 1 decisions

* The canonical Activity summary separates confirmed investment buys before refund subtraction. A name or category alone cannot classify a purchase. Payments still include the entire cash leg. Explicit lent principal is excluded from expenses. Only eligible linked refunds reduce expenses, with zero as the floor. Refunds of investments remain cash receipts outside the expense calculation.
* Expenses plus recorded fees use RecordedOutflowPolicy. The fee line includes any separately journalled debt fees. Transfer principal never adds to expenses. The transfers field includes recorded transfer movements and does not by itself prove ownership. Keep raw postings, original classifications and user corrections intact.
* Income uses IncomeRecognitionProjection. Unclassified receipts are shown separately. Never add the full unresolved amount to confirmed income. Net cash flow uses recorded cash receipts plus refunds less payments and fees. Refunds and payments can include amounts outside expenses. Day views do not allocate separately journalled debt fees.
* Reports and the PDF use the same reconciliation rows. Category totals can differ when a category is floored at zero after a cross-period refund. Show the difference. Trend buckets are individually netted and should not be summed to reconstruct a longer period.
* Report reads skip ledger maintenance, reuse matching windows and share the canonical store monitor. Active comparisons match local calendar position and clock. A missing counterpart day suppresses comparison. Closed periods remain whole. Month trends retain six months of context.
* No schema migration, balance invention, history rewrite, change to transfer ownership rules, or automatic inclusion of statements. HistoricalTransferReconciliationTest replays two invented bank payments twice after wallet confirmation. Only the automatic row may gain a transfer destination. Verify provider-specific import and upgrade paths before closing #710. Review #601 and the existing reconciliation branches first.

## Reproduction and acceptance

Run the normal Android CI build. Focus on PeriodReconciliationTest, BudgetSpendingProjectionTest, ActivityDesign3MoneyTest, ReportPeriodPolicyTest, ImportedOwnedPaymentPolicyTest, LegacyPendingTransferReplayPolicyTest and ReportPdfContentTest. The SQLite integration fixture uses invented rows with a purchase, a refund, an investment, a transfer and held entries. Expect 3,500 minor units of expenses, 100 fees, 3,600 including fees and -23,600 cash net. Reopening Reports must not change the source rows.

On an isolated test phone, compare the same date range on Home, Activity, Reports and PDF. Open Reconcile totals. Check the difference between cash and expense figures, including refunds in a later month and transaction fees. Verify that an uncertain transfer stays in review, a confirmed own transfer counts once, and an explicit correction survives replay. Check that the original ledger and exported figures survive an in-place update. Do not clear the owner's phone. CI and an APK build alone do not prove these device checks.
