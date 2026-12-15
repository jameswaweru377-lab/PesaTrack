<!-- Read docs/ENGINEERING_RULES.md first. The "PR rules" check fails this PR if a section below is missing or blank. Write "None" where something does not apply. -->

## Task linkage and ownership

Tracks #<!-- issue number; never use Closes while device acceptance may be pending -->
Chat owner: CHAT-<!-- topic alias -->
Owner decision: <!-- date and what the owner approved, or None -->
Affected paths:
Base commit:
Head commit:

## Impact

Money impact: <!-- what totals, labels or classifications change, with the reconciliation identity; or None -->
Security impact: <!-- permissions, lock, backup, logging, network; or None -->
<!-- If app code changes without tests, add a line starting "No-test reason:" and explain. -->

## Evidence

CI evidence: <!-- workflow run link, result and exact head SHA -->
Device acceptance: <!-- screens to open, actions, expected result; then named device/date/commit, or Not verified -->
Remaining risk:

## Rules checklist (docs/ENGINEERING_RULES.md)

- [ ] One issue, one concern; checked open PRs and recent main for overlap (1)
- [ ] Money: minor units, KesMoneyFormat, KesMoneyInput, canonical totals, figures reconcile, read paths never throw (2)
- [ ] Dates use LedgerClock / Africa/Nairobi (3)
- [ ] Errors via UserFacingError; no new permission, network, telemetry or sensitive logging (4)
- [ ] Schema or backup changes covered by BackupSchemaCompatibility and a migration test (5)
- [ ] UI checked in light and dark, at 360 dp width and the largest font; new text in strings.xml (6)
- [ ] Tests added, including a negative case; no test weakened (7)
- [ ] CURRENT_STATE.md entry added; claims backed by run links (8)
- [ ] Invented fixtures only; no personal data or secrets
