# Bank-to-M-PESA SMS evidence baseline

Issue #856; checked against main at 63f5dfd34c552500ba88d382e675edde6c80f7f3.
The examples below are fixture identifiers, not fresh message templates or current
provider commitments. Account or sender names do not establish ownership.

| Institution | Existing archive evidence | What this does not prove |
| --- | --- | --- |
| Equity | REAL_SANITIZED beneficiary credits in fixtures-v3: short form keeps a full recipient phone/name plus separate bank and M-PESA refs; long form lacks phone. Both currently interpret as PAYMENT, not an owned transfer. | A rail ref does not prove the wallet is owned or identify the debit account. The no-phone form cannot resolve recipient ownership by name alone. |
| KCB Bank | PUBLIC_TEMPLATE_SCHEMA v4 send-to-M-PESA has source digits in the body, completed wording, amount, a M-PESA ref and an explicit fee. Interpretation creates a candidate, not confirmed owner evidence: no recipient number or name. | Source digits are not a resolved account ID. No authoritative destination identifier or verified paired receipt. KCB M-PESA loans/savings are separate products (v2 declined-repayment evidence is not a bank-to-wallet transfer). |
| Co-op | Public-sample compact account credit in v7 and documented debit/credit alerts. | Balance/account alerts do not identify a completed outbound M-PESA payment and its wallet endpoint/ref. |
| I&M | Public-template paid-to wording in v4. | A payer/beneficiary label or account identifier in a general payment does not prove an M-PESA rail or owned wallet. |
| DTB | Public Till Moja merchant receipt and payer payment variants in v5. | Merchant collection/settlement is not a personal bank-to-M-PESA withdrawal; no verified outbound personal route. |
| Absa | No approved outbound bank-to-M-PESA golden message found in the Message Pack corpus reviewed. | Sender aliases or a product guide are not parser examples. |
| NCBA | Existing local interpretation corpus distinguishes the NCBA M-Shwari savings product. | Product movement is not proof of an ordinary NCBA bank-to-M-PESA withdrawal; no approved outbound golden route found. |

## Verified boundaries

- The existing generic extraction preserves the Equity beneficiary phone and
  confirmation routing remains PAYMENT. A known full phone can match a
  confirmed wallet; a different full phone is external, a masked/missing phone
  or unconfirmed wallet is insufficient, and refs are not phone identifiers.
- The KCB candidate preserves the explicit fee once in the candidate fact. Its
  missing beneficiary identity remains uncertain at the recipient gate.
- Existing policies do not auto-link equal amounts with distinct or absent
  refs. The test supplies an explicitly corroborated shared wallet ref and
  verifies both arrival orders, confirmed endpoints, and protected-movement
  exclusion at the normalized policy layer. This is not a ledger replay claim.

## Separate emulator observation

A synthetic correlation experiment ran on a disposable Android API 35 emulator
using debug preview source ebe6da1627cd3ae3232ad8992381bf29cf7b1e30
(the #855 candidate, not a signed release). A KCB public-anchor-shaped debit
and a fabricated wallet receipt used one exact wallet-side reference and the
same KES 587.39 principal; the former included an explicit KES 12.00 fee.
In a scoped read-only local check after reopening, the wallet receipt was one
uncategorized RECEIVED row with raw direction INCOME, and the KCB candidate
was a separate unlinked PENDING_REVIEW event with the same principal and fee.
That is a correlation gap on this test pair; it does not establish reported
income, show duplicate principal posting, or verify current provider formats.
The fabricated receipt is not an approved parser fixture.

## Follow-up requiring a separate evidence decision

The ingestion coordinator currently passes semantic reference values as
untyped strings into mirror matching; the owned-mirror reconciler uses enabled
account IDs. These source-level facts are not a device failure reproduction.
A future promotion design must preserve rail provenance, require confirmed
endpoints, and demonstrate safe one-principal/one-fee replay on independent
redacted debit/receipt evidence. No production parser, promotion, posting,
permissions, schema, signing or device data changed for this baseline.
