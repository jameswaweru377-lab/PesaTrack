# PesaTrack development handover

Updated 15 December 2026, Nairobi. [Tracker and merge evidence](https://github.com/jameswaweru377-lab/PesaTrack/issues/772).
Start by reading AGENTS.md and AGENT_WORKING_METHOD.md. Check the tracker for the last verified release, open branches and remaining acceptance work. Add a dated row here and a progress comment on #772 after every phase. Record the base and merge SHA, test command, counts, signed version, device evidence, decisions and next safe task. Keep all examples synthetic.

| Phase | Scope | Status and next action |
| --- | --- | --- |
| 1 | Financial accuracy and reconciliation | Merged #773, 51fe37a from 5fb222f, signed 0.1.2634. Android CI 1,916 passed and one skipped. Device acceptance pending. |
| 2 | Capture and duplicates | Implemented against 51fe37a. See #772 for publication and outstanding device evidence. Verify Redmi catch-up and cross-provider fixtures before closing #731 or #757. |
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

## Phase 2 · 15 December 2026

* First scans use two days. Subsequent scans resume from the previous success with five minutes of overlap even without a disconnect callback, bounded by 14 days. An explicit uncovered disconnect still has its own recovery window. Clock rollback no longer blocks scheduling. Only time bounds are saved for older unchecked history. The Financial notifications warning directs users to Import history.
* A partial approved body query fails before any checkpoint in that batch. Cancellation and sender-approval changes are checked again at completion. Notification suppression starts only when processing returns normally. Failed deliveries can retry. No background permission expansion, new ledger identity, date parsing change, or automatic statement posting.
* Run Android CI including CaptureContinuityTest, CaptureCoverageStoreTest, CaptureLedgerReplayTest, ListenerHealthPolicyTest, StatementHistoryReportTest and StatementCrossSourceEventPolicyTest. The ledger test uses synthetic parsed messages. #769 separately exercises the interpreter. Keep #770 separate. Identical receipts without distinct facts or timestamps remain ambiguous. Do not invent a second payment.
* Redmi acceptance pending. Use an isolated test profile. Stop the listener, reopen after a prolonged gap, verify the warning past the cap, run a covering import twice and compare counts. Cancel halfway and resume. Check revoked access, an in-place update and matching SMS and notification references. Keep #731 and #757 open until their remaining evidence is reviewed.
* Next phase 3. Preview merchant rules and test undo against explicit classifications, transfers, investment buys and unresolved receipts before permitting bulk edits.

## Phone feedback fixes · 15 December 2026

Issue #777 addresses the light and dark screenshots after Phase 2. One Reports shortcut, monthly guidance and current-month wellness have distinct actions. The archive count opens with balance management. Appearance is under Profile. Test archive cancellation and restoration, review and wellness destinations, weekly and monthly bill creation, optional savings targets and salary account changes. Test keyboard visibility at 360 dp and large font in both themes. Preserve #722 as a separate branch and review overlap before integrating. The supplied screenshots do not confirm SMS recovery, PDF checks or the new layout. Phase 3 remains pending.
