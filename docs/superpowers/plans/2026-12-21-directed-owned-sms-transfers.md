# Direct, explicitly confirmed bank-to-wallet SMS route (#858)

Owner decision: 21 December 2026. Chat owner: CHAT-OWNED-SMS-TRANSFERS.
Base: 63f5dfd34c552500ba88d382e675edde6c80f7f3.

1. Establish the fail-first fixture baseline using the archived redacted Equity
   full-beneficiary and missing-beneficiary-phone cases. I&M's archived paid-to
   form identifies a payment, not a complete owned-bank route. Do not add or
   infer message grammar.
2. Accept only a completed, unambiguous outgoing bank-to-wallet candidate with
   existing parser evidence for its full directed phone and independently
   identified bank and wallet refs. Require independently user-confirmed
   existing entity/account links, active consent, and unique source and
   destination matches; name is only a contradiction guard.
3. Keep the proven new candidate on the existing atomic transfer/fee path.
   Keep a verified replay unchanged; preserve conflicts such as mismatched amount or account in existing transfer review without making a second ledger entry. Respect matching rules; do not
   introduce a historical repair or paired-notice reconciliation. Pending,
   merchant, lender, reversal/refund, masked and unconfirmed candidates are
   unchanged. Neither recipient name, provider, amount, nor time is proof.
4. Verify isolated JVM policy+SQLite integration fixtures for first import,
   replay, previously classified old records, phone/owner mismatch and
   unchanged I&M. Run local security, UI/source contracts and Android build.
   Exact-head CI and owner device acceptance are separately required.
