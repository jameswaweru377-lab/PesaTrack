# PesaTrack Privacy Policy

_Effective: 7 October 2026 (pre-release text; legal review and verified operator contact required before public publication)_

PesaTrack is a local-first personal-finance application. Its purpose is to help you understand financial activity from supported SMS and notification evidence, manual entries and settings you provide.

## Data processed on your device

Depending on the features you choose to enable, PesaTrack can process:
- financial SMS history you explicitly permit the app to read;
- financial notifications you explicitly allow the notification-listener service to access;
- imported statement cash rows and statement-only archives you explicitly review and save;
- transaction, account, debt, salary, budget, bill and saving-goal information derived from that evidence;
- manual corrections, categories and settings you enter;
- optional financial-health context that you enter yourself, including accessible
  emergency savings, essential monthly costs and required debt repayments;
- app-lock and encrypted-backup settings;
- optional voice-entry transcripts you confirm when using on-device speech recognition.

Financial documents and transaction descriptions may contain details about counterparties, including people's names and phone numbers. A saved PDF statement archive is separate from the canonical Activity ledger and should not automatically create debts or additional cash movements.

The local PesaTrack database on your device is the primary source of truth.

Financial-health context is saved in app-private local preferences, included in
user-created encrypted backups, and never added to the transaction ledger. Those
user-entered amounts need reconfirmation after 30 days to influence an assessment.
PesaTrack's financial-health guidance is an indicative local calculation, not
a credit score or a standardized assessment.

Older versions may have stored shopping-list preferences locally or in encrypted
backups. This version no longer reads or updates that retired feature. Updating
the app does not silently erase existing device preferences or backup files.

## SMS permission

During first-run setup PesaTrack explains financial-SMS access and asks you to agree before requesting Android's `READ_SMS` permission. With both approvals, it scans the available financial-message history on this phone, including older messages, to build and reconcile the local ledger. There is no separate date-range choice in first-run setup. Android SMS permission remains optional: refusing it prevents the import, and the app offers a searchable manual account list instead.

During historical SMS import, PesaTrack first requests only SMS record IDs, sender information and dates. It then requests message bodies only for senders recognised by its offline financial sender list or explicitly approved by you in **Import History**. Unknown and personal-number senders are not opened by the import reader. You can remove an additional approved sender at any time; removal stops future reads from that sender but does not delete already imported financial records. SMS from approved financial providers may include promotions or security notices; their content can be inspected locally to distinguish genuine financial events, and unrelated material is not entered as a transaction.

Android grants the `READ_SMS` permission across the SMS inbox, not exclusively for financial messages. The sender-first restriction is enforced by PesaTrack's own reader; it does not narrow Android's system permission. SMS bodies are not uploaded or sent to any external service.

You can use PesaTrack without granting historical SMS access, although historical automatic import will be unavailable.

## Notification access

The Android `POST_NOTIFICATIONS` prompt shown after the first scan only controls PesaTrack's ability to display alerts. Live financial-notification tracking from other apps is separate and optional; if enabled through Android's notification-listener settings, PesaTrack processes supported financial confirmations as they arrive. You can disable either access from Android settings.

## Offline merchant identification

Online merchant/entity lookup is disabled. Business names are identified using local rules and saved evidence.

## App updates

PesaTrack uses Android's internet permission only to check for its own updates. When the app opens, and when you tap Check for updates in Profile > About, it asks GitHub for the latest PesaTrack release and, if you choose Update now, downloads the signed APK from GitHub. These requests go to GitHub only. They contain no SMS text, transaction, amount, balance, account number, phone number, name or other personal data. Like any website, GitHub can see your phone's IP address and that a PesaTrack update was checked. Android shows its own installer, and nothing is installed until you confirm.

Previous versions offered optional online merchant lookup. That control is removed and previously saved preferences cannot re-enable remote requests.

No business descriptor, SMS text, transaction amount, balance, account number, phone number or reference is sent to a merchant-lookup service by this version. Existing locally cached merchant hints may remain on the device.

## Backups and exports

If you create an encrypted PesaTrack backup, the encrypted file is written only to a location you choose through Android's document picker. New backups require a passphrase of at least 12 characters; older encrypted backups using eight-character passphrases remain restorable. Keep your backup passphrase safe; PesaTrack cannot recover a forgotten passphrase.

CSV, PesaTrack personal PDF reports or other user-requested exports may contain financial data and counterparty names. Reports are created locally, and you choose where to save them using Android's document picker. They are **not passphrase-encrypted backups or institution-issued bank statements**. Once exported, those files are controlled by the storage location and apps you choose to share them with.

## Advertising, sale and profiling

PesaTrack is not designed to sell financial data or use financial-message content for advertising. Local merchant identification exists only to improve user-facing entity identification.

## Retention and deletion

Local data remains on your device until you delete it through PesaTrack, clear the app's storage, restore/replace the database, or uninstall the app, subject to Android storage behavior.

Removing an exported file or encrypted backup must be done from the storage location where you saved it.

## Security

After onboarding, PesaTrack requires a local 6–8 digit app-lock PIN before showing financial screens, including for existing installations that have not configured a PIN. Supported device biometrics may be used to unlock the app. PesaTrack also provides passphrase-encrypted backup/restore. **App lock does not encrypt the ordinary local SQLite transaction and statement databases**, which rely on Android app-private storage and device protections. If you forget the app PIN, there is no email or server-based PIN reset; preserve your independently encrypted backup and its passphrase before relying on local data recovery. No software can guarantee absolute security, so keep your device and Android security updates current and protect exported files and backup passphrases.

## Data subject rights and contact readiness

Applicable Kenyan data-protection law may provide rights to be informed, access, correct, object to or request deletion of personal information. Before public distribution, the operator must publish an accessible private privacy contact with verified controller identity and assess ODPC registration requirements. Removing an app does not delete any separately exported copies under your control.

## Managing saved PDF statement archives

In **Settings → Privacy → Manage saved statements**, you can delete one independently
saved PDF statement archive at a time after reviewing a confirmation. The deletion
removes that archive's row history and per-row statement category labels. It does
**not** delete canonical Activity transactions, debts confirmed from Activity,
shared merchant-category rules, source PDFs outside the app, or backups exported
elsewhere. Remove external copies separately if desired.

## Changes to this policy

Material privacy changes should be reflected in this document before a public release that uses them.

## Contact

For product/privacy questions, use the PesaTrack repository's issue/contact channel. Do not post raw SMS, account numbers, transaction codes or other sensitive financial information in public issues.
