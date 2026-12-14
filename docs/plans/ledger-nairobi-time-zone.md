# Plan: fix ledger dates to Nairobi time

Status: **proposed, not started.** Owner decision on 13 December 2026: leave the behaviour as it is for now and plan it separately, because it changes stored numbers.

## Problem

Statement screens use `Africa/Nairobi`. The ledger does not: `PlanningPeriodResolver` defaults to `TimeZone.getDefault()`. The stored `planning_month`, the M-Pesa SMS times (for example `on 12/3/26 at 11:58 PM`) and about 35 other call sites follow the phone's time zone.

On a phone set to another zone, or after travel, a transaction near midnight can land in a different month on Activity, Plan and Reports than on Statements. The `planning_month` already written to the database keeps whichever zone was active when it was saved.

## Why it is not a one-line change

- Changing the resolver changes the month of some **existing** rows. Rows written under another zone need a deterministic re-derivation, which is a migration plus a backup-contract note.
- SMS text times have no zone. Kenyan providers write East Africa Time, so parsing them as Nairobi time is correct, but it differs from today's behaviour.
- Budgets, pay cycles and salary-cycle windows read `planning_month`, so their totals can move.

## Proposed steps

1. Add `LedgerClock.zone = Africa/Nairobi` in `domain`. Make it the default in `PlanningPeriodResolver` and the SMS date parsers. Add tests at 23:30 and 00:30 EAT from a phone set to UTC and to UTC+4.
2. Re-derive `planning_month` from `occurred_at_epoch_ms` in a migration, and count the rows whose month changes. Show that count in the release notes. Never change user-overridden cycle assignments.
3. Update backup/restore compatibility (`BackupSchemaCompatibility`) for the new schema version.
4. On the Redmi, compare Activity, Plan and Reports month totals before and after, with the phone set to EAT, where they should be identical.

## Acceptance

- Same month on Activity, Plan, Reports and Statements for the same transaction, whatever the phone's zone.
- No change at all for a phone that has always been on EAT.
