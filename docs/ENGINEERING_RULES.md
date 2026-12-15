# PesaTrack engineering rules

**Mandatory for every change, by every person or AI agent, before any code is written.**
They come from the 13–15 December 2026 audit and phone checks. If a rule blocks you, stop and
ask the owner. Do not work around it. A PR that breaks a rule is not mergeable, even with CI green.

Rules marked **[CI]** are enforced automatically by `tools/pr_rules_check.py` (the *PR rules*
check). The rest are checked in review. Changing these rules requires the owner's explicit
approval in a PR that does nothing else.

---

## 1. Before you start

1. **One issue, one concern.** Every PR tracks one GitHub issue (`Tracks #N`) with acceptance
   criteria written *before* coding. One user-visible concern per PR; no drive-by refactors. **[CI]**
2. **Check overlap first.** Read open PRs and recent `main` commits touching the same paths. Never edit
   another agent's branch. Note the overlap in the PR.
3. **Owner decisions are the owner's.** Stop and ask before anything that changes:
   how money is counted, classified or labelled; what is shown as a total; stored data, migrations or
   history; permissions, network, telemetry; the lock, backup or signing; the approved visual design;
   or anything that deletes user data. Record the decision and date in the PR body.
4. **Acceptance debt limit.** If **3 or more** merged user-visible PRs are still awaiting phone
   acceptance, do not start a new feature. Ask the owner for a phone check first. Fixes for
   problems found in that check are allowed.

## 2. Money

1. **Minor units only.** Money is `Long` minor units with `CheckedMoney` arithmetic.
   Never `Double`, `Float` or `/ 100.0`. **[CI]**
2. **One display format.** Every amount a person sees goes through `domain.model.KesMoneyFormat`
   (`KES 1,500`, `KES 1,234.50`, `−KES 50`). No `"KES " +`, no `NumberFormat` or `String.format`
   for money. **[CI]**
3. **One input rule.** Every typed amount is read with `domain.model.KesMoneyInput`. No
   `toBigDecimal()` on user text. A malformed amount shows `KesMoneyInput.FORMAT_MESSAGE`, and a zero
   or negative amount gets its own message. **[CI]**
4. **One source of truth.** Totals come from the canonical projections: `ActivitySummary`,
   `PeriodSpending`, `IncomeRecognitionProjection`, `RecordedOutflowPolicy`,
   `BudgetSpendingProjection`. Never recompute a total in a screen.
5. **Figures shown together must reconcile.** If a card or strip shows several figures, a person must
   be able to add them up to the total shown, or a label must say why not. Write the identity in a test.
6. **Uncertain stays uncertain.** Unclassified money is shown separately and never counted as income
   or spending by guessing. Loans, transfers and refunds are never income or spending.
7. **Read paths never crash on bad data.** Screen and report calculations must not `require`, `check`
   or `!!` on stored values. Clamp, exclude and flag for review instead. Validation throws belong at
   write time.
8. **Never invent** balances, amounts, dates, identities or provider message formats. Parsers are built
   only from real, redacted samples supplied by the owner and stored as synthetic fixtures.

## 3. Dates

1. The ledger runs in Africa/Nairobi via `domain.rules.LedgerClock`. New `data/` and `domain/` code
   must not call `TimeZone.getDefault()`, `ZoneId.systemDefault()` or `Calendar.getInstance()` without
   a zone. Pass `LedgerClock.zone`. **[CI]**
2. Test the edges: 23:59 and 00:00 EAT, month end and year end, with the phone zone set to UTC.

## 4. Security and privacy

1. Errors shown on screen go through `domain.model.UserFacingError`. Never display `e.message`. **[CI]**
2. No new permission, network access, telemetry, analytics or cloud processing without the owner's
   written approval. The `INTERNET` permission stays removed. **[CI]** for manifest permissions.
3. No logging of amounts, balances, phone numbers, message bodies or names.
4. Biometrics go through `security.StrongBiometrics`. Do not weaken the lock, FLAG_SECURE, the
   recent-apps protection or PIN rules.
5. Secrets, keys and real personal data never enter the repository, tests or PR text.

## 5. Data and backups

1. **Schema changes:** raising `DATABASE_VERSION` requires a migration test, an entry in
   `BackupSchemaCompatibility.tablesAddedInSchema` (an empty list when only nullable columns are added)
   and an owner-approved note in the PR. **[CI]**
2. Never rewrite stored history or user corrections in bulk. Repairs are targeted, reversible where
   possible, tested on a copy, and owner-approved.
3. Backups made by any released version must still restore. Restore is tested when storage changes.

## 6. User interface

1. Use theme tokens. No one-off colours or corner radii (`tools/ui_consistency_guard.py`). **[CI]**
2. Check both light and dark themes, a 360 dp wide screen and the largest system font. Nothing is
   clipped; text stays at 12 sp or larger, except decorative labels.
3. Every interactive element has a 48 dp touch target and a content description. Announcements must
   not reveal secrets, such as PIN length.
4. New user-facing text goes in `res/values/strings.xml`, never written in code, so Swahili becomes
   possible. Existing hard-coded text is migrated when a screen is touched.
5. No database reads while composing. Load off the main thread.
6. Keep the approved five-tab navigation and the approved designs unless the owner approves a change.

## 7. Tests

1. Every behaviour change ships with tests, including at least one negative case. **[CI]**:
   a change under `app/src/main` must change or add a test, or the PR must give a `No-test reason:`.
2. Bug fixes start with a test that fails without the fix.
3. Money changes include a synthetic fixture with the expected numbers written out.
4. Never delete, skip or weaken an existing test to make CI pass. Change an expectation only when the
   behaviour change was approved, and say so in the PR.
5. Fixtures are invented. Never use the owner's real messages, names, numbers or balances.

## 8. Evidence and documentation

1. **PR body sections**, all required **[CI]**:
   `Tracks #`, `Chat owner:`, `Money impact:`, `Security impact:`, `CI evidence:`,
   `Device acceptance:`. Write "None" where something does not apply. Never leave a section blank.
2. Add a dated entry to `CURRENT_STATE.md` when app code changes. **[CI]** Keep docs matching the code.
3. Never claim something passed without evidence: give the run link and head SHA. Say exactly what
   was not tested.
4. **Device acceptance** lists, for the owner's phone check: the screens to open, the actions to take
   and the expected result for each.

## 9. Review and merge

1. CI and the *PR rules* check must pass on the exact head commit.
2. PRs that change money, dates, security, storage or backups get a written review comment from the
   auditing lead before merge. The review checks these rules and the reconciliation identity.
3. Only the owner authorises merges and releases. Merge one PR at a time, wait for `main` CI, and do not
   stack unverified releases.
4. After merge, keep the issue open until device acceptance is recorded on it.
