<div align="center">
  <img src="docs/assets/pesatrack-mark.svg" alt="PesaTrack P logo" width="108" height="108">

  # PesaTrack

  **Your money, better days.**

  A privacy-first Android money companion built for everyday life in Kenya.

  [![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com/about/versions/nougat)
  ![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
  ![Local-first](https://img.shields.io/badge/Data-local--first-6D28D9)
  ![Status](https://img.shields.io/badge/Status-pre--release-F59E0B)

  [**Download a preview**](https://github.com/jameswaweru377-lab/PesaTrack/releases/tag/ci-apk) · [Features](#what-you-can-do) · [Privacy](#privacy-by-design) · [Development](#project-and-development)
</div>

---

PesaTrack helps you understand money coming in, going out, and moving between your accounts. It builds a personal ledger from supported financial-message evidence and your own entries, while keeping imported statement records available for separate verification and review—without making a cloud account the centre of your finances. For supported completed bank-to-wallet messages, a saved full recipient phone and confirmed account ownership can identify transfers between your accounts across institutions; a different recipient phone is treated as an outgoing payment. Names alone never prove an account belongs to you.

Activity **Money in** means confirmed external income, not every account credit.
An automatic receipt needs identified account/source evidence and an established
income purpose; an unknown deposit or first-observed self-transfer is not
assumed to be salary. Activity separately points out unresolved credits that
need review. Recorded cash movement and account balances remain distinct:
money may reach an account without becoming earned income, and a missing
salary SMS must not suppress a balance supported by other evidence.
Bank-statement-only receipts still do not post automatically while the N2
admission gate is on hold.

Saved statement archives are separate evidence: saving a bank PDF never automatically adds its rows to Activity. Only sources that pass their format-specific account, document, balance and totals checks enter verified Statements cash-flow reports; other admitted evidence remains separate and clearly labelled. Every import requires review and consent.

For a reconciled bank statement, source-only insights show gross money movement and monthly trends alongside its verification limits; outgoing movements are not assumed to be spending.

Bank PDF identification runs locally, asks for bank confirmation when a supported layout matches, and preserves read-only inspection for unfamiliar layouts.

**Accuracy comes first:** when a transaction, balance, or document cannot be verified confidently, PesaTrack asks for review or shows the limitation instead of inventing a number.

For imported bank-to-wallet payments, a saved name by itself never removes an expense: automatic own-account classification requires an explicitly confirmed source account and the full destination phone of an explicitly confirmed wallet. Existing SMS can be rechecked locally after an app update without replacing user-entered classifications. Uncertain entries may still need review.

When two statement PDFs contain matching amounts but only a generic narration (such as `TRANSFER`), PesaTrack preserves both records and holds the combined source-only subtotal for review. A narration label is not a verified duplicate receipt code.

Reconciliation relies on confirmed account identities and cash-movement evidence, not a fixed Equity/M-Pesa pairing. If a bank account's full identifier changes, older documents remain in its history but stop serving as proof of a current account movement. Bank PDF **format support is separate**: verified bank-PDF admission remains limited to the supported Equity layout, while other banks' PDFs need their own validation before admission.

## What you can do

| | Feature | What it helps with |
| --- | --- | --- |
| 💸 | **Track activity** | Browse dated transactions with a right-aligned trusted daily net, compact payment-method badges, clearer within-day row dividers and a slowly scrolling Year/Month/Today summary. Individual fee pills are hidden; recorded fees remain in the transaction facts. Unresolved credits and pending reviews share a compact swipeable Activity insight card, which disappears when there is nothing to review. Recorded account balances are separate from daily net and do not imply a salary forecast. |
| 🧾 | **Import statements** | Review supported M-Pesa and bank statement files with duplicate and verification safeguards. Unsupported or incomplete formats are not silently accepted. |
| 📊 | **Understand your cash flow** | Explore Money In, Money Out, categories, account context, and reports based on recorded evidence. |
| 📄 | **Export a personal money report** | Save an offline PesaTrack-branded PDF of your selected Reports period, including trusted Activity totals, categories, trends and selected large expenses. Exported PDFs are not encrypted bank statements. |
| 🎯 | **Plan ahead** | Organize monthly budgets, bills, saving goals around recorded spendable account funds; use Activity for the separate salary-cycle view. |
| 🤝 | **Keep track of debts** | Distinguish loans and repayments from ordinary purchases and transfers, with user confirmation where needed. |
| 🔐 | **Keep control of your data** | Use local storage, mandatory app-lock PIN after onboarding, optional biometric unlocking, encrypted user-created backups, and privacy controls. |

### Five places to find what matters

**Home** for your available money and accounts, with an unread badge on the bell opening a private, local history of notifications delivered after the update · **Activity** for a compact monthly expense summary and transaction ledger with daily net, short filters, a totals ticker under advanced filters and on-demand search/advanced filters · **Plan** for spendable money, budgets and bills, including a compact savings-goal subpage and a bottom-sheet budget category chooser · **Accounts** for banks and wallets · **Profile** for a vertical Statements / Import statements / Reports / Pay cycle workspace and a dedicated Settings page. Settings > Appearance offers five persistent light palettes: Sage & Ivory (default), Coffee & Cream, Rose & Blush, Ocean & Mist and Plum & Lilac. Light is the default. Profile > Appearance offers optional dark mode and controls for Home sections including Money wellness. The eye button masks overview balances across tabs. Opened details, exports and transaction amounts may still show figures. The separate More landing and hamburger drawer have been retired; older More links redirect safely to Profile. Category icons use a shared colour-coded visual vocabulary in the category chooser and Activity, while Settings and Profile workspace rows have roomier spacing.

Accounts keeps M-Pesa's nested savings accounts folded until you open them. Debt
cards and borrowing history follow the active light appearance, and
Find payments searches saved name/phone evidence locally for explicit review.

> **Screenshots:** A gallery of real, privacy-safe screens will be added after device capture and review. Unlocked screens can temporarily be captured for private UI feedback, so redact personal transactions, account numbers, and statement details before sharing. No private records will be published as examples.

## Privacy by design

- **Local-first:** the on-device SQLite data is the source of truth for personal financial records.
- **Optional access:** historical SMS and financial-notification access depend on the permissions you choose to grant.
- **Sender-first SMS privacy:** when importing history, PesaTrack checks message sender information without requesting personal message bodies, then reads only recognised or explicitly approved financial senders. Messages from an unknown sender stay unread until you approve its sender name in Import History. Promotional messages from a financial sender can still be checked but are not accepted as financial transactions without actual evidence.
- **Offline processing:** financial message interpretation stays on-device and there is no online merchant lookup. The app goes online only to check GitHub for its own updates and download them.
- **Your exports:** backups are passphrase-encrypted; exported reports and files need the same care as other financial documents.

An app-lock PIN protects access to the app's interface; it **does not encrypt the ordinary local databases**. See the [security policy](SECURITY.md) and [pre-release privacy-policy source](docs/PRIVACY_POLICY.md) for details.

## Try the Android preview

1. Open the [PesaTrack rolling preview release](https://github.com/jameswaweru377-lab/PesaTrack/releases/tag/ci-apk).
2. Choose **`PesaTrack-Full.apk`** for a new installation, or **`PesaTrack-Update.apk`** for an existing compatible installation. The release process publishes two names for the same signed build; the name alone does not guarantee an in-place update.
3. Review Android's installation and permission prompts, then set up only the financial sources you want to use.

New installations start with the PesaTrack café splash, then one required local
name, M-PESA phone and 6–8 digit app-PIN form with explicit financial-SMS consent.
On later cold launches, the app shows a brief black PesaTrack logo animation
before the existing local PIN/biometric lock; it does not replay onboarding.
After Android asks for SMS access, PesaTrack scans financial messages on this
phone and asks the user to confirm at least one bank or wallet, with manual
search available even if SMS access is denied. Notifications use Android's
optional permission prompt. There is no online account registration or OTP.
Backup restoration remains a separate, user-initiated process.
Home's bell opens a private notification history with All updates, Needs review
and Reminders tabs, a true local unread count, dated reminders, and links back
to the relevant work. A featured review notice can be collapsed without being
marked as read; the notice stays available in the list. The inbox never creates
demo financial alerts or copies SMS messages into the notification list.

Returning users no longer see the passive café loading splash on current main.
The lock screen uses a compact PesaTrack mark, a borderless black keypad with
masked dots, and automatic PIN verification without an Unlock button or required
system keyboard. Users with PINs in other numeral scripts can select the phone
keyboard, preserving the original characters. A fingerprint shortcut appears
when supported; Forgot PIN? keeps the
existing phone-credential recovery. Earlier PINs without stored length metadata
are checked as a single entry from four to eight digits, with one rate-limited
failure per entry; a correct entry saves its length for future unlocks.
The first scan checks senders before retrieving financial message text. A
follow-up pass runs after account confirmation only when the first scan found
pending events that could not safely be recorded without ownership.

**Before updating:** protect your data with a verified backup. A phone running an older debug-signed APK may not accept the release-signed update. Do not uninstall or erase app data just to force an update. See the [release and signing guide](docs/RELEASE_PROCESS.md).

The preview targets **Android 7.0+ on supported ARM64 devices** and remains under active development. Device compatibility, banking-message coverage, and statement formats vary. PesaTrack is not a bank, a payment app, or a substitute for original provider records.

## Project and development

PesaTrack is built primarily with **Kotlin, Jetpack Compose, and SQLite**. Supported PDF processing runs locally; online merchant enrichment is disabled. Personal financial decisions are made by deterministic local logic and explicit user review—not by an online chatbot.

Generic bank and wallet notification language can identify incoming receipts, payments, bank-to-mobile transfers and separate transaction/M-Pesa references without a Kotlin parser for each bank. Recognizing a transfer is not proof both accounts are yours; automatic owned-account accounting still requires confirmed identity and corroborating evidence.

The Accounts list and account details let you manually record the exact bank or wallet balance you see. This dated observation is **not** income or spending. For M-Pesa, the latest explicit reported balance or user-confirmed observation is shown without adding reconstructed transactions to it; unknown or estimated bank balances are not silently counted as confirmed cash.

Financial screens automatically re-read local records on the first launch after an APK update and when the app returns after a longer break. Existing SMS catch-up and transaction-change refreshes remain in place. This **does not** connect to a bank or make an unobserved balance available; Plan's balance-attention icon explains missing or stale evidence.

Home, Activity and Plan no longer show the older temporary loading page when
their first local read is pending. They retain the current theme background
until trusted content is ready, and keep a Retry action if that read fails.
A redesigned loading treatment is awaiting phone review and approval.
Unused concept screens, superseded onboarding composition code and orphaned
artwork have also been removed. The current Activity number formatter and
permission helpers are retained; legitimate import progress and the approved
brief startup splash remain. APK-size optimization is being measured separately
from changes to financial processing or release signing.

- [Product charter](docs/PRODUCT_CHARTER.md) — what PesaTrack is building and what it deliberately avoids.
- [Current engineering state](CURRENT_STATE.md) — engineering progress, limitations, and pending acceptance.
- [Development tracker](docs/tracker/README.md) — tasks, ownership, and review rules.
- [Release process](docs/RELEASE_PROCESS.md) — signed APKs and safe update expectations.

Found a bug or have an idea? Read [Contributing](CONTRIBUTING.md). For a vulnerability, use the private-reporting instructions in [Security](SECURITY.md). Community spaces follow our [Code of Conduct](CODE_OF_CONDUCT.md).

## Source code and rights

**Publicly visible does not mean open-source licensed.** PesaTrack's original source code is published for inspection, but no general permission to reuse, modify, redistribute, or commercialize it is granted. See [LICENSE](LICENSE) for the proprietary copyright notice and third-party exceptions.

Copyright © 2026 James Waweru and respective rights holders. All rights reserved.

## Development continuity

See the [seven-phase handover](docs/DEVELOPMENT_HANDOVER.md) and [progress log](https://github.com/jameswaweru377-lab/PesaTrack/issues/772). In Reports, open **Reconcile totals** to review expenses, fees, confirmed income, cash flow, and items awaiting review.
