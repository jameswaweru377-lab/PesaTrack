# PesaTrack Current State

_2 January 2027: the M-Pesa fee still counts when a payment is reversed in full (audit finding M6; owner approved; review branch)_

A full reversal took the payment out of spending and its fee with it. The fee now stays counted, on the day of the payment, in fees, its group, Reports, Accounts and the salary cycle; the payment itself is still not spending. This follows a press report of Safaricom's customer care, not Safaricom's own pages, so the owner should compare it with a real reversal. Nothing saved is rewritten, so old months with a reversed payment show slightly higher fees. Not yet checked on the owner's phone.

_2 January 2027: part of a payment that comes back is taken off spending (audit finding M6; owner approved; review branch)_

When only part of an M-Pesa payment was reversed, the whole payment stayed in spending, and the salary cycle did the opposite and counted none of it. The part that came back now counts like a refund, on the day it came back, in spending, its group, budgets, Reports, Accounts and the salary cycle. Several parts can add up to the whole payment, never more. The reversal must name the same M-Pesa code, come after the payment and be on the same account. A reversal that fits no payment is asked about in Review instead of being ignored, and "Leave it out of my totals" closes it. Nothing saved is rewritten, so old months with such a reversal show lower spending. Not yet checked on the owner's phone.

_2 January 2027: when each account was last checked (owner approved the drawing; review branch)_

Accounts says when each balance was last compared with the bank: green within 30 days, amber after that, or "Not checked yet". Where the balance came from moved to the account's own page. That page asks one question a day, such as "Does your bank show 48,200?". Yes saves a check. No takes the real balance, and shows the difference before saving. A lower balance is never recorded as spending by itself. A higher one is recorded as money in that arrived without a message, as before, for Review to ask about (not for M-Pesa). A missing amount can be added as a payment dated just before the check, so the checked balance does not move. A balance typed again within 30 minutes replaces the one before it. Past checks are listed, and what PesaTrack had at the time is worked out from the ledger, so a payment read or added later explains its part. Nothing can be confirmed while amounts are hidden. Every balance typed before this change counts as a check. No stored data format changes. Phone acceptance pending.

_2 January 2027: say what withdrawn cash was used for (owner approved the drawing; review branch)_

The page of a withdrawal to Cash now asks what the cash was used for. Each answer has a group, an amount, a day and a name if wanted, and is saved as its own cash payment tied to that withdrawal. Only those payments count as spending. The withdrawal stays a move between your own accounts, its fee counts as before, and what nobody explained stays "still in cash". Answers can never add up to more than was withdrawn, and each can be changed or removed. Activity shows what is left on a withdrawal once one answer is saved, and Add entry can say which withdrawal the cash came from, but never picks one itself. Database version 42 adds one table, `cash_uses`, which holds only the tie; no existing record changes and older backups restore with it empty. Not yet checked on a phone.

_2 January 2027: clear business names are filed by themselves (owner approved; review branch)_

A till or paybill payment to a business whose name says what it sells (supermarket, butchery, meat, pharmacy, restaurant, petrol station, school and the like) is now given that group, in new messages, in payments saved earlier that were still unsorted, and in statements. The payment page says "Guessed from the name". Money sent to a person is never guessed, and your own answers always win. No database change. Phone acceptance pending.

_2 January 2027: Fuliza lines in M-Pesa statements (owner reported it; review branch)_

M-Pesa statements name Fuliza as "OD Loan Repayment" and "OverDraft of Credit Party". Both are now read as Fuliza repaid and borrowed, not as a payment to sort or as ordinary money in, whatever they were sorted as before. No database change. Not checked on a phone or against a real statement file.

_2 January 2027: sorting in Statements answers at once (owner reported it; review branch)_

Tapping a group on a name with many payments showed nothing until everything was saved, which took up to a minute on the owner's phone. The tapped group is now marked straight away, a message says how many payments are being sorted and into what, and the other groups wait until it is done. The wait itself is shorter: the payments are saved together, names are looked up instead of each line being compared with every remembered name, and two searches no longer read every payment once for each payment. With 2,970 invented lines on a computer, a tap took about 6 seconds before and under 1 second now. The results are the same. The time on a phone has not been measured. No database change. Phone acceptance pending.

_1 January 2027: new statement pages, and adding to Activity all at once (owner approved the drawings; review branch)_

The statement pages are redrawn: all banks together, one bank, where the money went, one name and one month. Tapping a group now saves it at once, with Undo; before, it was only chosen and was lost if the page was left. The answer goes only to payments without a group. If part of it cannot be saved, nothing is. A move between two own accounts that both statements prove (same code and amount, opposite sides, within a day) is no longer counted as spending or income. A bank line can now be marked as the person's own move. Saving a new statement can add its missing payments to Activity in one step, and Find loans has one tick for all. Only payments that are not there are ticked. One that is already in Activity cannot be ticked, a likely match is asked about, and every line is checked again when it is saved: all are added, or none. The Loan tile on the drawing is not offered, because a statement line cannot hold a loan. No database change. Phone acceptance pending.

_1 January 2027: a payment added from a statement is counted once (owner asked; review branch)_

Adding a payment to Activity from a saved statement, and then reading its M-Pesa message, made two payments. The message now joins the payment that is already there and fills in its code, charge and phone number. An M-Pesa code is also recognised when the statement is saved under another wallet than the one messages use. A charge line added on its own is not counted again inside the payment's message. A group, name or loan link the person chose stays. A line with the same code but the other side of a move is shown for a look, never added by itself. Payments already counted twice are not changed. Phone acceptance pending.

_1 January 2027: the buttons on the Payment page no longer move as it opens (found behind a test that timed out now and then; review branch)_

The page drew its buttons, then checked whether the payment can be split, and added Split in front of the others. A tap at that moment could open another button's window or do nothing. The check is now part of the page's first read, so every button is there from the start. Which payments can be split has not changed. Not yet checked on a phone.

_1 January 2027: "Share out a month" reads one month on any phone (test failure on the last evening of a month; review branch)_

Step one read the money that came in by the phone's own time zone, while the spending on step two already followed Kenyan time. On a phone set to another zone, money near midnight at a month's end counted in the wrong month. On the last evening of a month, a phone behind Kenya took last month's income and spending from two different months. Both now follow Kenyan months. Nothing changes on a phone set to Kenyan time, and no saved record is touched. The whole app now runs in Kenyan time (next entry), so this page agrees even where that does not apply, as in tests on a computer. Not yet checked on a phone.

_1 January 2027: dates follow Kenyan time everywhere (audit finding M5; owner asked for it; review branch)_

On a phone set to another time zone, a payment near midnight could land in the wrong day or month. Message times and planning months are now always read in Kenyan time, and `LedgerClock` makes Kenyan time the default for the whole app at start, on return to the app and when the phone's zone changes, so Activity, Plan and Reports agree. Times on screen are Kenyan. Reminders still keep to the hours where the phone is. Payments already saved are not changed, and one saved on another time zone is not saved twice when it is read again. Nothing changes on a phone set to Kenyan time. Replaces the idea in PR 770.

_1 January 2027: sort payments by name (owner approved the drawing; review branch)_

The Sort button now opens a list of who was paid, most payments first. One answer files every payment to that name, remembers it if "Do the same next time" is on, and can be undone. A business name with a clear word, such as "Petrol" or "Pharmacy", gets a suggested group that is never applied by itself. Money in and other special cases are still asked one at a time, and "Sort one by one" is there for a name that is not always the same thing. Loan and Gift are answered one at a time, so they are not on the list sheet. Not yet checked on a phone.

_1 January 2027: M-Pesa statement PDFs refused over harmless lines (owner reported it; review branch)_

The M-Pesa PDF reader turned a whole statement away when it ended with a page of notes only, printed its headings on the first page only, had a zero-shilling line with a name it did not know, or used Fuliza for anything but Pay Bill, twice in a row, or at the start or end. Those are now read. Every payment must still add up to the printed totals and the balances must still follow on, or nothing is saved. A refusal now says why in plain words, with a short code. Checked with invented statements only, on a computer and on an Android 15 emulator; the owner's own statement has not been tried. Phone acceptance pending.

_1 January 2027: what PesaTrack has learnt (owner approved the drawing; review branch)_

Profile, Money messages has a new row that opens a list of every name the app remembers a spending group for, under its group, with how many payments it sorted and a search. Tapping a name shows those payments, and offers "Change group" and "Forget". A new group applies to new payments only, unless the person picks the ones it sorted too; payments sorted by hand or split never move. Forgetting leaves old payments in Activity as they are. Both can be undone for a few seconds. Saved statements are grouped by what is remembered at the time, so they follow a change straight away, and the page says so when there are any. Bill names are kept elsewhere and are not listed. No stored data format changes. Phone acceptance pending.

_1 January 2027: one bad message no longer stops the rest (audit finding R1; owner asked for it; review branch)_

If one message could not be saved, reading stopped there and started at the same message next time, so nothing after it was read. That message is now set aside and the rest are saved. Only its inbox number and time are kept, never its text. Home and "Does it add up?" show it, and a scan says how many there were. Each app update reads the last 200 days again, and a message saved then leaves the list. Reading still stops, and starts there again, when the phone is full, the database cannot be used, a permission is gone, or 20 messages fail in a row. "Add it" is not offered for a message set aside, because a later save would count it twice. Not yet checked on a phone.

_1 January 2027: money you received is no longer counted as sent (owner reported it on Find loans; review branch)_

A saved category rule for a person, or sorting their payment into a spending group, turned money they sent you into spending. It then showed under "You sent" on Find loans and counted in spending. A rule now never turns a payment round, sorting money that arrived keeps it as money in, and payments already saved this way are put right when Home or Activity next loads. A group chosen by hand is kept. Payments already linked to a loan are left for the person to review. Bank messages that do not say which way the money went are unchanged. Not yet checked on a phone.

_1 January 2027: M-Pesa balances that do not add up, and messages not read (audit finding M2; owner asked for it; review branch)_

M-Pesa states the balance in most messages. The app now compares those balances with the saved payments for the last 30 days. When money left or came in without a record, Home shows a small card, which opens "Does it add up?". That page shows how much is missing, between which two times, and any message from that time that could not be read. "Add it" saves the missing amount as one M-Pesa payment with the name the person gives. "Mark as sorted" only hides the question. The page also lists other money messages that were not read, and it is always reachable from Profile, Money messages. Message text stays in the phone's inbox and is never copied into the ledger. It stays quiet around Fuliza, reversals and payments still in question, because the balance is not certain there. Not yet checked on a phone.

_1 January 2027: two spending cards on Home (owner approved the drawing; review branch)_

The finance manager and his thought bubble left the full Home header. Two cards of one size stand there: spent today and in the last 7 days, and this month and this year. The text is the size the bubble had. His face stays in the small bar that appears while scrolling. Month and year use the same totals as Activity. Until they are read the card shows "…", and a total that cannot be added up says "Unavailable". "Last 7 days" can be more than "this month" early in a month, because it counts days before it. Phone acceptance pending.

_1 January 2027: bill reminders cross the month end (audit finding P1; owner asked for the next fixes; review branch)_

Rent due on the 1st used to be mentioned only on the day, because the reminder looked at the current month alone. It now looks into next month too, and leaves out a bill already paid ahead. A bill that was mentioned and then missed gets one follow-up, within three days: "Rent not paid yet?", which also says to mark it as paid if it was paid another way. A payment up to a tenth below the usual amount counts as paid for that follow-up. Bill days follow Kenya on any phone. Not yet checked on a phone.

_1 January 2027: finding loans, redrawn (owner approved the drawing; review branch)_

"Find loans and repayments" is now four pages: pick the person, tick the loans you sent, tick what they paid back, then check and save. Payments are grouped by phone number, and payments without a number join the same full name only when that name has one number. Two people who share a name stay apart. Nothing starts ticked. "Tick all" ticks the payments that are surely theirs, and unticking one of those marks it as a gift, which is now remembered for money they sent as well as money you sent. Each payment shows its own message, read from the phone only while it is on screen and never saved, or its line from a statement. A tap opens the whole message and lets you count only part of the payment. Payments found only in a PDF still have to be added to Activity first. The sums, the ledger and the database version are unchanged. Phone acceptance pending.

_1 January 2027: adverts no longer choose the category (audit finding M4; owner asked for the next fixes; review branch)_

M-Pesa puts adverts such as "Buy airtime and data bundles" after the balance. The app searched the whole message, so money from a friend or a supermarket payment could be filed as Phone and data. It now reads only the part before the new balance or transaction cost. Payments saved earlier with the wrong category are not changed. Not yet checked on a phone.

_1 January 2027: cash taken from or given to an agent is read (owner confirmed "Withdraw Ksh" on their phone; review branch)_

M-Pesa words these as "Withdraw Ksh… from 123456 - agent" and "Give Ksh… cash to agent". The app only knew "withdrawn from M-PESA at" and "deposited into your M-PESA", so it skipped them without a word, and the balance and Money left stayed too high. Both are now a move between M-Pesa and Cash: not spending and not income, with the transaction cost counted as a fee. The reading needs the confirmation and the new balance, so an advert or a failed request is not enough. Messages missed before are read by the repair that already runs once after an app update, up to 200 days back and never earlier than the person's own import. The owner has no deposit message, so that wording comes from eight public projects that agree (owner decision); see `docs/message-corpus-sources.md`.

_1 January 2027: a Paybill payment to a lender is a repayment (audit finding M3; owner asked for the next fixes; review branch)_

Paying a company that only lends was already a repayment when the message said "paid to", but the usual Paybill wording is "sent to NAME for account NUMBER". The app took that for money sent to a person, so the repayment counted as spending. The words "for account" now show it is a Paybill. Only the listed companies that do nothing but lend are affected: banks, Branch, Hustler Fund, unknown lenders, people who share a lender's name, and payments the person sorted stay as they were. When the app reads messages again after the update, earlier payments of this kind become repayments too. Phone acceptance pending.

_1 January 2027: waves sweep into a tall unlock header, and the fingerprint prompt opens by itself (owner sent a reference video and asked to merge)_

After the logo and name, layered waves sweep up from the lower left into a header of up to 44% of the screen and the page rises under them; the PIN page draws the same header. This replaces the logo unravelling into three waves. The opening takes 3.3 s. With fingerprint set up, Android's prompt now opens once each time the lock comes up; "Use PIN" leaves it closed and the button reopens it. How the lock accepts a PIN or fingerprint is unchanged. Not checked on a phone.

_1 January 2027: account cards, archiving and the scrolling bar (owner request; review branch)_

The cards under "Where your money is" are one height, carry a small round logo and name the bank without the country. A tap opens that account. Holding a card, or a row on Accounts, offers Open or Archive, and the account page has the same choice in a menu. "Put away" is now called "Archived accounts" and has a card below the accounts, shown only when there is one. Payday counts down when the days are known and the usual amount is not; it used to say "Not set". Plan and Accounts keep their big figure in the top bar while scrolling, as Home and Activity do. No figure is calculated differently. Phone acceptance pending.

_1 January 2027: payments read from a bank's message show that message (owner reported; review branch)_

A payment sent straight from Equity or another bank has no M-Pesa code at the start of its message, so the app saved it without one and then never looked for its message in Review or in the details. It now looks for the references saved with the payment, the bank's own and M-Pesa's, as whole words with the same amount. A bank message with no reference is found by its amount and the time it arrived, and never guessed when two fit. A reversal that only mentions the payment is not shown as its message. If nothing is found, Review says so. Messages are still read only from trusted senders, on demand, and never copied. No saved payment changed. Phone acceptance pending.

_1 January 2027: A fuller Home (owner approved the drawing)_

Under the four buttons Home now shows each everyday account and how old its balance is, one Coming up card for bills and payday, the last 7 days (total, a bar a day, where it went, unsorted money) and the latest three payments of the past 90 days, so nothing goes blank on the first of a month. The month card, its month picker and the separate not-sorted and next-bill cards are gone from Home; Reports still has months. A missing or old balance is said in words beside Money left. Not yet checked on the phone.

_1 January 2027: a smoother opening that ends on the PIN page (owner approved a video; review branch)_

Each ribbon is now one unbroken swirl into the middle. The logo turns out of it, the name joins it, then the logo unravels into the header's three waves. Only once they rest does the page fade in under them, without moving, and the PIN page's words and keypad fade in on top. The PIN header is a little taller, so the curve no longer slices its waves, and the lock window no longer grows in. The opening takes 3 seconds (2.55 before); a tap still skips it. Nothing about the lock changed. Not yet seen on a phone.

_1 January 2027: the Payment page fits one screen (owner chose drawing 1, "One screen"; review branch)_

The street picture is gone. The top shows the amount, who it went to, when and from which account. An unsorted payment asks "What was it for?" first, and the Save button appears with the first choice. Split, Note, Slip and Fix are four small buttons. Details or Message, Paid before, "Which account paid?" and "What is not right?" open from the bottom, so nothing waits at the end of a long page. "Paid before" now counts every earlier payment going the same way, not only those among the newest 250 records. The group line gives the total for the month the payment was made in, in Nairobi time. A payment still waiting to be sorted has no Slip button, as before. No saved record or the database layout is changed. Phone acceptance pending.

_1 January 2027: "My savings" for money coming in, and "Other from work" in the salary question (owner request; review branch)_

Review can now say that money received was the person's own savings paid back. It stays money in, and is not income, salary or money newly put aside; choosing Savings for money in on the payment page does the same. Money from the employer that was sorted as savings or a loan no longer starts a pay cycle or shows as a salary. In the salary question "Other" is now "Other from work", with a line saying money from elsewhere is added separately. Interest inside one savings payout is not split out. The database layout is unchanged. Phone acceptance pending.

_1 January 2027: new Salary, payday question and Payslip pages; money counted to payday or by month (owner approved the drawings; review branch)_

Setup asks the usual amount and the days salary usually comes, on the Salary page and once during first-time setup. From the first of those days Home asks "Has your salary come?"; after the last one it says the salary is late and gives no amount a day. Before that, the amount a day counts to the last usual day, unless one exact date was confirmed. Anyone with a salary counts payday to payday and everyone else by month; both can be changed in Profile, under "Count my money". Salary that is only expected is never counted as money. Faults fixed: a salary on the 1st no longer skips the next payday; a bonus added by hand no longer starts a new pay cycle; the time salary came is kept; payslips are checked against the salary received; and a payslip with a housing levy, HELB or rounding line, which could not be saved before, now can. The database layout is unchanged. Phone acceptance pending.

_1 January 2027: Review no longer drops its message drop-downs (owner report from the phone)_

Review read the messages again after every ledger change and showed nothing while reading, or when none was found. It now reads once per payment and holds the place with "Reading the message" or "No message found". Why the phone showed none is not confirmed. Not yet checked on the phone.

_1 January 2027: "Already paid", "Not paid" and "Was this your rent?" (owner approved the drawing; review branch)_

Tapping a bill on Bills, or the next bill on Home, lets the person say it is paid or not paid; no payment is added or removed. When a recent payment is within a tenth of an unpaid bill and goes to a name the app does not know for it, Home asks once; yes links the payment and remembers the name. Marks and names live with the bill schedules, which the app's own backup does not include. Not yet checked on the phone.

_1 January 2027: Home and Activity changes after the phone check (owner request)_

Activity opens on Week, which is now the seven days ending today, each bar with its amount; the Review page still opens on the month, and Reports keeps its calendar week. Money spent is red in the payment list, and the filters are boxes set a little higher. Home has less space above Money left, the manager's box has plain rounded corners, and the seven bars with their day sheet are gone, since Activity shows those days. A test holds Home's seven-day figure equal to Activity's week. Presentation only. Phone acceptance pending.

_1 January 2027: bank receipts name payments; Review shows both messages (review branch)_

Owner approved the drawing (1 January 2027). A receipt from the receiving bank carrying the same M-Pesa code now names who was paid, for Equity ("KES." with a dot was not read before), I&M and KCB wordings; amount, bank and account number must also match. Review shows M-Pesa's and the bank's messages as drop-downs, closed until tapped, read on demand and never stored. A saved name that is only a bank's account (such as "Equity Paybill Account") is no longer offered for "remember". Older payments are named when messages are next re-read. Own-account transfers and loan lenders are not part of this change. Phone acceptance pending.

_1 January 2027: Activity and Accounts polished (owner approved the drawings)_

Activity's bars name their days and carry a rounded amount, with the biggest one lit; weeks still to come keep their place without an amount. Money in, Moved and Fees are always shown, replacing "Show breakdown" with its comparison and balance. The filters are All, Out, In, Moved and Review; M-Pesa, Fees and money in to sort moved behind the filter button. Review carries a count, or "!" when only unsorted received money waits, replacing the incoming-funds card. Payments take two lines in one card per day, and arrows step through weeks, months, years and pay cycles. Accounts splits the known total into what can be used and what is saved, says how many balances are known, puts services inside one M-Pesa card, and shows banks with cash, debts and the other links in short boxes. Money between own accounts this month uses the same records as the page it opens. Presentation only. Phone acceptance pending.

_1 January 2027: a bill paid early counts for the next month (owner request; review branch)_

Payments were counted only in the calendar month they were made, so January's rent paid on 31 December was asked for again. A whole extra payment from the last three months now covers the next bill; price differences and fees never add up into a free month, and a missed month is settled first. Not covered: part of a bill paid early, and changing by hand whether a bill was paid. Not yet checked on the phone.

_31 December 2026: update check says why it failed (review branch)_

When Check for updates fails, PesaTrack now says why: GitHub limiting checks from the network (it allows 60 an hour per network, and a mobile network's address is often shared by many phones), another GitHub error with its code, a secure-connection problem, or no connection. The app keeps GitHub's last answer and asks only whether it changed, which GitHub does not count against that limit. No permission, money, database or backup change. Phone acceptance pending.

_31 December 2026: the manager thinks the spending on Home (owner approved the drawing)_

The waves behind Money left are faded and the manager's comments are gone: a thought bubble shows what was spent today and in the last 7 days, and his face still follows the day. Add, Sort, Budgets and Reports sit right under the money block, above the bars. With no confirmed payday, a button asks for the salary or the payday, replacing the earlier rule that Home never asks. Presentation only. Not yet checked on the phone.

_31 December 2026: Review sorts spending nobody has named (review branch)_

Owner approved the drawing and asked for it to be built (31 December 2026). "Not sorted" is spending with no group, or "Other" picked by the app; it still counts as spending, and Home says how much of the month it is. Review now asks about it too, biggest first, shows the payment's own SMS (read on demand, never stored), and separates the answers into Spending and Not spending (own money, savings, investment, paying a loan, I lent it). Choosing savings, investment or a loan first shows Spent & fees before and after. "Do the same next time" appears only where the app can already learn the group. The label "Other" is not renamed elsewhere. Phone acceptance pending.

_31 December 2026: Home without extra backgrounds (owner request after seeing PR 949)_

The manager stands straight on the waves, at the same size, without a circle. The last seven days sit on the page with no card and less space above. The count on Sort is no longer cut off, and the next bill has more room around it. Phone acceptance pending.

_31 December 2026: shares paid for with "paid to" are an investment (review branch)_

The owner reported that Ziidi Trader records stayed uncategorized after the update. Running the 0.1.2899 predecessor on invented messages and re-reading its database showed one cause: M-Pesa writes "paid to NAME." and the saved name keeps the full stop, so it did not match Ziidi Trader. The match now ignores it, for new messages and when old ones are read again. Card payments renamed correctly in the same trial; the owner still sees "M-Pesa card", which is not yet explained. Phone acceptance pending.

_31 December 2026: tidier Home (owner approved the drawing)_

The money left, now a little smaller, sits on the waves with "a day" and "days to payday" under it and the manager's head and shoulders beside his line. The last seven days and their total share one card, with today's amount written. The four actions are round. The next bill has its own card, and later bills and payday stay further down. "Where December went" shows three rows until "See everything". Phone acceptance pending.

_31 December 2026: loans in any words, and a scan you choose (review branch)_

A loan repaid from M-Pesa is now in Activity as well as in the loan's history, as moved money and never spending (owner request, 31 December 2026). Fuliza taking its own money back stays out of Activity. One rule reads loans received and repaid from any lender by what the sentence says; offers, limits, reminders, refusals and failed payments are not loans. Paying a lender and its thank-you message within 24 hours are one repayment. Money from a company that only lends is a loan, not income. Profile, Money messages has Scan my messages: all of them, or 1 week up to 1 year, with nothing added twice. A short scan no longer shortens what is read again after an update. The owner confirmed that Ziidi Trader's messages come from ZIIDI and card notices from GLOBALPAY; both were already read. Loan wordings are invented, not taken from real messages. Phone acceptance pending.

_31 December 2026: PesaTrack updates itself from GitHub (review branch)_

Profile > About has Check for updates, and after each unlock a release build checks once on its own (owner request and approval of internet for this, 31 December 2026). When GitHub's `ci-apk` release has a higher versionCode, the app says a new update is available, downloads it with an "Updating your application…" bar, checks it is PesaTrack, newer and signed with the same key, then opens Android's installer, where the person taps Install. The app now holds internet and install-packages permissions for this only; requests go to GitHub and carry no personal data. Online merchant lookup stays off even if an older version saved it on. Money, the database and backups are unchanged. Phone acceptance pending.

_31 December 2026: calmer pages and one-question Review (owner request from phone screenshots)_

Home shows bars in place of jerricans, with smaller Add, Sort, Budgets and Reports. Long notes on Home, Accounts and Plan sit behind a yellow triangle (something may be missing) or an information icon. Accounts no longer draws the row of buildings; the owner will propose a replacement. Activity's breakdown is cards, and its Review chip and incoming-funds card open the one-question page. That page shows the question under the amount, has smaller answers, and offers "Other" for money in, which stays money in. Phone acceptance pending.

_31 December 2026: what the money was really for (review branch)_

A payment with M-Pesa's own card is named after the shop, for any shop, and the card's own notice is not a second payment. Shares sold on Ziidi Trader are an investment, joined to the message that names the share by their shared code, in either order. "Loan of ... repaid from M-PESA" is an M-Shwari repayment (owner confirmed the wording, 31 December 2026); this replaces the 16 December rule that held it for review. Paying a company that only lends, by paybill or till, is a repayment, with no balance made up. Reading messages again corrects saved records, keeps the person's own answers, and no longer undoes a record already joined to a loan or an investment. After an update the app reads back up to 200 days, never further than the person's own import. The owner confirmed the sender name ZIIDI the same day. Phone acceptance pending.

_31 December 2026: the swirl is the opening, before the PIN (review branch)_

The ribbons-into-the-P animation now plays when the app opens, and again when it has locked itself while away, always before the PIN page (owner request, 31 December 2026). It ends by settling into the header the PIN page starts with, without the green tick. A tap ends it. After the PIN or fingerprint the app goes straight to Home, with no animation. PIN and fingerprint checking are unchanged. Phone acceptance pending.

_25 December 2026: Home note removed, praise varies (review branch)_

Home no longer says that missing or old balances are left out (owner asked, 25 December 2026). The sum is unchanged, Plan still says it, and the longer warning stays when bills are not covered. The finance manager's praise for a day inside the limit now changes daily between three lines. Phone acceptance pending.

_23 December 2026: a finance manager on Home (review branch)_

A finance manager in a red suit replaces Shosho on Home, in the small bar and in the sliding tip (owner approved the drawing, 23 December 2026). He speaks plain English in bold. The line asking for a payday is gone from Home; Plan still takes it. With a payday, today is held against the daily amount as before. Without one, it is held against the middle spending day of the six days before, and with nothing to compare he only says the amount. He never praises a day when money is short or nothing is left. Phone acceptance pending.

_23 December 2026: a plain Profile page (review branch)_

Profile has no cartoons at the top any more (owner picked the drawing, 23 December 2026). The photo sits in the middle over the wave, with the first name large and the other names under it. One strip shows the app lock, the last backup and the reminders, and each opens its page; they are no longer repeated in the list. A card appears only while something needs putting right, such as no PIN or an old backup. Everything else is in three short groups. Statement files are added from Statements. The pages inside Profile keep their pictures. Money, the database and permissions are unchanged. Phone acceptance pending.

_23 December 2026: slide a payment to sort it (review branch)_

On Activity, sliding an ordinary spending payment left or right asks what it was for. One tap on a group saves it, and with Remember on the other unsorted payments to that name get the same group. Undo puts back the exact earlier records, including splits and an older remembered group, and leaves alone anything changed again since. Money in, own transfers, loans, savings and refunds do not slide. Phone acceptance pending.

_23 December 2026: the amount stays while Home and Activity scroll (review branch)_

On Home, money left moves into the top bar as the big amount scrolls away, with Shosho's face beside it. On Activity the bar shows what was spent, and the filters stay under it while the week, month and year buttons scroll away. A tap on the small amount goes back to the top. Hidden amounts stay hidden there. Phone acceptance pending.

_23 December 2026: the unlock ends in the logo (review branch)_

After an unlock the PIN page's sheet falls away, its ribbons bend round a green ring and wind into it, and the circle they make unwinds into the logo and the name. Then a wave lifts it off the page (owner approved the moving preview, 23 December 2026). It lasts 2.9 seconds instead of 0.75. A tap skips to the page, and no longer reaches the page while it is hidden. It stops if the app locks again and is skipped when animations are turned off. PIN and fingerprint checking are unchanged. Phone acceptance pending, including how smoothly it runs.

_23 December 2026: a budget in three steps (review branch)_

Budgets can share out a whole month: what comes in, a slider for each group, then a last look. The limits are saved together or not at all, and only at the end. They repeat every month like the limits before them. What comes in is not saved, and limits that follow a week or a pay period are left alone. Phone acceptance pending.

_23 December 2026: a month or a year told page by page (review branch)_

Reports has a card that opens a month in up to five full-colour pages and a year in up to eight, with a slip at the end. The totals are the ones Reports shows, a page with nothing to say is left out, and months without records are named. The slip can be shared; its amounts are covered unless the person turns them on. Sharing uses Android's file provider, not exported, for one picture in the app's cache. Phone acceptance pending.

_23 December 2026: Home with Shosho and the seven jars (review branch)_

Home keeps the wave and the navy top, and everything under them is new (owner approved the drawing, 23 December 2026):

- **Shosho:** a grandmother whose one line matches the real figures. She never praises a day when money is short, asks for the payday when it is missing, and closes her eyes while amounts are hidden.
- **Seven jars:** one jerrican for each of the last seven days. With a confirmed payday, half a jar is one day's money, the dotted line marks it, and a day over twice that spills. Without one the days are compared with each other. Tapping a jar opens that day's payments. Home showed fourteen days before.
- **Money left:** tapping it shows how it was worked out, including changing the money set aside.
- **Where the month went:** one bar and one row for each group, "Not sorted" and fees. The rows always add up to the total; a refund bigger than its group gets its own row. The title still changes the month.
- **Coming up and Latest:** the next two bills with their dates, payday, and the last three payments.

Accounts, debts and money wellness left Home. They stay in Accounts and Profile, and the form for savings and monthly costs moved to Money wellness. Their Home switches in Appearance are gone. Money calculations, the database and permissions are unchanged. Phone acceptance pending.

_23 December 2026: M-Pesa services (review branch)_

The M-Pesa page has "Add services" (owner approved the drawings, 23 December 2026). Ziidi, Ziidi Shariah, M-Shwari, KCB M-Pesa, Pochi la Biashara and Mali are saved as savings accounts, so they are never offered as money to spend. Fuliza and Faraja go to Debts and Ziidi Trader to Investments. Ratiba, Shiriki Pay, M-Pesa Go and Tunza Mapato are only listed and never add to a total. When payments name Ziidi the page asks whether it is theirs; nothing is added without a yes. Money received from, or paid to, a savings product the person confirmed as theirs is a move, not income or spending. One rule covers every savings product in the provider list by its whole name; a phone number, an account number, a longer name such as Ziidi Trader, or a product not confirmed stays as it was. Saying yes reads past messages again, and a choice the person made is kept. Only the wording for money coming back from Ziidi has been seen; the wording for money going in has not. No database change; the choices are settings that a backup keeps. Phone acceptance pending.

_23 December 2026: a slip for one payment (review branch)_

A payment's page can print one payment on a slip: the amount, to or from whom, when, what for, the account and the fee, then a stamp for paid, received, moved or returned. A record still waiting for a check has no slip, and the message code is never on it. The slip and the month receipt share one printer. Nothing about the payment changes. Phone acceptance pending.

_23 December 2026: Reports by month, 6 months and 1 year (review branch)_

Reports moves month by month with arrows. 6 months and 1 year show one bar a month and list every month beside the one before it; a month without records says so, and a month still running is not compared. Payments without a group are ranked by name from the biggest down, and one answer sorts every payment listed for that name. Names are matched by the rule that already remembers a group. Amounts are unchanged. One day and one week moved to the bottom of the page. Phone acceptance pending.

_23 December 2026: the month receipt prints (review branch)_

The month receipt slides out of a printer slot line by line, then a stamp lands on its own line: IMEFUNGWA for a finished month, BADO for one still running. Print again replays it, and a new message updates the figures without printing again. The picture can be saved only once the slip is complete. The figures are unchanged. Single payments have no slip yet. Phone acceptance pending.

_23 December 2026: the PIN page (review branch)_

The daily PIN page has the Wave header and colours in light and dark. After an unlock the three ribbons wind into the logo for 0.75 seconds and fade to show the page; it lets touches through, stops if the app locks again, and is skipped when animations are turned off. PIN checking, waits, fingerprint, recovery and the screenshot block are unchanged, and the app stays covered while locked. The page for setting a new PIN after recovery keeps its old look. Phone acceptance pending.

_23 December 2026: the opening screen (review branch)_

The app now opens in the Wave design, after the owner's example video: the logo's three pieces come together, the name slides out, and the ribbons sweep in and settle into the header. It lasts 1.3 seconds every day and 2 seconds on a first run; a phone with animations turned off goes straight on. The old café and daily openings are gone. The app and its lock are still not drawn until the opening ends. No change to the database or permissions. Phone acceptance pending.

_23 December 2026: the statement pages (review branch)_

Statements now use the Wave design (owner approved the drawings, 23 December 2026):

- **The shelf:** one book for each month. A month without a statement is a dotted gap and is called missing, never "nothing spent".
- **Biggest first:** unsorted money out ranked by name, from the biggest down. One answer sorts every line of that name. Bank lines can be sorted too, but a bank name is not remembered for later papers.
- **A month and month by month:** money in, money out, groups and papers for one month, and months side by side. When a paper's totals were not proved, the month's totals are held back.
- **Two papers for one month:** each payment is counted once. They are joined only when the result equals the checked totals.
- **Adding a statement:** same readers, checks and stores as before. Nothing is saved until the person has looked and said so.
- **Same payment twice?:** match review, transfer review and same-code conflicts are one queue. Answers never change an amount.

The old statement pages, their strings and their phone tests are gone; their safety cases now run as ordinary unit tests. No change to the database version or permissions. Phone acceptance pending.

_23 December 2026: the payment pages (review branch)_

Opening a payment now uses the Wave design (owner approved the drawings, 23 December 2026):

- **Payment, money in, moved money, Fuliza:** a shilling walks from where the money was to where it went. An account PesaTrack does not know is drawn as an empty plot, never as a real one. Moved money says it is still the person's own.
- **What was it for?:** an unexplained payment asks on the page itself, with a choice to remember it. Nothing is chosen in advance unless the person chose it here before.
- **Which account?:** when a payment has no account, the person can choose one of their own accounts, and take it back. It is refused when an account or account evidence is already saved. The amount never changes; when the message carried a balance, that balance becomes the chosen account's, and the page says so.
- **Source: Not identified:** every source name the app saves is now recognised.
- **Split the bill, receipt and note, choosing a group:** restyled with the same saving rules. One payment can still be shared with one other person only.

Screen tests now use the Compose rule that finishes background work on the main thread, as a phone does. The older rule finished it on a worker thread and made the Salary picture test fail about once in 60 runs. No app code was at fault.

The old payment page, its unused parts and 25 unused pictures are gone. No change to the database version or permissions. Phone acceptance pending.

_23 December 2026: the Profile pages, Reports and the month receipt (review branch)_

Profile and everything inside it now use the Wave design (owner approved the drawings, 23 December 2026):

- **Profile:** a homestead shows three things at once. The askari is on duty when the app lock is on, the jogoo crows when reminders are on, and the granary is full when a checked backup exists. One card says the first thing to look after. The old separate Settings page is folded into this one list; the `settings` link still works and opens it.
- **App lock, backup, reminders, money messages, privacy, help, look, my details, about:** same settings and same stores as before, with fewer words. Backup opens straight at saving or bringing back a copy; the encrypted flow itself did not change. Look can now follow the phone's light or dark setting. The own cover photo is changed from My details.
- **Money wellness:** the month looks sunny, cloudy or misty. Missing details are misty, never sunny. The checks themselves did not change.
- **Reports:** the same reader and totals. The category ring is now a shared chapati, and merchants have their own list.
- **Month receipt (new):** one month on a slip, from the same totals as Reports. Its lines and fees always add up to the total out, or the total says it is unavailable. It can be saved as a picture where the person chooses; nothing is shared and no permission was added.

Phone acceptance pending.

_23 December 2026: GitHub keeps the test tool between checks (review branch)_

Android CI now keeps the two Android files that Robolectric needs. Maven Central had refused GitHub's download several times in one day, which failed runs whose code was fine. When there is no saved copy, the run downloads them with retries, checks each file against its published checksum, and saves them before the tests start. No test, app code, signing or release step changed.

_23 December 2026: the Accounts pages (review branch)_

Accounts and everything inside it now use the Wave design (owner approved the drawings, 23 December 2026):

- **Accounts:** a street with M-Pesa as a kiosk, banks as buildings and savings as a jar, then the M-Pesa wallet with M-Shwari, KCB M-Pesa and Ziidi inside it. The total still comes from the same balance summary; a missing balance is never guessed.
- **One account, add an account, put away:** the account number, what is inside M-Pesa, this month's money in and out, and the latest payments. Archiving is now called putting away; nothing is deleted.
- **Account activity:** money moved between accounts only counts when both ends are confirmed as the person's own. Salary is listed but is not part of the moved total.
- **Investments:** an order is never shown as bought, and no price is guessed.
- **Debts:** a scale that leans only when both sides are fully known, the "Owed to me" list, a page for each person and one lender's page.
- **New, approved by the owner:** a question about an everyday account with nothing seen for 90 days, and "Remind nicely", which opens the phone's own messages app with the words ready. PesaTrack sends nothing and needs no new permission.

No change to the ledger, permissions or the database version. Phone acceptance pending.

_23 December 2026: the six pages inside Plan (review branch)_

Budgets, bills, savings goals, payday, salary and debts now use the Wave design (owner approved the drawings, 23 December 2026). Each opens on its one main figure, then a picture of it, then the list, with one main button at the bottom:

- **Payday:** one dot for each day of the pay cycle, and where the money that came in went. "Available to plan" and "Set aside" are gone from this page, because Plan has the one money-left figure. Money taken from savings is named, and is not income.
- **Salary:** the tabs are gone. The source and "Add a salary I received" are pages of their own.
- **Debts:** "I owe" and "Owed to me" share one page. An unknown debt is left out of the total and counted beside it. The "IMELIPWA" stamp needs a settled debt; an estimated zero only says that it looks finished.
- **Budgets, bills and goals:** a bar for each budget, a month calendar, and a jar for each goal.

No change to the ledger, permissions or the database version. Phone acceptance pending.

_23 December 2026: Plan in the Wave design (review branch)_

Plan now opens on money left and a road to payday (owner approved the drawings, 23 December 2026):

- **Road:** the front of the matatu is today, the flag is the payday the person confirmed, and signs are the dated bills already taken off money left. Without a confirmed payday the road has no end, no signs and no daily amount; the page asks for the payday.
- **How we got this:** in accounts, minus bills, minus set aside. All come from `MoneyLeftPolicy`, which now also returns the dated bills inside its bills figure. The rule and its results are unchanged.
- **Tiles:** budgets, savings goals, debts and salary open their pages. Debts show a total only when every open debt has a known amount, and "Nothing owed" only when a message says so. A figure that could not be read shows "Unavailable", never zero.
- **Worth a look:** possible monthly bills and spending with no known source. Nothing becomes a bill until the person confirms it.
- **Change payday:** the old planning card's form is now its own page, reached from the calendar icon. It links to past pay cycles.

Removed from the overview by design: the chips, the week strip, the rings and the planning status card. The week, month and full breakdown stay under "How we got this". The pages behind the tiles are not redesigned yet. No change to the ledger, permissions or the database version. Phone acceptance pending.

_23 December 2026: accounts page in three parts (review branch)_

The first-run accounts page showed "Message import is incomplete" in red while the import was still running normally. The app marks the import unfinished before it starts, so that closing halfway is noticed, and the page showed that mark as an error. The mark stays; the page now has three parts (owner approved the drawings, 23 December 2026):

- **Choose:** a list to tick. Nothing is ticked for the person. The M-Pesa number sits inside the M-Pesa row and stays optional. Search opens from "Add another bank", and an account found there stays listed once ticked.
- **Sorting:** shown while accounts are saved and messages are read, with the real count. The count covers the whole inbox, so the page says personal chats are skipped, not read. "Accounts are saved" appears only after they are. System Back does nothing here.
- **Stopped:** only when the import really ended early or the app closed halfway. "Try again" reads from the start without duplicates; "Open PesaTrack anyway" keeps the accounts.

No change to what is imported, the ledger, permissions or the database version. Phone acceptance pending.

_23 December 2026: one loan-repaid rule for any lender (review branch)_

`DebtCandidateExtractor` reads "Loan of [amount] repaid from your [account]", "[amount] repaid towards your [name] loan" and "You have repaid [amount] towards your loan" for any lender. There is no provider case. The repayment is debt paid down, not spending.

- "Repaid in full" means nothing is owed, unless the message states a loan balance; the stated balance wins.
- The lender is the one named in the message, the sender, or the one known lender whose balance is also given. M-Pesa is never the lender. With no lender named, no debt record is made and the payment waits for review.
- "Your loan of [amount] has been repaid" may state the size of the loan, so no payment is recorded from it. Promises ("once", "if", "to be repaid") are refused.
- An overpayment moved to savings is not recorded, because its amount is not stated. The new M-Pesa and savings balances are read to their own accounts.
- "Your loan balance" is no longer read as a lender called "Your loan".
- A transaction cost on a repayment is still not recorded; debt repayments have no fee field.

No change to permissions, network access or the database version. Phone acceptance pending.

_23 December 2026: Wave design on first-run pages (review branch)_

The first-run pages share one Wave page: navy top, a four-step bar, and the action at the bottom. The owner approved new content for the first four (23 December 2026):

- **Intro:** a drawn scene of someone with an empty wallet and the app finding the money. One of five short conversations is picked at random on each opening, starting from "Ala! Pesa yangu imeenda wapi?" and "Nimeipata!", with a matching list on the phone (owner wording, 23 December 2026). They are jokes: nothing is read from the person's records.
- **Name:** the only question on its page, with the reason for asking.
- **PIN:** a number pad, then the same PIN again. Fingerprint unlock can be turned off here when the phone has it. The rule stays 6 to 8 digits.
- **Messages:** what is read and what is not. "I agree, read my messages" is the consent and replaces the tick box; Android still asks for its own permission. "Not now" reads nothing.

The M-Pesa number moved to the accounts page. It is asked only when M-Pesa is chosen, is filled in when the messages show it, and may be left empty. A number that is not a Kenyan mobile number is refused. Before this it was required on the profile page.

The reading page shows *Subira huvuta heri*. Reading and accounts now follow dark mode. Back goes one page at a time. No account is chosen for the person, and the accounts page says to leave out a bank that only sends receipts. The drawn "I have a backup" button is new behaviour and is not built. No change to the ledger, permissions or database version. Phone acceptance pending.

_22 December 2026: Wave design on Home and Activity (review branch)_

The owner chose the Wave design ("Let's go with wave 1") over the kanga and Emerald looks. It is now the approved design: white pages, violet actions, and a navy header with soft ribbons, in light and dark. This change covers the shared colours, the tab bar, Home and Activity. The other pages take the new colours now and their new layouts in later changes. Everyone moves to the Wave palette once; a palette chosen after that is kept. Dark mode uses navy in every palette.

Home shows money left and the daily amount in the header, then Add, Review, Budgets and Insights, then the last seven days added up over the same 14-day strip. The week has no total when one of its days cannot be added up. Bills, money set aside and the missing-balance notices stay. One Swahili saying sits under them and follows the moment: money short, payday within three days, or an ordinary day. Activity shows one when nothing is recorded (owner decision, 22 December 2026). Activity shows the period's spending with fees over one bar per day, week or month; money in moved into the breakdown. The tab bar has the five approved tabs: Profile is a tab again, and Add moved from the bar to Home with the same sheet and import choices. No change to the ledger, the money-left rule, stored data or permissions, and no database version change. Phone acceptance pending.

_22 December 2026: receipts from the bank that was paid (review branch)_

When someone pays a KCB account from M-Pesa, KCB may text the payer that the money "has been received", with the M-Pesa code. PesaTrack read that as money leaving a KCB account the person may not have. It is now treated as a receipt: M-Pesa's own message stays the one record of the payment, and the receipt alone records nothing. The rule needs the bank that sent the message to be the bank named in it, and an M-Pesa code (owner decision, 22 December 2026). Entries saved earlier are not changed. No database version change. Phone acceptance pending.

_22 December 2026: M-Pesa balance without a full stop (review branch)_

M-Pesa leaves out the full stop between the time and "New M-PESA balance is" on money received from a bank and on payments "for account". PesaTrack skipped the balance in those messages, so the M-Pesa balance and the money left stayed on an older figure. It now reads a balance that comes right after a time. The wording comes from samples the owner supplied; the tests use invented names, codes and amounts. Messages already read are not changed until they are read again. No database version change. Phone acceptance pending.

_22 December 2026: money that arrives without a message (review branch)_

Some banks never report money coming in. PesaTrack now records the difference when more leaves one of your confirmed accounts than it is known to hold, or when a balance you type is higher than expected. The difference is one ledger row, "Arrived without a message", counted as money in but "Not yet classified", never as income, until Review gets an answer to "KES 3,000 reached Equity without a message. What was it?" (owner decision, 22 December 2026). An account whose balance was never known proves nothing and raises no question. Money waiting for review counts as already known, one payment seen twice counts once, and typing a balance again within 30 minutes is a correction. A late message replaces the recorded gap, even an answered one; a gap linked to a loan or repayment is kept. Older periods are not searched for gaps. M-Pesa is left out because its messages state the balance. "My own money" now asks which of your accounts received money came from, and calling it something else takes that back. The M-Pesa balance quoted by a transfer into M-Pesa is no longer read as the bank's balance. No database version change. Still open: recognising a bank's sender name in M-Pesa messages and remembering the answer, which needs a real, redacted sample. Phone acceptance pending.

_22 December 2026: Kenyan kanga Home (replaced by Wave above)_

The owner chose the Kenyan kanga design over Emerald ("Keep the Kenyan one"). It replaces Emerald one screen at a time, starting with Home; the other screens keep Emerald until their own change. Home opens on a full-width kanga cloth with Money left, the daily amount, and a strip of the last 14 Nairobi days. Tapping a day shows what was spent and lists its payments. A day's total follows the month total's rule (spending after refunds, without money lent, plus fees). The strip reads its own 14 days, so the first days of a month still show the end of the last one, which the old week bars missed. Bills and money set aside sit below, then a Swahili saying. The money-left rule, stored data and navigation are unchanged. Phone acceptance pending.

_22 December 2026: transfers between any two of your own accounts (review branch)_

The transfer question now covers any pair of confirmed bank, mobile-wallet and savings accounts, not only bank to M-Pesa. It weighs quoted codes, your name, your phone number, the other account's name and your earlier answers against the time between the two messages. A yes teaches the name used; an undo unteaches it. One no is about that pair only; two, with no yes, stop the question for those names unless a code proves it. It still only asks: nothing changes in the ledger until you confirm. A confirmed transfer leaves the first account at the first message's time and reaches the second at the second message's time. Money moved "from your account" to someone is now read as going out, and a named deposit through a known electronic channel as a receipt instead of cash; agent, machine and unknown channels stay cash. Money received in a confirmed bank account is now saved as money in; it was saved as neutral, so cash flow and bank balances missed it. It still does not count as income until its origin is confirmed. A second copy of that receipt from another source within 90 seconds is held for review instead of counted. The owner approved correcting older neutral bank receipts when their messages are read again (automatically, up to the last 100 days, once after an update); entries the person sorted or removed stay as they are. No schema, permission or network change. Checked with invented messages only; Airtel Money messages are not read yet. Phone acceptance pending.
_22 December 2026 · One "money left" figure on Home and Plan (work in progress)_

Home and Plan now show the same figure from `MoneyLeftPolicy`: money in everyday accounts now, minus bills due before payday, minus money set aside. Per day divides it by the days to the confirmed payday, counted in Nairobi days. Bills due on payday itself wait for the salary; overdue unpaid bills are still taken off, including last month's that fell due in this pay cycle; money paid this month settles those first. Loan and Fuliza repayments entered with the payday are taken off until repaid or the next salary. Without a current confirmed payday, this month's unpaid bills are taken off and no daily amount is shown. Missing or old balances are left out and the screen says so; no exact shortfall is stated then. Planned savings are not taken off until they are saved or set aside. Money set aside now carries into later pay cycles until the person changes it, which also lowers "Cycle remaining". Plan details list the parts of money left. Home's new Set aside card opens the existing dialog, which had lost its entry point. The pay-cycle breakdown keeps its own "Cycle remaining" figure. No schema, permission or ledger write changes. Owner decision, 22 December 2026. Phone acceptance pending.

_22 December 2026: message formats taught on the phone (engine only)_

The message engine can learn a new message shape from one example. The person points at the amount, the other party and, when present, the balance, fee and transaction code, says whether money came in or went out, and confirms the account is theirs. Later messages from the same sender with the same wording are then recorded with their own values. Lessons only fill gaps: a message the built-in engine already records is never re-read, and failed, pending, reversed, refunded, loan and investment messages, other currencies and unclear selections are refused. Saved wording has its numbers and codes removed, stays on the phone, and is part of the existing settings backup, so there is no database change. Forgetting a lesson stops new records and keeps old ones. Only a clear name is accepted as the other party, amounts must be marked KES or Ksh, and account, customer, phone and all-digit numbers cannot be the transaction code. A taught message already recorded by a custom rule, or already seen as an alert, is not recorded again; two equal SMS stay two payments. Taught money in counts as income in every account. Taught wording passes the alert filter. Saving a lesson says when the sender's SMS still need approval, and refuses to move a sender to an account of another type. There is no teaching screen yet. Transfers between two own accounts cannot be taught yet. Phone acceptance pending.

_22 December 2026 · Emerald correction #862 (work in progress)_

The owner approved the two six-screen Emerald concept boards as the visual target. The new default has a one-time migration to Emerald with subsequent manual choices preserved; the shared brand icon changes in-app only. Welcome, secure profile/SMS consent, Quick Setup, Home, Activity, Plan, Accounts, both Settings routes, Profile, Reports, Quick Log and transaction details now have active layout/palette changes. Existing canonical writes and projections, optional consent, PIN and record ownership remain in place. No imported demo data, fabricated yields, false SMS/OCR claims, schema or release signing changes. The separate #770 timezone and other existing PRs remain separate. Runtime/screenshot acceptance and exact-head CI are still pending.

_21 December 2026: SMS-free first-run setup (#852)_

The profile screen can now continue without SMS. It saves the same local profile and PIN, stores no SMS consent, makes no Android SMS permission request, and opens manual account selection without starting import. The existing opt-in scan and explicit ownership confirmation stay unchanged. Import history remains available later. Physical phone acceptance pending.

_21 December 2026: first-run welcome reference correction (#817)_

The Get started screen replaces the lime rings with a labeled example Safe to spend card and decorative salary, rent and SMS chips. The welcome remains dark in both themes, uses localized copy, and keeps the same entry to local profile setup. Example amounts are illustration only; the screen does not read the ledger or add permissions. Phone acceptance pending.

_21 December 2026: Home cards at full width (#845)_

This week now sits above Coming up to give both cards the full phone width. Figures, hidden-balance behavior and original shortcuts stay unchanged. Phone acceptance pending.

_19 December 2026 · Review: Paying me back #841_

Review's money-in question now has "Paying me back". You pick someone who owes you money (the sender's number comes first) and the amount, which can't be more than the payment or what they owe. If part of the payment is left over, Review asks what the rest is: Income, where only the rest counts as income, or Loan to me, where none of it does. The payment stays money in and carries the repayment link, so the repaid share is never income. The category and the link save together in one database transaction, so a refused link leaves the payment waiting for review. Owner decisions, 19 December 2026. Phone verification pending.

_19 December 2026 · Review: Loan to me saved as a loan received #839_

Review's "Loan to me" now keeps the payment as money in with the Debt and loan category, the same way lender loans are saved, so Activity shows it as "Loan" and it is never counted as income. Before this, the answer saved it as a neutral transfer that Activity labelled "Loan repayment". Owner decision, 19 December 2026. Transaction Details' category picker is unchanged, and rows saved earlier are not rewritten. Phone verification pending.

_19 December 2026 · Redesign v2 Review, one question at a time #835_

Home's Review button opens a new Review screen: progress segments, one transaction card, one question and large answer tiles. Money in asks "What is this money?" with Income, Loan to me and My own money; spending asks "What was this for?" with likely category tiles and More. "Not sure, ask me later" saves nothing. Every answer uses an existing save step: category writes and per-sender learning now run through one shared helper used by both Review and Transaction Details, with the same memory dialog and the same own-transfer confirmation. Unclassified money still never counts as income without an answer. "Paying me back" follows in its own PR (owner decision, 19 December 2026). Identity, duplicate and account checks stay in Activity. Phone verification pending.

_19 December 2026 · Home week bars respect hidden balances #833_

When balances are hidden on Home, the This week bars now all show the same placeholder height and the screen reader says daily spending is hidden, so the chart no longer reveals which days had more spending (Redmi audit PTA-08). Shown balances draw the bars as before. No change to how spending is counted or stored. Phone verification pending.

_18 December 2026 · Secondary screen presentation #831_

Salary setup and receipt, Paycheck and payroll forms, the shared goals/bills editor, Profile banners and Settings use shared v2 shapes, tiles and type. Large system fonts use one column for paycheck metrics. Date selection and salary/payroll removal dialogs use shared corner tokens. No change to payroll arithmetic, salary eligibility, saving, deletion, security or navigation. Transaction Details and Review remain outside this pass. Physical phone checks pending.

_18 December 2026 · Redesign v2 Statement Import #829_

Statement Import uses the v2 title, shared icon tiles, clear account/date/document/review sections and more readable source evidence and CSV selection cards. All source evidence, amounts, password protection, consent, file picker routes, assurance levels, import and archive writes remain unchanged. No change to statement admission or support. Phone verification pending.

_18 December 2026 · Redesign v2 Activity #827_

Activity has Week, Month and Year controls, with the historical month chooser and pay cycle retained. The spending card reads the same fee-inclusive canonical Activity projection. Its comparison uses full prior-period recorded outflow, with cumulative points read from canonical sub-period snapshots; the line is omitted when unavailable. Income and review shortcuts, category chips, and grouped transaction rows use existing filters and read-only state. Daily net remains explicitly labelled as all recorded activity, not the filtered-row subtotal. No parsing, ledger writes, permissions, storage or security changes. Phone verification pending.

_18 December 2026 · Redesign v2 Accounts deck #825

Accounts now show as a stack of provider-tinted wallet cards (M-Pesa, bank, M-Shwari) as in the approved design. The front card shows its details; tap a card behind it to bring it forward; tap the front card to open the account (M-Pesa still expands to its savings branches). Balances, "Est." marking, Add balance and hide-balances behave as before; an unknown balance shows "Unknown", never a guess. Phone verification pending. Activity screen redesign is not done yet.

_18 December 2026 · Redesign v2 Home layout #823

Home now follows the approved design: a greeting header (initial avatar, date, "Habari" plus your first name from Personal details, notification bell); a "Safe to spend" hero with days to payday, a day track, Per day and Bills ahead; four action tiles (Add, Review with a count badge, Budgets, Insights); This week beside Coming up; and a shorter Recent list. The hero uses the pay-cycle figures the Plan screen already shows (available after commitments, safe today, remaining commitments, estimated days); no new calculation. Until a pay cycle has an estimated length, Home keeps the old balance hero. Accounts, Debts, month snapshot and wellness are unchanged and sit below Recent. Goals is no longer a Home shortcut (it stays on Plan). Phone verification pending.

_18 December 2026 · Redesign v2 screens #821

Home shortcuts are rounded tiles, the review banner and Coming up card use the shared card radius and tokens, and Savings goals show progress rings instead of flat bars. The confirmed-salary and pay-cycle cards are solid deep green with a lime amount, no gradients. Figures and tap targets are unchanged. Still old: Statement Import, goal editor, dialogs, Review cards, Activity curve. Phone verification pending.

_21 December 2026: dark first-run profile setup (#848)_

The profile screen now groups identity, app lock and financial SMS on the same dark palette as the welcome. The checkbox remains unchecked and separate from Android permission. Field validation, PIN masking and storage, verified consent, account confirmation, and the next setup step are unchanged. Phone acceptance pending.

_17 December 2026 · Redesign v2 polish #819_

Everyone moves once to the Lime & Night palette (a later manual choice in Appearance is kept). The Insights ring legend names the grouped remainder "Everything else", gives each slice its own colour and fits the centre amount. Home recent activity shows readable category names. Switches share one clearly visible style. The skyline and Nairobi photo artwork are removed from the Reports header, profile cover and wellness card, and Paycheck panels are flat cards. Still old: Statement Import, Salary, Savings goals and the goal editor, dialogs, and the Home shortcuts and banner. Phone verification pending.

_17 December 2026 · Redesign v2 first run and lock #817_

The first-run welcome and splash are now dark with a lime ring motif instead of the café photo (the photo file is removed). The lock keypad uses round keys and slightly larger PIN dots. PIN entry, biometric, recovery and screen-capture protection are unchanged.

_17 December 2026 · Redesign v2 Plan and Wallets #815_

Plan shows Budget and Savings goals as progress rings (red when over the limit), upcoming bills as cards with category tiles, and drops the decorative artwork on the money card. Accounts shows each account on its own rounded card. All figures and tap targets are unchanged.

_17 December 2026 · Redesign v2 charts #813_

Home shows a seven-day "Spent this week" strip (recorded expenses per day, today highlighted, hidden with the balance mask). Insights shows the top spending categories as a ring with a legend. Both read the same trusted Activity entries as before; excluded and unresolved-duplicate rows are left out. The Activity spending-curve header is not part of this change.

_17 December 2026 · Redesign v2 category tiles #811_

Activity and Home recent rows show categories as v2 pastel tiles with a near-black icon in both modes. Amount colours, labels and totals are unchanged. Phone verification pending.

_17 December 2026 · Redesign v2 hero #809_

The balance hero on Home and Accounts uses the v2 card: near-black with a lime amount in light mode, lime with dark text in dark mode, the caption in a chip. Same figures and labels; the hide toggle and breakdown are unchanged. Phone verification pending.

_17 December 2026 · Redesign v2 navigation #807_

Owner-approved v2 navigation: a floating bar with Home, Activity, a central Add button, Plan and Accounts. Add opens the existing Add & tools sheet. Profile moves from the bar to a round button in the Home, Plan and Accounts headers. No money or storage change. Phone verification pending.

_17 December 2026 · Redesign v2 foundation #805_

Owner-approved v2 look, step one: the default palette is now Lime & Night (near-black ink, lime accent), dark mode uses the v2 near-black surfaces with a lime primary, Plus Jakarta Sans is bundled, and corners are rounder. Saved palettes are kept. No money, storage or navigation change. Phone verification pending.

_17 December 2026 · #800_

Treat explicit merchant acknowledgements as non-posting. Attach display evidence only for a unique trusted wallet and bank pair with matching provider, full reference, minor units and till within a 30 minute inbox search. Display depends on #802. Existing conflicts and manual choices stay untouched. Phone verification pending.

_17 December 2026 · #799_

Show the merchant before the separate ‘for account’ clause on payment rows in Home, Activity and details. Keep stored names, references and categories intact. Phone verification pending.

_17 December 2026 · #801_

Match explicit category memory across ordinary and zero-width word spacing. Do not collapse conflicting masked phone identifiers into a name match. No fuzzy spelling match or automatic debt. The specific phone example remains unverified. Phone verification pending.

_16 December 2026 · Lender evidence #797_

The coordinated import path holds new, ambiguous Branch wallet payments and receipts and the unnamed repayment shape for review. (Since 31 December 2026 the unnamed repayment is an M-Shwari repayment; see the top.) Explicit M-Shwari evidence and known Fuliza events retain their existing paths. Preserve the reported wallet amounts and charges. No estimate of excise duty or link by amount alone. Existing postings are not retroactively repaired. Test duplicate import, manual corrections and wallet balances on device. This is separate from #795, which tests the interpreter.

_15 December 2026 · Phone review #792_

Split bill uses fixed side insets and keyboard padding. Other receivable dialogs retain their original sizing. Device acceptance pending.

_15 December 2026 · Phone review #791_

The same saved palette control stays visible in both display modes. This does not change the saved theme or force a mode switch. Device acceptance pending.

_15 December 2026 · Phone review #786_

Home opens a Money wellness overview with check coverage, local evidence and separate destinations. Better money habits uses the current review queue and existing notification settings. No attendance tracking, invented streaks or new alarm schedule. Device acceptance pending.

_15 December 2026 · Phone review #785_

Reports uses the existing expense and fee projection in a skyline header. Category detail preserves the period, reconciliation notes and review actions. The trend retains its original buckets, not a simulated cumulative comparison. PDF and paycheck remain available. Device acceptance pending.

_15 December 2026 · Phone review #780_

Transaction details now checks whether a recipient resolves before offering shared memory. Unresolved, self and account identities retain a one-payment option. Preview is read-only. New learning rules, history repair and undo work are separate. Device acceptance pending.

_15 December 2026 · Phone review #779_

Home reads balances and Activity together under the existing ingestion monitor. Superseded loads retry before publishing. This covers a race, not every cause of an older balance. Check same-minute observations and missing parser evidence separately. Device acceptance pending.

_15 December 2026 · Phone review #781_

Plan’s payday and balance prompts open the same editor. Switching prompts keeps the current draft. Input requirements and the save path are unchanged. Device acceptance pending.

_15 December 2026 · Phone review #789_

Accounts connects the existing debt navigation callback beside Investments. Archive and portfolio screens are unchanged. Device acceptance pending.

_Phone feedback, 15 December 2026, #777_

Home keeps the Reports shortcut and combines the month selector, spending and optional guidance. Wellness uses the current evaluated state. Accounts groups archive and restore behind Manage balances. Profile owns Appearance, backup and security. More settings opens notifications, privacy, sorting and support. Bills and goals share a keyboard-aware editor and empty state. Salary uses source before receipt. No ledger or permission changes. Check compact widths, both themes, 200% text, keyboard and edit flows on device. See #772 for release evidence.

_Engineering rules enforced on every PR (15 December 2026):_
Owner decision (15 Dec): every change must follow `docs/ENGINEERING_RULES.md`. `AGENTS.md` now says so first, the PR template carries the checklist, and a new *PR rules* workflow (`tools/pr_rules_check.py`, unit-tested) fails PRs that are missing the required sections, add money/date/error shortcuts, add permissions, change app code without tests or a CURRENT_STATE entry, or raise the database version without a backup-compatibility entry. Only lines a PR adds are checked.

_Phase 2 capture and replay (15 December 2026)_

Catch-up resumes after silent listener stops within the existing 14-day cap. Longer unscanned intervals stay visible in Financial notifications. Incomplete approved batches stop before checkpointing. Notification retries remain eligible after errors. See [handover](docs/DEVELOPMENT_HANDOVER.md) and #772 for build and phone evidence.

_Phase 1 financial accuracy (15 December 2026)_

See [development handover](docs/DEVELOPMENT_HANDOVER.md) and #772 for evidence and next actions. Reports now shows expenses plus fees, with separate reconciliation for cash movement, transfers, investments and unresolved credits. Investment purchases are separated in the common period calculation. Active comparisons use matched cutoffs. Device acceptance remains pending.

_Ivory refinement (14 December 2026, phone acceptance pending)_

Home previews two groups and links to the full list. Home, Accounts, Activity and Plan share balance masking for overview amounts. This is a display choice, not a lock on transaction or detail pages. Accounts lists recorded evidence and excluded estimates in its breakdown. Plan filters by local due date and opens the existing bill editor. Profile uses the verified backup timestamp, current palette and installed version. Money wellness moved to Home. Default Sage uses flat ivory and local vector art. No ledger, permission or backup-format changes.

_Six-screen Sage refresh (14 December 2026, pending CI and device acceptance)_

Home opens the existing manual entry sheet and can mask recorded balances. Activity shows its existing expense measure plus the ledger fee line once, with the annual ticker under filters. Confirmed investment purchases remain separate from Activity expenses. Plan surfaces upcoming bills before setup. Accounts keeps estimate and visibility rules. Profile has direct security, backup and appearance routes. Transaction references start concealed. No changes to posting, permission or storage rules.


**Appearance update (14 December 2026).** Light remains the default. Profile > Appearance now enables the existing dark palette and lets people hide optional Home sections. Cold loads use placeholders, and tab selection uses Android haptic settings. Earlier light-only notes below describe older builds. Device acceptance is pending.

_Unclassified received money shown on Activity (14 December 2026; Android CI and phone acceptance pending):_
Owner decision (14 Dec): received money whose origin is not yet confirmed stays out of Money in, but is now shown beside it. The Activity month card adds "+KES … not yet classified" under Money in, and the rolling This year / This month / Today strip adds a "Not yet classified" figure, so Money in, Money out and Net visibly add up. Income recognition rules, Net and all stored data are unchanged.
_Safe on-screen error messages (13 December 2026; Android CI pending):_
34 save/import/restore error paths across 22 screens now pass caught errors through `domain.model.UserFacingError`. Validation messages written for people are still shown. SQLite, platform and parse errors (table names, SQL, file paths, "Failed requirement.") are replaced by each screen's existing fallback text. No saving, import or restore behaviour changed.
_Lock screen hardening (13 December 2026; Android CI and phone acceptance pending):_
Biometric unlock, the Settings biometric toggle and backup-restore confirmation now share `security.StrongBiometrics`: on Android 11+ only strong (Class 3) biometrics are offered, so phones whose only biometric is a weaker face unlock use the app PIN or phone lock instead. On Android 13+ the recent-apps preview no longer shows a snapshot of PesaTrack. Deliberate screenshots of unlocked screens remain allowed as before. PIN rules, lockout timing and stored data are unchanged.
_Strict typed-amount reading (13 December 2026; Android CI and phone acceptance pending):_
Budget, Home cash/balance, salary, saving-goal, money-until-salary, onboarding salary and Money setup amount fields now read input through one rule, `domain.model.KesMoneyInput`. Negative signs (except an overdrawn spendable balance), exponents such as `1e3`, spaces, currency words and a third decimal place are refused with the field's existing error instead of being guessed or rounded. Commas are treated as display grouping. Saved amounts, statement and SMS parsing are unchanged.
_Unified money display (13 December 2026; Android CI and phone acceptance pending):_
Every screen, notification, PDF report and diagnostic now formats Kenyan shillings through one function, `domain.model.KesMoneyFormat`. Whole amounts show no decimals (`KES 1,500`); any cents always show two places (`KES 1,234.50`); negatives read `-KES 50`; separators no longer follow the phone language. Plan, onboarding and the funding-gap card no longer round to whole shillings, voice planning no longer drops cents, Bills no longer says `KSh`, and Statements no longer shows `KES 2.5`. Activity's subtotal mode keeps `.00` so parts visibly add up. Stored amounts, calculations and classifications are unchanged; only display text changed. The on-demand UI guard also reports new one-off money formatting.
_Backup restore survives future database upgrades (13 December 2026; Android CI pending):_
Restoring a backup from database schema 34–40 no longer depends on a hard-coded `currentSchema == 41` check. `BackupSchemaCompatibility` now records the tables each schema version added and upgrades any supported older backup to the current schema. A new JVM test fails if `PesaTrackDatabase.DATABASE_VERSION` is raised without describing the new version, so the next schema bump cannot silently make existing backups unrestorable. Backup format, encryption and restore behaviour for current backups are unchanged. Real-device restore of an older backup is still not verified.

_Selectable light themes (29 November 2026; Android CI and phone acceptance pending):_
Settings > Appearance offers Sage & Ivory (default), Coffee & Cream, Rose & Blush, Ocean & Mist and Plum & Lilac. The choice persists locally and updates shared Compose theme tokens, card surfaces, gradients and in-app mark without a restart. The launcher remains the permanent brand. Semantic income, outgoing, transfer and warning colors, artwork, financial records and calculations are unchanged. Dark mode remains deferred.

_Sage light theme follow-up (29 November 2026; Android CI and device acceptance pending):_
Money Wellness now uses a white card with sage controls; the Profile identity cover remains unchanged. Home, Activity, Plan, Accounts and Investments use lightweight shared sage artwork backgrounds with existing transparent financial illustrations, replacing the obsolete brown banners. Home, Activity, Plan and Accounts header styling uses the shared sage/ivory treatment. Navigation, Android launcher, report branding and notification silhouette share the approved three-part P geometry. Main heading styles use shared sans-serif typography. Existing financial figures, classifications, interactions, data, permissions and release signing are unchanged.

_Approved transaction detail artwork (28 November 2026; proposed, phone acceptance pending):_
The transaction screen follows the owner-approved centered grocery illustration, cream canvas with sage/yellow upper gradients, compact fact rows and pill-shaped Change category / Split bill actions. Spending comparisons reuse the canonical category projection of recorded expenses; unknown locations are explicitly not recorded. The source is shown instead of inferring a payment method. Existing category corrections, receipt and debt links, saved category splits and collapsible details remain accessible. Groceries and produce retain their illustration; other built-in categories use individual compact illustrations. Receipt and split bill screens are unchanged. PR #722 overlaps this screen and must not overwrite this approved design.

_Transaction detail sage preview (28 November 2026; Android CI and phone review pending):_
Transaction Details now has a localized sage/warm-gold summary with source-backed facts, a dedicated receipt and annotation page, and the existing shared-bill flow exposed for eligible payments. Original message, linked evidence, merchant history and additional facts remain collapsible below the summary. No itemized receipt, payment requests, or financial data is invented; saved category splits, consent, debt eligibility and existing stores remain unchanged. Overlapping PR #722 must be reconciled before merging either design.

_Activity attention-card visual refinement (26 November 2026; phone review pending):_
The unresolved-credit and pending-review notices retain their shared horizontal
swipe slot, but now use the borderless Financial Insights card surface, copper
insight icon, three-level type hierarchy and compact copy in both light and dark
themes. The page counter and swipe instruction are no longer displayed. The
Month/Pay cycle controls are visually 40 dp tall while retaining a 48 dp touch
area. The notice disappears altogether once neither unresolved credit nor
pending review attention remains. The existing destination callbacks and all
ledger amounts/classifications are unchanged.


_Debt and Accounts dark-theme readability (26 November 2026; Android CI and phone acceptance pending):_
Debt overview lender cards, personal receivable summaries, individual lender history,
and their buttons/icons now select readable coffee-black surfaces and text from the
active app theme in dark mode. Light-mode card colours and the existing layout stay
unchanged. Lender event rows use a faint brown divider on the dark canvas.
The local receivable-history name/phone search has an extra SQL closing bracket
removed; a synthetic SQLite regression covers name, phone, source/date filters
and literal wildcard input. Search failures no longer display raw SQL to the user.
On Accounts, M-Pesa savings branches start collapsed, can be expanded manually,
and Add account has a more squared outline. Open PR #722 also proposes the
M-Pesa collapsed default; reconcile that overlap if PR #722 is merged later.
No debt amounts, accounting classifications, persisted transactions, backup
format, permissions, signing or release workflow have been changed. Real-device
theme contrast, accessibility, and the full Find payments journey remain to be
verified after Android CI.

_Activity attention navigation (26 November 2026; Android CI and phone verification pending):_
The unresolved-credit notice now opens a period-specific list of receipts still
classified as unresolved by the existing income-recognition policy. Tapping an
entry continues to use the existing transaction-details correction flow; no
credit is automatically promoted into Money in. The separate Home review dialog
was removed and Activity now presents unresolved credits and pending review
attention in one swipeable notice slot. The redundant Transactions / All activity
heading was removed. This is a presentation-only change; the calculation of
income, balances, review decisions and stored transactions remains unchanged.


_Income recognition evidence projection (22 November 2026; Android CI and phone verification pending):_
Activity's Money in summary now uses a read-only recognition check over the
existing canonical ledger. A user-confirmed income entry, or a referenced
provider receipt with an independently established Income category and known
receiving account, can count as genuine income. Generic deposits, unclassified
receipts, unresolved origins, loan principal, refunds and owned transfers
cannot silently become earnings. Activity gives a compact, tappable notice for
unresolved incoming credits. The same policy filters pay-cycle additional
income and removes linked receivable repayment principal; Home and Reports
continue reading Activity's shared summary. Its
unresolved-credit totals and Money In row selection also deduct explicitly
linked personal-loan principal. The pay-cycle Income filter uses those same
confirmed row IDs. Archived but explicitly owned receiving accounts retain
their historical income evidence while being excluded from new statement
admission. Pay-cycle carryover projections refresh when recognition ownership
or repayment evidence changes, including for existing installations.
Historical transaction rows,
source provenance, account balances, recorded cash-flow net, ownership
decisions, existing duplicate/mirror handling, dates and backup schema are
not rewritten. This does **not** auto-post salary from Equity or other bank
statements: N2 still HOLDs statement-derived posting and assurance promotion,
with R1/T1 acceptance outstanding. Full money-graph and FX reconciliation
remain separately gated and owned by the Statements reconciliation work.

_Second retired UI and asset cleanup (22 November 2026; Android CI and Redmi acceptance pending):_
The uncalled concept Bills/Goals/account-detail pages, former Activity 3 and
reference summary cards, unused onboarding preview/permission/salary/savings
pages and one orphaned onboarding illustration were removed after a fresh
call-site audit of main. Active Activity KES formatting, permission checks and
the current welcome/lock/splash journeys remain. Source and security contract
checks pass; Android CI is the pending compilation and regression gate because
Gradle 9.5 cannot be fetched locally. Release shrinking and the offline Python
PDF runtime remain untouched pending measured APK analysis.

_Daily returning-user splash refresh (22 November 2026; Android CI and device review pending):_
Cold launches for existing users now display the actual PesaTrack copper Home mark
on a single full-black canvas with a brief peach trace and compact serif wordmark.
The Android launch window is dark to prevent a white pre-Compose flash. The
native backup-recovery blocker explicitly paints a light background and dark
text so its retry guidance remains readable before Compose loads.
The current first-run café splash and onboarding route are unchanged. This does
not modify Home, financial data, notification timing, PIN authentication,
backup, permissions or signed updates. The separate lock-screen presentation
change is in PR #709; Redmi animation/contrast review is still pending.

_Daily PIN keypad redesign (22 November 2026; Android CI and phone acceptance pending):_
The returning-user lock screen is a uniform coffee-black surface with the
current PesaTrack mark, compact welcome heading, masked PIN indicator dots,
an on-screen numeric keypad, a fingerprint shortcut where supported and a
plain Forgot PIN? phone-credential recovery action. The normal entry has no
system keyboard, Unlock button or keyboard Done fallback. An optional phone-
keyboard entry allows existing PINs with non-ASCII numerals to unlock without
changing their saved hash. A brief
spinner and errors remain on the lock screen, with no change to underlying
protected data. PINs verify automatically at their recorded 4–8 digit length;
older PINs without that metadata are checked across candidate lengths as one
rate-limited attempt and persist their length on success. Existing PIN hashes,
cooldown and device-credential recovery remain intact. No Home review card,
financial data or permissions changed. Real-device appearance and unlocks are
not yet verified.

_Retired Home UI and temporary loading-shell cleanup (22 November 2026; Android CI and Redmi acceptance pending):_
On a first financial read, Home, Activity and Plan keep the current themed
background without displaying the retired greeting, full-page loading message
or spinner. Genuine read errors still offer a Retry action; a successful
refresh continues to use the existing ledger-revision caches and the approved
coffee/cream screens. This is a temporary quiet first-load state until the
owner approves a new loading treatment.
Unused former Home B, reference, monochrome and overview screen compositions
were removed. Their still-used Statements/Plan/Activity colour helpers,
upcoming-bill model, investment observation dialog and bill amount pill were
preserved in smaller files. An Android test targeting the removed reference
screen was retired. No financial classification, stored records, navigation,
settings, theme choices, permissions, backup, signing or release configuration
was changed. A Redmi visual pass is still needed to check first load and
warm-switch behaviour, and the full Android build is not yet verified.

_Notification inbox design (22 November 2026; Android CI and Redmi visual check pending):_
The Home bell opens the approved coffee-black Notifications layout with a compact
back/title/unread-count header, a settings and mark-all-read overflow, All updates /
Needs review / Reminders filters, and the existing five-tab bottom bar. Actual
unread Activity review notices may appear once in a featured attention card;
closing that card leaves the unread notice accessible as a normal dated row.
Other delivered reminders use date-grouped borderless rows with subtle dividers,
timeline markers and unread indicators.
The light theme uses the same shared color system. No synthetic notices or money
figures are created; local delivery history, read persistence, navigation and
notification permissions remain unchanged. Android 7 visual behavior and phone
acceptance are not yet verified.

_Historical own-account transfer repair (22 November 2026; Android CI and Redmi verification pending):_
The local SMS replay now recognizes an interpreted bank-origin "Send Money"
payment as a transfer when its full destination phone matches a uniquely
confirmed owned wallet and the recipient name does not contradict the profile.
The change is provider-neutral; other people's payments, name-only matches,
unconfirmed or ambiguous accounts and user-classified rows remain untouched.
Replaying the original message can update the existing ledger row without
adding its principal to expenses. Old pending bank-to-wallet events without
stored recipient identity no longer auto-apply solely because two institutions
were selected. No schema, permissions or statement-import behaviour changed.
Existing October totals still require a signed update, successful local SMS
repair and direct on-device inspection; the screenshot alone does not verify
which specific row is a self-transfer.

_Lock, notification and Activity follow-up (22 November 2026; phone acceptance pending):_
Returning users skip the passive café splash while first-run onboarding remains.
The lock screen verifies completed PIN entry without an Unlock button; fingerprint
is a small icon and Forgot PIN? invokes existing device-lock recovery. Stored PIN
lengths enable automatic completion without weakening failed-attempt lockouts;
older PINs originally required keyboard Done for their first post-update unlock,
but the correction above removes that requirement. A successful entry stores its
length for future automatic entry. Underlying app content is
masked while the secure Android lock dialog is visible. Home's bell opens a
local-only inbox of up to forty new delivered reminders, with unread counts,
mark-as-read and relevant page links, not raw financial messages. Older alerts
cannot be retroactively recovered. Within-day Activity row dividers are more
visible without changing the ledger or daily net. CI and Redmi acceptance pending.

_Small UI and reminder polish (21 November 2026; Redmi visual acceptance pending):_
Plan's Planning status has no decorative border. Home no longer displays an
inline balance-review notice; eligible missing balances can generate a quiet,
permission-aware phone notification linked to Accounts when the Account & data
review setting is enabled. It follows quiet hours, the shared daily reminder
limit and the latest completed ledger revision. The original archive/restore
action remains available under Accounts → Manage balance totals. Activity
transaction rows no longer show fee badges, but recorded fees still count in
the ledger and daily net totals remain. The bank-picker brand is compact, and
the café welcome photo no longer overlays a redundant logo and wordmark. No
accounting, data migration, app identity or release-signing behavior is changed.

_Compact dark first-run onboarding (21 November 2026; Android CI and Redmi acceptance pending):_
The app now has an approved full-screen café splash with no overlaid brand mark,
one required offline form for name, Kenyan M-PESA phone, PIN confirmation
and SMS disclosure, followed by the Android READ_SMS prompt. It imports available
financial SMS by default and shows a full-black indeterminate progress ring
around a receipt-and-coin icon with honest phase descriptions, not a progress
card. Android may then show the ordinary optional notification runtime prompt.
A borderless dark institution picker surfaces the five strongest transaction-
evidenced suggestions, lets users search other supported institutions, and
requires an explicit account choice before opening Home. A name does not
prove ownership; the profile phone becomes an M-PESA identifier only after
explicit M-PESA selection. No online registration, date wizard, welcome
carousel, or final completion page is part of this route. Denied SMS access
leaves manual institution search available. Existing backup restoration,
financial rules, PIN hashing and schema remain unchanged. Android compile/CI,
physical-device contrast and permission acceptance are still unverified;
instrumentation is deliberately not run.

_Activity review/ticker/fee follow-up (#698, 20 November 2026; Android CI and Redmi acceptance pending):_
The permanent Activity `need review` banner is removed. On Home entry after
PIN unlock, a coffee/cream modal asks about outstanding local financial review
items with **Review now** (the existing Activity attention queue) or **Not now**.
It is offered at most once per device-local day for the same pending count,
and may reappear that day if the count increases. No notification permission,
server call, analytics or review decision is created by the prompt. The three
main Activity filters have 32dp visible surfaces within 48dp touch targets.
The Year/Month/Today summary keeps one label for 40 seconds while its actual
ledger amounts slide slowly to the Net amount, fade and restart. Under outgoing
amounts, a positive recorded fee still shows its actual amount in muted rose;
without fee evidence, a small `Fee —` chip honestly marks it unavailable.
Money classifications, balances, stored transactions and backups are unchanged.
CI, ticker motion and actual Redmi visual acceptance are not yet verified.

_Activity payment-context polish (#695, 20 November 2026; Android CI and phone acceptance pending):_
The approved Activity layout is retained. Transaction subtitles now show a compact
payment-method chip only when the stored type or explicit Paybill/Pochi/bank-to-wallet
wording supports it, followed by category and time (date stays in the day heading).
Recorded positive transaction fees appear in a soft rose chip beside the amount;
missing or zero fees never display an invented charge. Month / Pay cycle and the
three main Activity filters use more rectangular existing theme shapes. A slim,
slowly rotating This year / This month / Today strip below the filters reads
canonical local-ledger summary values for each calendar range. It does not alter
the approved monthly expense hero, daily net, balance, transactions, financial
classification, storage, permissions, signing or navigation. Device layout and
timing remain unverified; no emulator/instrumentation execution is requested.

_Borderless surface and review readability pass (20 November 2026; GitHub CI and phone acceptance pending):_
The active Settings and Profile grouped lists, Accounts and investments sections,
account details, Plan overview, and statement landing remove decorative outer
card strokes while using a shared faint divider alpha for list separation.
Activity's review queue now shows a single compact, individually actionable list,
including each review group's amount and most recent date, instead of tall
repeated cards. Home balance-review notices have an account-specific compact
heading, wallet icon, Add/Update balance and unchanged archive/dismiss menu.
Functional controls keep focus/selection outlines. The screen composition and
existing financial, review, archive, navigation, storage and signed release
behaviors remain unchanged. Source UI contracts run locally, with Android CI
and real-device light/dark checks still required before declaring visual acceptance.

_Batch 1 UI clarity pass (19 November 2026; GitHub CI and Redmi acceptance pending):_
Savings goals now use their own compact fixed back/title/New goal header rather than
stacking below the Plan header. Featured goals use light/dark theme surfaces, and
unlabelled milestone circles and the voice-add entry are removed. Goal editing
shortens explanatory copy, makes the optional deadline switch visible when off,
and displays grouped KES amounts without changing stored input or parsing.
The same grouping display is reused by the common salary, budget, payroll and
manual-money entries. Budget category selection opens in a compact two-column
bottom sheet. Profile Appearance offers System/Light/Dark choices directly and
no longer shows a decorative app preview; photo editing has one camera action.
Statements show match review only when unresolved candidates exist. Reports and
Home balance notices use shorter plain-English copy. Transaction detail
accordions now share one grouped surface while retaining their evidence,
history, receipt and facts actions. No financial classification, matching rule,
stored savings goal, schema, permissions, backup, signing or app ID is changed.
Bank sub-account auto-identification remains a separately scoped evidence-backed
feature; no automatic savings account guesses were added here. Instrumentation
and emulator tests were not requested; real-device layout/accessibility checks
remain necessary after CI.

_Compact-overview Activity dark-mode layout (18 November 2026; Android CI and Redmi acceptance pending):_
The owner supplied the approved dark Activity mockup and requested one addition:
a right-aligned trusted daily **Net** amount beside every date heading. Activity
now owns its small marked title, on-demand search/filter actions, Month / Pay cycle
pills, and period selector rather than repeating Home's tall centered brand header.
Its photo-backed expense card is compact, with Money in and recorded Balance / Partial
balance footer metrics. A slim conditional review link and Transactions / All
activity reset replace the bulky review and Recent activity / See all treatments.
Three primary filters keep transactions visible sooner; search, Transfers/Review/repayment
advanced filters, review actions and paging remain available. Existing shared
dark/light coffee and cream tokens distinguish date/transaction surfaces.
The trusted complete-ledger net calculation, exclusion of owned transfers,
cash-flow classifications, recorded balances, user decisions, offline data,
schema, backup, permissions, signing and five-tab navigation are unchanged.
Local Gradle is blocked by the distribution download; exact-head GitHub CI,
accessibility/contrast checks and real-device visual acceptance are pending.

_App-wide premium coffee-black dark-mode completion pass (17 November 2026; CI and real-phone acceptance pending):_
The selected dark theme is being applied to reachable Home balance-review notices,
Activity, Plan, budget and bill components, investment and account-detail cards,
transaction details, Profile, Settings, Appearance, help and money-habits surfaces.
The default continues to follow Android appearance with saved Light/Dark overrides.
Shared surfaces now use the active Compose colour scheme; photo-backed money and
Nairobi artwork remains intact. The approved cream/coffee light design is preserved.
No financial calculation, ledger posting, message ingestion, permission, backup,
accounting classification or navigation behavior is intentionally changed.
Android CLI, lint, contrast review and device-wide visual acceptance are required
before claiming every screen has passed, particularly rarely visited dialogs and
screen-specific charts. Instrumentation and emulator tests are deliberately skipped.

_Reports & Insights cream redesign (16 November 2026; CI/device acceptance pending):_
The Reports page now uses a centred title and stemless back chevron, plain
date selector, compact single spending summary, contextual comparison and
an axis-labelled trend chart. A high-Other-category prompt opens the existing
read-only review flow. Annual accounting, category totals, Paycheck Analysis
and offline PDF export remain connected. This is UI-only: trusted Activity
financial projections, source isolation, database and permissions are unchanged.
Emulator/instrumentation were not run; Redmi visual acceptance is outstanding.

_Category icon colour and menu spacing refresh (16 November 2026; Android CI and device review pending):_
Category selection and Activity now share one icon/colour mapping, including distinct
Wi-Fi, family, fees, debt, savings and investment symbols. Activity retains its
neutral cream icon tiles and transaction layout; only the pictogram is coloured.
Profile's workspace/Settings entry and the Settings hub use roomier list rows
and existing cream/coffee design tokens. This is a visual-only change: no
financial rules, transaction meanings, permissions, dependencies or navigation
are changed. No instrumentation tests are requested; Redmi approval remains manual.

_Profile workspace and compact finance UI update (13 November 2026; CI and phone acceptance pending):_
The approved Profile landing now places Money Wellness above a vertical workspace
for Statements, Import statements, Reports and Pay cycle, followed by a Settings
entry. The old More landing navigates to Profile and the app shell no longer
opens a hamburger drawer. Profile's cover overflow menu edits personal details
and images. Plan shows the spendable hero ahead of the week strip with a
plain month selector. Home uses one available-money hero without a carousel or
accounts CTA. Home account-balance notices are derived from all provisional
accounts rather than only the first one. Income/outgoings/transfers have
consistent green/red/blue semantic tints on the relevant recent activity rows.
No ledger, balance authority, import, database, backup or signing changes are
intended. Physical Redmi acceptance is still required.


_Premium first-launch visual refresh (13 November 2026; GitHub CI pending):_
The splash and welcome screens now share the approved cream/coffee/subtle-green
visual language and reuse locally packaged Nairobi and wallet imagery. The
welcome presents two short benefits with real Compose buttons and preserves the
existing permission and setup flow. No sample account balances are displayed
as live data. This is an offline UI change; no new permissions, dependencies,
ledger, backups or signing changes. Physical Redmi visual acceptance is pending.

_Shopping Lists retirement (13 November 2026; CI pending):_
The owner requested complete removal of monthly shopping lists, image OCR, Gemini
Nano, item suggestions and shopping history. The feature's Plan route, code,
tests and dedicated dependencies have been removed. Existing on-device legacy
preferences and old encrypted backups are not erased by the update. No ledger,
account, bill or goal data is changed. Android CI and phone acceptance pending.

_Investment review corrections (11 November 2026; CI pending):_
Investment replay now recognises the legacy `instrument:OF_SCOM` identity from older "bought 55 of SCOM shares" parsing as equivalent to `instrument:SCOM`, including reference-based matches and message-fingerprint event keys. Existing position rows for those aliases are grouped for display without deleting or rewriting historical events. The submitted-order metric reads a full-table count, rather than counting only the 30 most recent history entries. Added pure unit regressions for identity aliases and labels. Android CI and installed-phone replay remain unverified.

_Investment portfolio visual redesign (10 November 2026; Android CI pending):_
The Accounts Investments page uses the approved warm coffee-and-cream style with a locally bundled money-growth seedling hero and locally bundled Safaricom, Kenya Power and Ziidi marks for safely recognised labels. Unknown instruments keep a neutral ticker fallback. Confirmed observed units and local investment-event history are shown separately from submitted orders. Portfolio value and cost remain unavailable rather than guessed; dividend, IPO allotment, manual investment entry and investment-specific statement imports still need dedicated evidence and flows. No changes to financial postings, schema, account balance totals, navigation or remote access. Physical-phone layout acceptance remains the owner's manual check.

_Offline investment parsing and network lockdown (10 November 2026; verification pending):_
Accounts keeps displaying observed net investment units from confirmed executions, without inventing a current market valuation. The semantic parser now accepts Ziidi-style "bought 55 of SCOM shares" confirmations in addition to previous wording. Submitted orders and IPO payment/application messages do not establish confirmed holdings. Online merchant lookups are disabled even for persisted old jobs; the app no longer declares internet permission and the privacy screen no longer offers the online toggle. The existing ledger, accounting classifications and backup schema remain unchanged. JVM tests, merged manifest, CI and phone behaviour are not yet verified.
_Partial recorded balances and Home account notice (11 November 2026):_
Home and Plan show spendable money from usable recorded account balances after
unpaid bills and identify partial coverage. They retain the 14-day freshness
limit. Activity shows the recorded subtotal at the selected period boundary
and labels partial coverage. Estimates and accounts without evidence add no
amount. With no usable balance, the amount stays unavailable.

Home offers Add balance and a menu to dismiss the notice or archive an
individual account from current balance totals. Accounts provides Restore.
The archive is a local presentation preference and leaves account ownership,
transactions, transfer review decisions and past Activity calendar months intact.
Physical-phone acceptance remains pending.

_Smart financial foreground refresh (10 November 2026; CI and phone acceptance pending):_
The first app foreground after an APK version change invalidates cached
financial screen reads. Returning after at least five minutes also triggers a
lightweight re-read; rapid tab switching or short background visits preserve
the existing cache. This is a presentation refresh only: actual transaction,
balance and review changes still use the existing ledger-change events and
SMS catch-up. The refreshed display cannot obtain absent bank balances or
invent salary, expenses, transfers or account evidence. Plan's existing
attention control explains why spendable money can remain unavailable. No new
permission, network use, database migration or loss of local history is
introduced. Device upgrade, lifecycle timing and financial accuracy still need
physical-phone verification.

_Profile editorial Nairobi redesign and compact-card follow-up (10 November 2026; CI and phone acceptance pending):_
The private Profile landing screen follows the approved photo-led layout: a
locally bundled Nairobi cover appears until the user selects their own image,
and the avatar uses the saved profile photo, chosen symbol or a name initial
("J" when no profile name exists). A warm white gradient now blends the cover
into the identity area, with the user's name, private-device badge and short
brand tagline overlaying the fade. The top-left back control uses a chevron
without an arrow shaft. The identity content grows below the avatar when the
phone uses larger accessibility fonts. All four small personal/account/pay-cycle/goals cards
now fit in one row rather than a horizontally scrolling strip. The compact
Nairobi city Money Wellness image opens the existing evidence-aware profile insights page;
it is not a video and does not show a play button. The compact hero also expands
for large system fonts so its Review insights action remains readable. The redundant Essentials
tiles are removed, Privacy still opens the local policy/controls, and the
"PesaTrack • Your money, your plans" footer follows the final content card
without hiding scrollable content. The headline uses the user's saved name,
not a hardcoded sample name. The city/bio fields remain in Personal information.
The follow-up tightens the four Profile shortcut cards to low rectangular tiles,
centres a smaller five-icon quick-action cluster with outlined brown icons,
shortens the wellness photo card and separates its small green accents, and
uses a shield-check privacy mark instead of a round check badge. App navigation,
custom avatar/cover images and device-only personal data remain unchanged.
Existing cover/photo picking, private local storage, financial calculations,
account observations, permissions and backups are unchanged. Real-device
layout, screen-reader behavior and APK upgrade compatibility remain unverified.

_Plan spendable balance and compact pages (10 November 2026; CI and phone acceptance pending):_
Plan now requests the same confirmed-owned account balance evidence as Accounts.
Its Spendable estimate adds known liquid balances once, excludes savings-account
balances, and reserves outstanding scheduled bills due this month. Missing,
outdated or reconstructed liquid balances are omitted from the labeled
partial amount. Conflicting balances withhold the spendable figure. It is
not a live bank balance and is not the salary-cycle estimate. Budget and goal
progress remain monthly against their own targets. The Month / Pay cycle choice
is presented in Activity using its existing period reads; Plan has a compact
week, month label and notebook card, with Coming up after Planning status.
Bills keeps one calendar week and a concise zero state. No transaction, account
observation, bill or goal entry is written by these presentation changes. Real-device layout and accounting acceptance are
not yet verified.

_M-Pesa reported-balance authority and manual account balance entry (10 November 2026; CI and phone acceptance pending):_
The Accounts list and individual account details now expose an Add/Update
Balance action using the existing local, dated balance-observation writer.
It accepts a user-confirmed amount in KES, creates no transaction or income,
and triggers refreshed Accounts/Activity reads; later provider observations
supersede older entries by observation time. The M-Pesa account snapshot now
uses its latest explicit balance observation (or a directly entered opening
balance), never a ledger sum added after that anchor or a future backcast.
Missing evidence stays unavailable. The Accounts hero excludes reconstructed
estimates from recorded totals, and Account rows label such figures "Est.";
Activity's Balance metric uses confirmed bank/wallet accounts and labels
its subtotal as partial when an eligible account lacks verified evidence. No schema, permission, backup, account identity,
debt/Fuliza handling, statement-posting or signing change is included.
Physical phone accuracy and data retention are owner-tested, not asserted.

_Activity recorded-balance card and generic Kenyan message wording (9 November 2026; CI and phone acceptance pending):_
The brown Activity monthly card retains Expenses, Money in and Invested, but
replaces Transfers with the sum of recorded spendable, confirmed-owned account
balances at the selected month-end (or now for the current month). It displays
Unavailable when no verified balances are present, the evidence conflicts, or
the sum overflows. Monthly cash flow and account balances remain distinct.
The upper Activity title is removed while the month picker remains, and the
small ledger filters keep All, Money In, Money Out, Transfers and Review (not
Invested). Generic deterministic message language now handles completed bank-
to-M-Pesa amount/phone wording, references with an ID suffix, beneficiary
account suffixes and received-message reference metadata without introducing
a bank-specific Kotlin parser. Provider identification alone never confirms an
owned transfer; existing ownership/review gates and N2 statement posting hold
remain. Source messages, account decisions, schema, backups and permissions
are unchanged. This change makes no claim of physical Android verification.

_Reconciliation edge-case accounting safeguards (9 November 2026; CI and phone acceptance pending):_
Explicit completed partial refunds and competing same-merchant purchases are
withheld for user review instead of being silently posted as income or linked
to an arbitrary expense. Full unique refunds retain the existing automatic
link. Manual partial-refund confirmation/linking is a follow-up, not a completed
capability of this review-first change. Reversal references now suppress only
a unique original cash leg with
the same full amount, compatible owned-account identity and valid event order;
an ambiguous or partial reversal cannot hide an unrelated transaction.
Repeated loan drawdowns, repayments or fees are consolidated for Activity
fee totals and projected liability balances only when they share a proven
linked cash-transaction ID, liability, type, amount, fee and nearby time.
Unlinked or conflicting evidence remains separate. These provider-neutral
rules do not alter the original source records, user decisions, schema,
backup, permissions or Statements source totals. Home and Activity continue
to use one canonical Activity ledger, and the N2 #537 statement-posting hold
remains. Only synthetic JVM/CI checks are requested; no Android/emulator,
upgrade, data-retention or physical-phone test is claimed.


_Shared brown navigation and Accounts visual polish (9 November 2026; CI and phone review pending):_
The Home/Activity brown PesaTrack logo, tagline, notification bell and five-place
bottom navigation now come from the shared scaffold across the app, rather than
being opt-in to individual tabs. The hamburger opens a working drawer with the
five primary destinations and Profile; the shared bell opens Activity attention.
Accounts keeps the approved building hero but allows its image to run edge to
edge, with the remaining sections inset. Main account rows use shorter provider
labels (without a redundant trailing "Kenya") and a three-dot/last-three mask
for saved identifiers. Add-account and account-details screens share the warm
brown and cream styling; the details screen drops its duplicate balance-check
button. The NSE page has compact, named observed-position cards and never
pretends to show live share prices. No accounting, account ownership, storage,
permission, backup or network changes are part of this UI update.

_Approved Accounts balance-first layout correction (9 November 2026; CI and phone review pending):_
The Accounts surface follows the approved static layout instead of displaying
the earlier swipeable cards. A locally bundled warm building image sits behind
the balance header, which retains local recorded account values and the privacy
eye. The compact owned-account list branches M-Shwari and Locked Savings below
M-Pesa with visible connector lines, when those accounts exist. The existing
account-add action remains. The Investments row opens a read-only full page of
observed executions, not the earlier popup, and does not invent market value.
Recent activity names both owned endpoints on a confirmed transfer, or the
receiving owned account for salary. The balance-check, debt link and transfer-
matching actions were removed from this Accounts page only. The shared
PesaTrack header and navigation remain unchanged, as do canonical money,
permissions, database schema, backups and network behavior.

_Provider-neutral bank statement identity proof (8 November 2026; CI and phone acceptance pending):_
Historical verified bank documents remain in read-only source coverage and
per-account statement history when a confirmed account's full identifier
changes. The shared cross-source correlation snapshot now marks those older
documents ineligible to prove a current owned-account movement. The Statements
transfer review reuses that same identity decision instead of a second check.
This applies to account identities, not specific bank names; it adds no bank
PDF formats and changes no source totals, Home/Activity accounting, consent,
archive rows, schema, backups or UI. N2 #537 remains on hold, and physical
Redmi acceptance is outstanding.

_Coin-backed Transaction Details refinement (8 November 2026; CI and Redmi acceptance pending):_
The selected warm cream Transaction Details page uses a local decorative
Kenyan-coin/receipt image only behind the payment summary. Its values, recorded
status, category, date, source account and reconciled Fuliza portions continue
to come from the existing local transaction. The redundant Transaction
information card has been removed. Original message, Linked evidence,
Merchant history and More transaction facts now expand in the page using
the shared brown palette; merchant rows still open the existing transactions.
Add receipt follows the evidence/history sections. The detailed-facts list
retains account, merchant/payee, category, direction, date/time, source,
transaction kind, amounts/fees, balance after, reference and channel, without
repeating the Note action already available above. Note/receipt editing and
Save use the brown theme and retain their original local persistence.
No posting, arithmetic, ledger, permissions, backups or release configuration
is changed. CI and a real-device screen review remain separate acceptance gates.

_Legacy M-Pesa Statement/Activity evidence parity (8 November 2026; CI and Redmi acceptance pending):_
The existing ten-character M-Pesa receipt bridge now reads original SMS and
notification transactions only, not manual or statement-derived copies.
It withholds ordinary Statement category/evidence inheritance when the
Activity transaction has a persisted debt event, inbound linked refund or
reversal, direct relation, fee or Fuliza financing/access-fee metadata.
Unknown account identity, invalid timestamps and Needs Review Activity
evidence cannot establish a new receipt correlation. Confirmed personal
receivable and investment projections remain on their separate, explicit
review paths. No wider PDF formats, canonical money, existing classifications,
balances, income/expense totals, saved decisions, database schema, source
archives, backups or UI are changed. N2 #537 still holds; no physical Redmi
or emulator result is claimed.

_Refund, fee and loan-linked Activity evidence protection (8 November 2026; CI and Redmi acceptance pending):_
Original SMS/notification Activity cash evidence retains its stored amount and
reference, but cannot be used as ordinary same-leg or transfer-review proof
when its local ledger records fees, Fuliza financing/access fees, a linked
debt or loan event, investment/receivable/allocation/payday role, or an inbound
refund/reversal relationship. Removing a synthetic link restores the ordinary
evidence path. This is a bounded read-only Statements evidence safeguard:
existing classifications, saved review decisions, financial totals, source
messages, balances, database schema, backups and UI are unchanged. N2's
statement-to-ledger hold remains; physical Redmi verification is separate.

_Brown Transaction Details and Choose Category design (8 November 2026; CI and phone acceptance pending):_
The approved warm-brown Transaction Details page now uses an inset payment
summary with source/account, date, amount, a status chip, actions, and a
read-only M-Pesa/Fuliza funding breakdown inside the same card rather than a
second funding card. Its visible information rows, message/evidence disclosure,
receipt action and expandable detailed facts retain existing callbacks. The
Choose Category sheet has a compact searchable three-column grid, with Money
lent, Shared bill and Own transfer at the top as distinct confirmed accounting
actions, and keeps one-transaction vs remembered classification, custom
categories and remaining correction options. Activity has one short review
banner without a duplicate empty-state card, plus an Invested filter restricted
to confirmed investment purchases. All accounting mutations still go through
existing stores and confirmation flows; no balance, source, permissions,
schema or backup changes. Unit and Android CI verification plus physical Redmi
layout/interaction acceptance remain separate.

_Activity-to-Statements review-consent parity (8 November 2026; CI and phone acceptance pending):_
Original SMS/notification Activity cash evidence explicitly classified by the user
or still marked Needs Review remains visible in Statements evidence, but cannot
be treated by the legacy same-movement or transfer-review path as proof of a
new matching relationship. This matches the existing newer transfer review's
protection for USER_CLASSIFIED, NEEDS_REVIEW and EXCLUDED states. Ordinary
unreviewed source evidence is unchanged. No canonical Activity posting,
transaction state, source archive, saved review choice, balance, income,
expenses, database schema, backup or UI changes. N2's statement-to-ledger hold
remains. Synthetic JVM and exact-head CI acceptance are separate from Redmi tests.

_Cash evidence reference-proof safeguard (8 November 2026; exact-head CI and phone acceptance pending):_
The existing local evidence journal now requires an 8–48 character
alphanumeric receipt reference containing a digit before a Statement/SMS
observation may corroborate an already recorded cash movement by reference.
Generic narration such as TRANSFER or WITHDRAWAL, short codes and free text
stay unlinked pending review even if amount, account and time agree. Valid
strong references and exact-time manual/statement-created links remain eligible.
No canonical transaction is inserted, deleted or reclassified; balances,
financial totals, existing saved evidence links, source archives, schema,
backups and approved UI are unchanged. Synthetic JVM coverage is test-first;
no emulator/instrumentation or Redmi verification is claimed. N2 stays on hold.

_Activity brown-ledger redesign (8 November 2026; CI and Redmi acceptance pending):_
The approved Activity treatment now shares Home's centered brown PesaTrack
header and five-tab square-selection navigation. A compact coin-and-receipt
period card shows the existing read-only Expenses, Money in, Transfers and
Invested totals without changing transactions. The review banner, search,
advanced tools, month picker, and segmented All / Money In / Money Out /
Transfers / Review filters remain connected to their existing actions.
Daily net and rows reuse the trusted local ledger, presented in compact inset
white groups. No changes to posting, accounting classification, imports,
permissions, storage, backups or signing. The reference screenshot's sample
amounts are not production data. Android CI and real-phone layout review remain
required.

_Home-only heritage P mark (8 November 2026; Android CI and phone acceptance pending):_
The centered brown Home header uses the previously approved purple P silhouette
with its exact three vector paths recolored to warm brown tones on a light cream
plate. Its centered PesaTrack name and "YOUR MONEY, YOUR PLANS" motto remain
separate accessible text. The shared logo, launcher, notifications, other tabs,
navigation, financial records and calculations are unchanged.

_More and Settings monochrome palette (8 November 2026; Android CI and Redmi acceptance pending):_
The approved More layout now uses a solid black profile card with white text,
black icons on near-white tiles, neutral borders and white grouped preferences.
Its existing Profile, Notifications, App Lock & Security, Appearance, Privacy,
general Settings, Help/Troubleshooting, Backup and diagnostics destinations
inherit black-and-white Material controls and matching Profile colour tokens.
The selected More bottom-tab indicator is white; other tabs retain their
approved indicator styling. This is a colour-only change: all stored
preferences, reminders, permission flows, account evidence, ledger values,
navigation destinations and backup behaviour stay unchanged. Android CI and
physical Redmi display/navigation checks are required; instrumentation is
intentionally skipped.

_Complete owned-identity transfer-review guard (8 November 2026; CI and device acceptance pending):_
Only owned bank and wallet accounts with complete, normalized, unambiguous
full identifiers may establish review-only transfer pairs or possible-transfer
suggestions. Null, blank, masked, malformed and partial account identifiers
are withheld, even when two sources share a receipt reference; valid distinct
full identifiers continue to work. Statement archives, repeated-import
idempotence, original cash evidence, Home/Activity totals, decisions, schema,
permissions and backups are unchanged. Nothing is auto-posted; N2 remains
on hold. Synthetic unit regression tests and Android CI are required, with
physical Redmi acceptance separate. No emulator or instrumentation runs.

_Selected Plan subpage designs (6 November 2026; Android CI and device acceptance pending):_
The four selected white/emerald reference layouts are now applied to Plan's
Budgets (circular spending/remaining summary, category filter and limit actions),
Savings Goals (featured goal milestones and other saved-goal progress), Bills
(two-week local calendar, outstanding due rows and reminders) and Pay Cycle
(salary-date timeline and ledger/planning snapshot). The visual summaries reuse
their original local stores, editing sheets, rule actions and trusted Activity
financial evidence. Missing full savings-goal targets do not display fictional
overall progress; payday estimates and unavailable historical planning amounts
are explicitly qualified. Existing approved Plan overview and five-tab shell
remain unchanged. No transaction posting, reconciliation, import, schema,
backup, permission, network or signing behavior changes. A focused pure JVM
policy test covers budget percentages, milestones and calendar dates; emulator
and instrumentation testing are intentionally skipped. GitHub Android CI and
physical Redmi visual acceptance are still required.

_Statement source identity safeguard (6 November 2026; CI and phone acceptance pending):_
Read-only statement coverage now requires a digit-bearing, structurally stable
transaction reference before two independently verified document observations
may be called the same receipt. Generic bank narrations such as TRANSFER and
WITHDRAWAL are not proof: both observed cash rows remain available, combined
multi-document subtotals are withheld as Needs Review, and confirmed-repeat
counts remain zero for those cases. A single source still shows its own
verified cash movements. Nothing changes in Activity, archival persistence,
account balances, user corrections, fee/refund logic, schema, backup, permissions
or release signing. N2 source-to-ledger admission remains on hold.

_Plan Calendar Journey design implementation (6 November 2026; Android CI and physical-device acceptance pending):_
The Plan overview now uses the selected calendar-first white/emerald layout:
current-month selector, month/pay-cycle progress toggle, seven-day upcoming-bill
ribbon, confirmed current pay-cycle availability and starting/committed/saved
figures, budget and goal progress, Bills destination, and upcoming due rows.
A connected Plan Details view displays the same source-derived figures, bill
dates and the original full cash-flow breakdown. Unknown progress is labelled
unavailable, and the month selector opens existing historical Reports rather
than pretending a historical Plan snapshot exists. The calendar selects a day
for display only and does not recalculate finance data. Existing forecasting,
recurring-payment confirmation and funding-gap review remain reachable below
the overview. No ledger, account ownership, bill scheduling, storage, imports,
permissions, backups, network flows or signing changes. Android CI and Redmi
font-scale/layout and navigation checks are pending; emulator and instrumentation
tests are intentionally skipped.

_Stale duplicate-confirmation write guard (4 November 2026; CI/device acceptance pending):_
Activity's possible-duplicate review now sends the exact displayed transaction snapshots to a dedicated SQLite decision writer. Same Transaction fails closed when either persisted row changed, stopped being a candidate, gained a protected review state, or acquired a linked reversal as a separate transaction. Time-sorted card rows are compared by ID rather than positional order. Keep Both remains non-excluding; historical reversed-ID decisions are recognized by canonical pair IDs. Duplicate resolution and any exclusion share one SQLite transaction; the source rows, fees, account balances and financial summary formulas are unchanged. No schema or backup change is introduced. Only synthetic JVM policy and build checks are requested; device persistence and Android instrumentation have not been executed.


_Activity Design 3 implementation (5 November 2026; CI and Redmi acceptance pending):_
The Activity tab now uses the approved black/white/emerald visual language:
search and advanced filters first, a soft-green month selector and four
evidence-backed tiles (Income, Expenses, Transfers, Invested), a separate
review queue callout, boxy category filters, and flat dated transaction rows
with right-aligned daily recorded net. The redundant large Activity heading
and purple page accents are removed. Daily net uses complete trusted cash rows,
not the visible or searched subset; owned transfers are neutral. Confirmed
investment purchases have their own read-only card, subtracted from the
Activity card's displayed consumption expenses without changing canonical
ledger spending, source classifications or the Statements/Home projections.
Unrepresentable daily or investment figures are withheld, not saturated.
Separately journalled debt fees are not attributed to an individual day.
No schema, permissions, import, reconciliation, saved user decisions,
backup, navigation destinations, or release signing changed. Android CI
and physical Redmi visual acceptance are required; instrumentation is skipped.

_Home month context refinement (4 November 2026; CI/device acceptance pending):_
The redundant "Overview" heading and top-level month chip are removed from
Home. A compact accessible month selector now sits beside "Monthly activity"
within the existing white money card, above monthly Money in and Expenses.
The current confirmed pay-cycle available amount remains current even when a
historical month is selected. Net recorded flow names its selected month;
current account balances and upcoming items are not presented as historical.
Financial calculations, local ledger, stored observations, schema, backup,
permissions, signing, and five-tab navigation are unchanged.

_Home reference spacing and local provider marks (4 November 2026; device acceptance pending):_
The approved November Home receives a smaller tappable month chip, more compact
money card, tighter vertical rhythm, and existing locally bundled colored M-Pesa
and Equity provider marks. No account balances or financial classifications are
recomputed by this UI adjustment; unknown balances remain unavailable. All five
navigation destinations retain the previously merged monochrome bottom bar.
Android CI is required; emulator/instrumentation runs are not requested.

_Monochrome Home and shared brand refresh (4 November 2026; device acceptance pending):_
The Home tab now follows the approved quiet white/black/emerald reference: a
calendar-month Overview, one available-money card with recorded monthly income
and expenses, and flat review, owned-account, upcoming, and recent-activity rows.
All amounts and navigation remain backed by the existing trusted local stores;
unknown account balances are marked unavailable and net recorded flow is not
misrepresented as balance growth. The PesaTrack P icon and Pesa/green-Track
wordmark replace purple branding; the shared five-tab bottom bar is black with
an emerald active state. No posting, account reconciliation, schema, SMS import,
backup, security or release-signing logic changed. Android CI and Redmi visual
acceptance are still required; emulator and instrumentation tests were skipped.

_Reports & Insights Design 2 implementation (4 November 2026; CI and device acceptance pending):_
The approved chart-first light Reports screen is being implemented with a four-way
Week/Month/6-month/Year selector, locally selected date, trusted-ledger spending
trend, category progress, previous-period comparison, and drill-down review of
largest eligible and uncategorized expense entries. Paycheck Analysis retains its
existing separate route; annual statement reconciliation evidence remains in
Year. The green wallet illustration is removed from Reports only. A new
PesaTrack-branded offline PDF export uses the same in-memory Activity summary,
category projection and trend observations as the screen; it distinguishes
fees and owned transfers and warns that separately imported source records are
not silently posted. The PDF is user-saved, not encrypted or a bank statement.
No changed ledger classifications, database schema, permissions, network flow,
backup/restore, statement assurance or release signing are intended. JVM CI,
Android lint/build and Redmi visual/export acceptance are still required.

_Possible-duplicate reversal review guard (4 November 2026; CI pending):_
Weak duplicate-review suggestions now exclude any pair containing a REVERSAL,
even when two independently sourced observations share an amount and timestamp.
Ordinary code-less review candidates remain available. This changes only
review metadata, not the canonical SMS transaction, statement documents,
reversal/refund relations, income, spending, fees, loan clearance, balances,
backups or posting. No emulator or instrumentation was executed.

_Read-only cash-leg duplicate identity hardening (4 November 2026; CI and device acceptance pending):_
The legacy read-only Statements evidence correlation model no longer treats a
generic letters-only narration as a unique transaction reference. A protected owned bank or wallet
cash leg with the same reference, currency and absolute amount now makes its
evidence group ambiguous instead of presenting an apparent SMS/statement duplicate.
An unrelated fee with a different cash amount does not block independent evidence.
This is model-level review metadata, not a change to visible match cards or
transaction posting. Original SMS, imported statements, fee records, refunds, cleared debts, Activity postings, existing balances, income,
expenses, transfers, corrections, and backups are unchanged. The newer matching
engine is not modified, and the N2 posting/assurance hold remains in force.

_Terse repayment and written-off statement review protection (4 November 2026; CI/device acceptance pending):_
The legacy and new read-only Statements matching views withhold "repaid in full"
and "written off" loan-clearance legs from both owned-transfer pair suggestions
and route leads even when another account has the same reference and amount.
Ordinary transfers can still be suggested. Statement documents, original
movements, review decisions, Activity entries, refund links, loan balances,
income/expense totals and backups remain unchanged. No ledger posting, N2
assurance promotion, or device acceptance is implied.

_Lender-disbursement transfer-review safeguard (3 November 2026; CI and device acceptance pending):_
The read-only Statements reconciliation views now withhold specialized cash-leg
narrations for overdrafts, disbursed funds, disbursements and write-offs from
both strong owned-transfer candidates and weak route suggestions, even when
opposing owned accounts share a reference. An actual transfer without those
roles still remains eligible. Archive evidence, Activity transactions, fees,
refund links, financial totals, user corrections and backups remain unchanged.
This does not authorize statement-to-ledger posting or assurance upgrades.

_Unverified statement repeat safeguard (3 November 2026; CI and device acceptance pending):_
The read-only Statements coverage engine no longer treats a matching receipt
from a source without independently verified totals as a proven duplicate.
It flags the mixed verified/unverified evidence for review and withholds the
combined source cash figures. Existing documents, references, Activity cash,
review decisions, category labels and backups are unchanged. No automatic
statement-ledger posting or emulator/instrumentation acceptance is implied.

_Historical bank statement identity visibility (3 November 2026; CI and device acceptance pending):_
Individual bank and all-account Statements pages now flag verified saved documents
when their stored full account identity differs from the current bank account
record, and separately flag cases that cannot be checked without a complete
number. These are **review signals, not accusations of false documents**.
Historical archive rows and displayed gross money movements remain intact;
the existing cross-source transfer matching continues to exclude nonmatching
bank identities. Changing report amounts or assigning historical sources to a
different account still requires explicit accounting-scope confirmation.

_Explicit statement-account rejection precedence (3 November 2026; CI and device acceptance pending):_
An explicit B2 "not mine" account decision now overrides any older financial-entity
ownership hint when Statements admits or reads bank/wallet evidence. Reconfirmation
restores eligibility. Disabled accounts remain excluded by the existing account
filter; original bank archives and their separately accessible history are not
deleted. This changes review/admission eligibility only, not canonical Activity
transactions, imported source rows, schema, backups or existing user decisions.

_Legacy Statements review account-identity guard (3 November 2026; CI and device acceptance pending):_
The older Statements–Activity match-review path now applies the same duplicate
complete-bank-identifier and equivalent-Kenyan-wallet-number safeguard as the
new transfer workspace. Both strong transfer candidates and weak possible-transfer
leads are withheld if either owned endpoint is ambiguous or lacks current B2
ownership consent. Same-movement evidence, uncertainty counts, source archives,
saved review choices, original Activity, financial totals and backups are not
modified. No statement-ledger posting or assurance promotion is introduced.


_Duplicate owned-account identity safeguard (3 November 2026; PR #605, green CI pending):_
The non-posting Statements transfer-review engine withholds candidate pairs
when two explicitly owned account records have the same complete bank number
or equivalent Kenyan mobile-wallet numbers. A shared receipt between two
account IDs alone must never make one physical account look like two.
Source observations, original transactions, user corrections, financial
totals, saved review choices, schema and backups remain untouched. This is
limited to the transfer-review workspace; other cross-source review paths
still need separate identity parity checks. No emulator or device PASS claimed.

_Recorded refund outflow correction (3 November 2026; CI and device acceptance pending):_
The Activity ledger's `spentMinor` already subtracts trusted linked refunds.
Home's current and comparison-month outflow, and Profile financial-health
outflow, now add recorded fees to that net spending without subtracting the
same refunds a second time. This preserves the existing source transactions,
refund links, pay-cycle arithmetic, budgets, statement archives and balances.
Synthetic JVM regression coverage checks net spending, fees and overflow.
No emulator, instrumentation, or private phone test is claimed.

_Transfer reconciliation review (3 November 2026; GitHub verification pending):_
Statements match review opens a transfer workspace using shared references or
exact directional account routes, with ambiguous and missing-counterpart states.
Confirmation, rejection and undo affect review metadata only; financial totals,
categories and original movements remain unchanged. Both review entry points
guard against conflicting confirmations, including year-boundary evidence.
The existing shared accounting preview remains available through Other matches.
Local verification passed 427 selected tests, APK assembly, lint and security
checks; rebased-head CI and real-device acceptance are separate evidence.
See [transfer reconciliation](docs/TRANSFER_RECONCILIATION.md) for scope and limits.

_Cross-screen accounting evidence and truthful Statements cards (3 November 2026; CI pending):_
Home and Activity show a small annual evidence notice only when reviewed transfer
or unresolved evidence exists. It links to the existing Reports/Statements review
routes and does not alter the month-scoped financial cards. The verified Statements
overview now distinguishes Money In, Expenses and Transfers, with gross Money Out
retained in expandable details. **Expenses is withheld** until the entire scope
can be safely classified; verified gross withdrawals are not renamed or treated
as expenses. Reviewed transfer amount is shown only when the shared annual
evidence matches the verified cash scope and has no unresolved items. This is
read-only; no matching engine, ledger, backup, schema or posted total changes.

_Annual Reports accounting-evidence preview (2 November 2026; CI pending):_
The Reports **Year** view includes a separate, read-only accounting evidence card
using the same shared projection as Statements match review. Activity income and
spending remain distinct from verified Statement gross cash movement and confirmed
own-account transfers. Missing or uncertain evidence stays unavailable or flagged;
the existing Reports hero, posted totals, ledger and reconciliation decisions do
not change. Week and Month suppress the annual card to avoid period mismatches.
No phone or instrumentation acceptance is claimed.

_S3 backup creation protection (2 November 2026; Android CI and device acceptance pending):_
The backup creation screen and `PesaBackupManager` now enforce a minimum
12-character passphrase when exporting a **new** encrypted `.ptb` file.
Existing backup preview and restore continue to accept eight-character
passphrases; the 180,000-iteration AES-GCM backup format, supported decrypt
iteration range, app ID, database schema and financial records are unchanged.
Local pure-Kotlin policy verification is separate from the Android integration
tests, which still need execution and real-phone backup/restore acceptance.

_Limited bank statement dashboard (implementation verification pending):_
A single grand-total-reconciled bank PDF opens a source-specific dashboard with
rechecked money-in/out totals, net movement, monthly movement bars and the
largest outgoing rows. Multiple PDFs remain separate to avoid overlap. The
verification notice remains visible; outgoing movements are not labelled as
spending, and no categories, Activity entries or verified totals are created.

_Last refreshed: 1 November 2026_

_Merged-branch cleanup (PR #552; 1 November 2026):_
A separate monthly workflow proposes deletion only for unprotected, non-default
branches whose current tip exactly matches a same-repository PR merged into the
current default branch and which have no open same-repository PR. Manual dispatch
previews by default; only the repository owner on the default branch can request
manual apply. The apply job alone receives `contents: write` and rechecks each
branch immediately before deleting its ref. No live branch has been deleted yet;
the first preview and owner-authorized cleanup remain pending merge and green
exact-head CI. Each run caps work at 170 candidates, paces rechecks, and reports
any excess as deferred to stay within the documented GitHub API request budget.
This automation does not infer active ChatGPT chats or verify Android-device
acceptance.

_A2 bill-cadence domain dependency (1 November 2026):_
The voice-planning domain parser now uses a domain-owned `BillCadence` enum;
the scheduling layer keeps a Kotlin source-compatible alias for existing
callers. Saved schedule preferences still use `MONTHLY` and `WEEKLY` names.
This is a code-boundary change only: no new schedule behavior, screen,
database version, permission or network flow. A pure domain compatibility
regression is checked by PR #546 Android CI; local Gradle tests could not
resolve the Android Gradle plugin offline. No physical-device PASS is claimed.

_Temporary unlocked-screen capture support (1 November 2026; CI and Redmi acceptance pending):_
The owner requested Android screenshots and screen recordings for private UI review.
An enabled app lock no longer blocks capture while the app is unlocked and in
the foreground. The PIN/biometric lock screen, an app-lock-protected background
window and the backup-recovery blocker retain `FLAG_SECURE`. App-lock credentials,
biometric checks, backup/restore, financial data and permissions are unchanged.
The full-screen Statement Import, Smart Notice and receivables-review dialogs
update their own window protection when app-lock-protected PesaTrack pauses;
the sensitive backup/restore dialog remains screenshot-protected throughout.
Screenshots may reveal real financial information; redact before sharing.
This temporary relaxation needs real-phone acceptance and can be reverted after
UI review.

_Statement account visibility and supported-reader routing (verification pending):_
The account inventory includes saved limited sources and accounts with reports
in other years; year-scoped totals remain separate. Bank PDF identification
tries existing supported local readers before the read-only unfamiliar preview.
A supported candidate still requires account admission, explicit bank
confirmation and the normal source review before saving. Incomplete documents
are never admitted by the fallback. This change requires CI and real-device
acceptance; graphical issuer evidence is not authentication.

_Money until next salary (Task 3; draft PR #507, Android CI and device acceptance pending):_
Plan has a separate local-only forecast card, using either a **user-confirmed
next payday and expected amount** or the existing **estimated usual salary
window**, clearly labelled. Future salary is never added to current cash.
A projected low–high pre-payday remainder is offered only with fresh and
complete spendable account evidence (or an explicit user-confirmed total),
three fully reviewed completed salary cycles, trusted variable expenditure
and fees, and confirmed bills and commitments. Active loan/Fuliza repayments
require an explicit user-confirmed amount due before payday; uncertain
amounts/dates, missing balances and thin history stop the numerical forecast.
Manual amounts expire after 24 hours, after a salary-cycle change or after
ledger changes. The approved Plan design, original Safe today calculation,
salary receipts, categorization, statements, debt ledger, database schema,
permissions and network behavior are not changed. The expected amount is
informational only, not cash. Synthetic JVM policy tests, Android CI and
Redmi acceptance must be reported separately; this is not yet verified on
a phone.

_Targeted salary accuracy audit (31 October 2026):_
The Salary setup page defaults to day 24–28, which may wrongly send genuine
29th–1st receipts into pay-cycle review for users with a later pay window;
the owner may adjust this in Salary Source, and changing the default or
classification policy needs separate consent and tests. A December salary
paid around the 21st is likewise outside the usual window and correctly
needs explicit user review under existing policy. Multiple enabled salary
rules are accepted by `PayCycleStore` while the Salary screen displays only
the newest rule; this requires a separate authoritative-source review.
Existing Safe today is derived from tracked pay-cycle funds and average cycle
length, not a directly observed multi-account available balance, so it must
not be advertised as a verified wallet amount. Debt balances alone lack a
next repayment date and instalment amount. These existing calculations are
left unchanged while their compatibility is evaluated separately.

_Recurring-pattern v2 domain proposal (31 October 2026; draft PR, device acceptance pending):_
An opt-in, pure Kotlin `RecurringPatternPolicy.detectV2` evaluates local
observations for weekly, fortnightly, fixed day of month (±2 days), month-end
and approximately four-month termly patterns. It tolerates one missed cadence
with enough other evidence, keeps the existing 35% amount guard and HIGH/MEDIUM
confidence tiers, anchors the next date to the calendar, and includes an
explainable reason for every candidate. Invented JVM fixtures cover leap years,
skipped events, inadequate history, volatile amounts and irregular shop visits.
This code is **not connected to live suggestions**: the current bill setup
cannot accurately represent fortnightly or termly commitments and would
otherwise risk displaying them as monthly. The existing detector, bill setup,
transaction ledger and categorization remain unchanged. Connecting v2 to the
app requires separately approved schedule/UI handling and device verification;
this change adds no permission, telemetry or network access. See
`docs/superpowers/specs/2026-10-31-recurring-pattern-v2-design.md`.


_Default offline categorization exam (31 October 2026; baseline verified in JVM CI):_
A fixed 600-case invented Kenyan corpus now scores the existing built-in
recognizer and extracted unchanged TransactionStore fallback, without user
SmartRules or cached remote hints. The baseline records correct, wrong,
explicit Needs Review and uncategorized-without-review separately, overall
and across ten transaction kinds. The initial frozen snapshot is 85 correct,
20 wrong, 135 needs review and 360 uncategorized-without-review; Android CI
run 41177373457 confirmed the frozen baseline with 1,316 JVM tests, zero
failures and one skipped test. The JVM exam rejects corpus drift and a
wrong-answer rate above the frozen ceiling of 20/600. No categorization logic,
ledger, permission, network, schema or UI behaviour was changed. See
`docs/CATEGORIZATION_EXAM_BASELINE.md` for the exact scope and limitations.

_Premium Profile and internal pages (31 October 2026; feature branch, CI/device checks pending):_
The six approved Profile design boards are being translated into the existing
Compose routes: identity and local photo details, Better money habits,
app-lock/security, reminders, Appearance/privacy, help/troubleshooting and
About. Better money habits reads the currently loaded, same-revision Home
snapshot and uses the existing local financial-signal evaluator; absent or
stale evidence shows an explicit insufficient-information state, never an
invented positive result. Personal details now retain the form after a
successful local save and show a brief confirmation; failures keep the edits.
Existing encrypted backup/restore, app-lock internals, ledger decisions and
four-tab navigation are unchanged. Phone-only readability, Android settings
actions and CI results remain to be verified; no new import-notification
service or global motion toggle is claimed.

_Profile visual-accuracy follow-up (31 October 2026; awaiting CI and device review):_
The initial six-board Profile PR #503 merged, but a phone review found important
visual mismatches. This separate correction restores the illustrated violet
identity/security banners, green leaf and status chip on Better money habits,
green/coral health-state cards, tinted grouped rows, dedicated notification
and privacy hierarchy, four-tab Appearance preview, guided help steps, the
centered About identity, and an inline green Profile saved confirmation.
It retains the same local health evaluator and the original PIN, biometrics,
backup, settings and reminder stores. The design-only mockup's import-update
toggle and whole-app reduce-motion toggle are not represented as working
toggles until their app-wide behavior is implemented and verified.

_Native unfamiliar-statement preview Slice B1 (31 October 2026; draft PR #495, CI/device acceptance pending):_
The isolated Android 35+ PDF text service is wired to a **read-only** unfamiliar
bank PDF preview. A selected bank account can inspect all pages with complete
native coordinate evidence; missing pages/positions, scanned documents and
unreconciled movements are refused without saving. A known Equity layout error
can enter this preview only for an explicit, typed layout failure. Issuer,
account, password and financial-proof refusals cannot be downgraded. The
provisional preview is bound to the selected account/file and has **no Save
button**. A separate pure admission policy requires independent issuer,
full-account, currency, complete-region and printed-total proof, then reuses
the existing bank admission gate. No new issuer has that proof yet, so this
draft does **not** automatically archive unfamiliar banks, classify money,
alter Activity, add OCR, expand device support or change backup schemas.
No CI, device or first-bank pilot success is claimed by this document.

_Universal statement discovery Slice A (31 October 2026; isolated PR, CI/device acceptance pending):_
A new pure Kotlin, read-only probe can provisionally reconstruct unfamiliar
selectable-text tables with either explicit Signed Amount and Balance columns
or the existing independently headed money layouts. It checks bounded complete
page sequences, physical column ownership and the entire adjacent running-
balance chain before returning *untrusted candidate evidence*. Unsupported
layouts, unreadable pages, unverified movements and incomplete files never
produce an importable record. A separate typed fallback rule permits a
read-only probe only after an explicit unsupported-layout result, not after
issuer, account, password or financial-verification refusals. Slice A alone did
not connect to the live picker or prove issuer, account ownership or complete
document totals. It does not persist Statements, alter Activity,
import arbitrary banks, learn formats, perform OCR on scans or send financial
data to the cloud. Invented synthetic unit tests cover multi-page layouts and
fail-closed cases; end-to-end and physical Redmi acceptance remain future work.

_Limited bank source visibility follow-up (31 October 2026; CI/device retest pending):_
After a historical Equity PDF passed local review, the save action closed
the import sheet but the Statements landing screen indexed only fully verified
bank periods. A saved limited-assurance source therefore looked absent.
The Statements index now includes those accounts as explicitly limited
source records without adding their amounts to verified cash flow, Activity,
or unified coverage. Saving a bank PDF also returns to its account's saved
source view; limited-only banks have a dedicated read-only document list.
This is a presentation/navigation fix, not a ledger or backup schema change.
The reported Redmi save/return journey still requires a fresh device retest.

_Historical Equity PDF reader (31 October 2026; CI and device acceptance pending):_
The graphical-logo, borderless Equity statement uses a separate narrowly
recognized offline Python extraction profile. The private 14-page sample
produces 200 dated rows; 199 adjacent running-balance checks and the printed
grand credit/debit/closing totals reconcile. It does not print an independent
opening balance or per-page totals, so it **cannot** receive the fully verified
bank-evidence status. With explicit user review it can be saved to an additive
version-6 *limited-assurance* archive, isolated from verified bank reports,
Activity, inferred categories and automatic matching. Encrypted backup/restore
includes that separate evidence; older version-3/4/5 statement payloads retain
their respective schemas. The original private PDF stays out of source control
and CI, which use invented synthetic fixtures. Python contract tests pass
locally; Kotlin CI, device migration, backup restoration and Android acceptance
are not yet claimed at this point.

_Equity grand-total reconciled source reports (31 October 2026; Android CI and device checks pending):_
An admitted historical Equity PDF already stores its printed-grand-total-checked
Money In/Out and immutable cash rows. The limited source view now offers
**per-document** Money In, Money Out, net movement and Nairobi-calendar-month
breakdowns, after rechecking row count, source identities, row order and sums
against the saved source totals in both document lists and detail views.
A corrupt or incomplete saved row set withholds cash amounts.
Both limited-only and mixed FULL/limited account views show these individual
source records. Different imported documents are never combined into account-wide
figures, because their date coverage could overlap. These are gross cash
movements, not categorized income or spending. The saved format still lacks an
independently printed opening balance and per-page totals and is **not**
promoted to fully verified bank evidence, canonical Activity, verified reports
or automatic matching. The separate archive, local safeguards, database schema
and backup format are unchanged. Kotlin Android CI, emulator and physical Redmi
acceptance are not yet claimed by this note.

_Historical Equity calculated-opening verification (1 November 2026; Android CI/device acceptance pending):_
The narrowly recognized 14-page graphical-header Equity format provides an
independently printed final balance and grand Credit/Debit totals even though
no separate opening balance or page totals are printed. A new distinct
`VERIFIED_DERIVED_OPENING` admission tier requires every PDF page and dated row,
correct issuer/account/currency, all adjacent running balances, both printed
cash grand totals, the printed closing balance and two matching calculations
of the opening balance (from the first row and from the final footer). These
calculations share the transaction chain and are not independent evidence. It then
replays all rows against that calculated opening. The source provenance stays
explicit: **the opening was calculated, not independently printed**, and the
locally checked PDF layout does not cryptographically authenticate the issuer.
Only this verified source format enters existing verified Statements cash-flow
reports; no rows enter Activity, automatic spending categories or transfers.
The pre-existing limited-assurance archive remains intact. Reimporting the
original PDF with consent creates a verified source, hides only the exact
previous limited copy from the account view, and preserves its stored evidence.
This tier is not a blanket waiver for other bank files, and no existing saved
limited source is automatically promoted. The database and backup schemas are
unchanged; emulator and physical-device acceptance are still required.

_Profile refinement (30 October 2026; branch review, CI and device checks pending):_
The approved Profile hierarchy retains the purple hero and local-only identity while
removing duplicate financial mini-stats, Financial overview and More settings.
Personal information now offers a bounded local photo-picker/crop/replace/remove
flow with emoji fallback; names and optional emails keep their existing local
preferences. Account security exposes PIN management, an opt-out for biometric
unlock and an explicit 0/30/60-second background lock interval, preserving the
30-second default and protection for locked/background screens. Reminders retain their existing
stores with higher-contrast accessible switches. Help now offers searchable
topics and read-only permission checks alongside the existing diagnostics route.
Pure Kotlin crop/timing smoke checks pass; Android CI and manual photo/lock/large-
text validation are not yet claimed. No statement, budget, backup or ledger logic
was changed in this refinement.

_Conditional PDF password prompt (30 October 2026; pending CI/device verification):_
Statements Import now first attempts local M-Pesa or bank PDF verification without
an opening password. Only an explicitly recognized PDFMiner password failure
opens the existing masked password prompt, which permits
retry after an incorrect entry; unprotected files skip the prompt. Both
extractors classify the underlying typed PDFMiner error even when wrapped by
pdfplumber, without revealing source exception text. Original account-ownership,
whole-statement reconciliation and user-review gates remain unchanged; no
password is stored or sent online. The synthetic Python tests cover real
encrypted and unencrypted PDFs, but live Redmi phone acceptance is pending.

_Bank PDF account setup UX (30 October 2026; pending PR CI/device verification):_
Statement Import now identifies a missing/incomplete bank account number before PDF
selection and lets the user provide the complete number to their existing selected
local owned account. Stable account-identity refusal codes have private-data-safe,
actionable messages; the wider institution-picker copy distinguishes optional
transfer hints from the full number required for verified bank PDFs. The
document-side admission rule, source ownership checks, archived Statements,
Activity transactions and database schema are unchanged. Phone acceptance is
pending; no private account values are retained in repository fixtures.

_Statements ↔ Activity evidence milestone (30 October 2026; pending PR CI/device verification):_
The existing imported-statement coverage, cash overview and canonical Activity
ledger remain independent. A new opt-in read-only correlation snapshot can now
compare strictly original SMS/notification cash observations against independently
archived M-Pesa and bank statement legs. It groups verified copies of the same
account cash leg before proposing an exact-reference, opposite-leg own-account
**review candidate**, not a confirmed transfer classification. Conflicting
same-reference amounts in independent PDFs, protected Activity evidence,
missing bank references and unverified source totals veto those proposals;
none authorizes an Activity mutation.
Statement-import and manual ledger entries cannot circularly corroborate their
own PDF. This does not add a UI review action, persist links, synchronize bank
categories or build final combined Insights totals. Real-device acceptance and
Android CI verification must be recorded separately.

_Targeted security update (29 October 2026, pending CI and device verification):_
App-lock background grace and PIN lockout now use boot-scoped monotonic elapsed time,
not the user-adjustable wall clock. A prior-boot background marker requires unlock;
a prior-boot or legacy wall-clock PIN lockout restarts with a bounded 60-second delay
when repeated failures were recorded. PIN hashing, backup format, permissions and
financial data are unchanged. The focused JVM timing-policy tests pass locally;
Android build and physical-device behavior remain unverified for this change.

_Audit S5 descriptor privacy hardening (29 October 2026, separate review branch):_
The Android and Worker sanitation policies now distinguish 10-character
transaction references containing digits from ordinary 10-letter business
words, fail closed for any digit or non-ASCII character before normalization,
and accept only explicitly recognized public labels or narrowly business-
typed suffixes. Unknown single-word and ambiguous generic names are rejected;
a business suffix still cannot conclusively prove an organization is public.
One synthetic
corpus is exercised by Worker and Android JVM tests; this does not grant new
online channels or permissions, alter ledger data, or change the deployed
Worker until separate deployment approval. Worker rate-limit finding S4 and
its shared-mobile-IP tradeoff remain unresolved. Android CI and physical
device results must be recorded before accepting this branch.

This file is the short engineering source of truth. Historical audits, design explorations and `PROJECT_CONTEXT.md` are useful background, but they must not override current code or this snapshot when they conflict.

## Product status

PesaTrack is feature-complete enough for private/internal beta use, but it is still in a release-hardening phase before external/public distribution.

The current product includes the canonical ledger, provider-neutral financial interpretation, transfers/refunds/debts, salary cycles, budgets, saving goals, bills, reports, app lock, encrypted backup/restore, historical SMS import, notification capture, Data Health and Message Lab.

## Onboarding

- SMS setup offers one- and two-completed-month presets (each also includes this month to date) and an inclusive custom from/to date range. Custom selection is not capped at three months; both boundaries are enforced by the local SMS query. SMS consent shows the chosen range and separates the later notification-access setting. Full message text remains on device; optional online business-name lookup remains separate.

## Data and accounting

- Redmi acceptance remains blocked at page 1, receipt row 1 (safe screenshot
  evidence after #381). The production failure path now preserves whitelisted
  check labels and column roles from geometry through the isolated service to
  the import screen. This distinguishes reference/time, status, description,
  split/invalid amount and column-ownership refusals without exposing cell
  contents. Document-wide reconciliation failures do not fabricate an affected
  page. Acceptance rules and ledger writes are unchanged. The actual failing
  check still requires a new private-device attempt; no extraction fix is
  claimed from the screenshot alone.

- The table-first PDFBox bridge now uses the shared V2 ordered table model,
  retaining transient cell rectangles and physical column order. Shared
  semantic header discovery replaces its private header search; generic V2
  region discovery supports bounded borderless/date-anchored synthetic tables,
  repeated headers and wrapped descriptions. Production PDFBox sends versioned
  structured cells rather than formatted transaction prose through the isolated
  service. Review rechecks receipt groups, exact money, counts and observed
  summary/opening/closing declarations after transfer. Customer metadata stays
  isolated. Native/production CSV/payslip/SMS and atomic ledger persistence are
  preserved. Generic bank discovery and the existing V2 CSV model are read-only;
  neither establishes ownership or asset/liability interpretation. Actual
  statement-period date-range validation, arbitrary footer/continuation layouts,
  provider acceptance and real-device financial validation remain release gates.
  See docs/plans/table-first-statement-import.md.

- PDFBox-Android is an independent, opt-in on-device statement review path in
  the existing isolated PDF service (#375–#377), with further production
  evidence hardening in #380. The bridge now requires physical semantic money
  headings, complete receipt/timestamp ownership, checked credit/debit cells,
  and every receipt-group balance transition. Recognized summary tables and
  labelled totals/opening/closing balances are audited across the entire
  document, including footer declarations. Original money rectangles remain
  transient local evidence; six proof-count integers disclose which boundary
  and summary checks remain unverified. The decorative detailed-section label
  may be absent only on the fully proved PDFBox route; title, period and money
  headings remain required. Existing native/CSV/payslip/SMS behavior and atomic
  import persistence remain. Import still uses the existing NEEDS_REVIEW
  classification flow; automatic transfer, fee, reversal and loan semantics
  are not completed by PDF extraction. Synthetic 26-page/881-row reconstruction
  is regression evidence, not confirmation of the private Redmi statement.
  PDFBox stays opt-in; arbitrary bank/OCR support, dependency maintenance and
  actual device memory/latency and financial acceptance remain outstanding.
  See docs/plans/pdfbox-production-evidence-gates.md and
  docs/plans/pdfbox-dependency-review.md.

- A1 authority gating now protects manual entries, received salary and selected CSV statement adapters; existing canonical duplicate/replay checks still decide insertion. Expected salary and payslip information do not authorize cash.
- Manual salary requires a current enabled receiving account. Disabling an account does not remove existing salary history.
- Import statement offers All statement dates or a custom From/To calendar range for CSV and supported M-Pesa PDF transaction candidates. Both endpoints are included; reversed/future dates and empty matches are explained. Preview excludes outside rows before duplicate checks, and file/account/date snapshots are revalidated before existing atomic imports. Source dates/amounts/references and dedup identity are preserved. Raw PDF text is not date-filtered; reviewed parsed rows use the same range/dedup pipeline. No month-count cap, schema change or instrumentation run.
- Import statement and Payroll details offer local PDF extraction on Android15/API35+, with a transient masked password retry and specific safe failure codes. Native extraction runs in a private isolated process without ledger/backup initialization. One bounded M-Pesa text-column profile offers editable transactions with explicit wallet/field confirmation, date filtering and existing atomic dedup. Unsupported/partial layouts offer no transaction candidates. Payslip suggestions include explicitly labelled employer/month and NSSF/NHIF/other known amounts, including adjacent label/value text cells. API24–34 keep CSV/manual entry; scanned OCR, arbitrary bank layouts and unsupported encryption remain unavailable. Passwords are not persisted or logged; no decrypted PDF is written. Limits: 2 MB, 40 pages, 100,000 text characters; no new library, permission or document upload.
- Unmerged work on `codex/backend-accuracy-repairs-20261020` adds an explicit route from a fully verified M-Pesa PDF to the existing Activity review/import flow. Informational rows stay in the statement archive; cash movements remain unclassified and subject to account/date selection, duplicate/possible-match review and the existing atomic write. On 20 October, the local Python parser passed the private sample; however, Android PDFBox on `Codex_Pixel_6_API_37` stayed on “Checking your document and transactions…” for over ten minutes of process CPU, with no ANR or review result. It was stopped before confirmation; Statement Activity remained empty. No financial values or identifiers were retained. This is a reproduced device-emulator latency failure, and the PDF-to-Activity route has not passed an Android review journey.
- Statement duplicate preview now uses a pre-indexed history window keyed by source reference and by account/amount/direction/local day; ambiguous equal-amount/day rows are still only possible matches. Bill-payment matching also avoids using a single unclassified payment to satisfy multiple bill schedules. A side-by-side `.local` debug package on `Codex_Pixel_6_API_37` scanned 31 SMS in the selected 30-day range; Activity showed 19 transactions after the first import and the same count after reimport. Synthetic M-Pesa examples appeared, including one uncategorized inflow; a KCB credit appeared as source-unknown and needs review because no KCB account was set up. The I&M synthetic message was not found in the October Activity list and remains unresolved. Full JVM tests pass for the current worktree; Android test sources compile. Physical Redmi acceptance remains unverified.
- Document-preview service/lifecycle and physical-device behavior are not verified while instrumentation remains paused. See docs/plans/pesatrack-document-review-design.md.
- Paycheck Analysis now has a dedicated Activity/Salary/Insights route with reviewed payroll summaries.
- Payroll outflow/rounding follow-up: the interpreter recognizes punctuated statutory abbreviations, student-loan/rounding labels and an explicit Outflows section, while a separate Calculations section never creates deductions. A reported deductions subtotal may exclude a separately labelled one-cent carry-forward; strict gross/net journal reconciliation still applies. Long M-Pesa PDFs now have 8 MiB, 160 pages and 500,000 characters with ordered 12k-character isolated-service messages, 90s timeout and 5,000 reviewed transaction candidates; CSV retains a 2 MiB file cap. Physical-device PDF layout support remains unverified. See docs/plans/payroll-outflows-and-large-pdf-import.md.
- Payslip field reconciliation extends on-device semantic parsing across commonly labelled earnings, net pay, metadata, explicit deductions sections and unfamiliar safe deduction labels. Unambiguous Total Cash Earnings can suggest gross cash pay; taxable pay remains separate. The review screen auto-prefills new payroll drafts, flags incomplete deduction arithmetic and never creates a synthetic balancing deduction. Only explicit user-reviewed payroll journal fields persist; source text and personal identifiers stay discarded. See docs/plans/paycheck-semantic-reconciliation.md.
 PDF selection no longer cancels on document-picker ON_STOP. Statement PDFs are classified before M-Pesa parsing so detected payslips route to Paycheck Analysis rather than yielding statement-currency errors; full raw PDF text is no longer rendered. Native PDF size cap is 3 MiB with the existing 40-page/100,000-character/API35 caps. Earnings breakdown suggestions (basic pay, housing allowance, cash/taxable totals) are preview-only, not yet persisted. Physical-device reliability is still unverified under the instrumentation pause. See docs/plans/paycheck-analysis-pdf-import-fix.md.

- Schema: **v40**
- Phase B evidence observations/links are additive and local-only. Manual and user-selected statement rows can persist immutable hashed provenance linked to an existing canonical transaction by strict account/amount/direction/time and reference rules. Ambiguous rows remain pending and do not alter income, spending, balance, or debts. Existing SMS/notification capture still owns canonical posting; comprehensive cross-source and historical backfill remains pending. Instrumentation is still paused. See docs/plans/pesatrack-2-phase-b-evidence-journal.md.
- `PesaTrackDatabase.get(...)` is the process-scoped database owner.
- Canonical financial-message ingestion is transaction-wrapped.
- Replay/idempotency and rollback are covered by Android tests.
- User-authoritative corrections must not be silently overwritten by replay.
- Unknown/ambiguous evidence must remain uncertain rather than being guessed.

### PDF latency and I&M message investigation

- The Statements M-Pesa PDF screen uses the bundled offline `pdfplumber` parser, separate from the API 35 isolated PDF text reader. The physical-row path was repeatedly cropping the full page for every cell. It now assigns page characters to the physical grid once, retains the existing source-cell ownership and reconciliation checks, and falls back to the crop path for unusual layouts. A local host run using the supplied statement completed with the same full-verification result in 7.7 seconds versus 49.6 seconds before the change. A 120-second page-checked budget now fails closed with a fixed timeout reason; no records are saved by parsing.
- The synthetic I&M message matched the bundled I&M payment template and extracted all four expected fields. It remained pending because the test profile has no user-owned I&M account. No canonical Activity transaction was created, preserving account ownership and ledger safety. No parser change was indicated.
- A rebuilt APK could not be produced in this shell: Gradle fails before task configuration with a JDK loopback/Unix-domain socket error on both installed JDKs. The optimization is locally tested, but it has not yet been installed or verified on the emulator. The existing `.local` app was reopened; its installed code predates this optimization.
## Payroll journal

- Salary overview now offers separate Payroll details / payslip review. User-reviewed employer/month gross/net, typed employee deductions and employer contributions live in a journal; no cash, account balance, debt or pay-cycle writes.
- Checked KES arithmetic; exact replay returns the existing employer/month record; conflicting replay requires explicit edit. Full stored snapshots protect edits/deletion, including after restored revisions. Historical source labels survive.
- Optional API35 PDF suggestions use exact labelled single amounts with aliases/conflicts left manual; field correction/review is mandatory. No arbitrary table/OCR/protected/API24 support. No raw document retained/uploaded.
- Additive schema39 and encrypted34–38 restore compatibility. Journal semantics are validated before restore staging/deletion. JVM and synthetic SQLite tests are provided; device migration/restore/UI execution is unverified under the instrumentation pause.
- Settlement links, multiple payouts/payslip aggregation and remittance/contribution balances remain planned. Reported net payable is never added to cash totals.

## Offline financial laboratory

- The Python financial **laboratory** (`tools/python_lab`) is development-only:
  fixed invented fixtures and read-only comparisons with Kotlin outputs, with
  no device SMS/ledger input or network/model integration. This laboratory
  code is not bundled in the app.
- Separately, the Android APK **does** embed Python 3.13 through Chaquopy for
  offline PDF extraction (`pdfplumber==0.11.9`). This does not send documents
  off-device. The current native build is ARM64-only with Android 7.0+ support;
  see `docs/acceptance/R2_ANDROID_COMPATIBILITY.md` for installation limits,
  pinned versus transitive dependencies, and unmeasured size contribution.
- Four contract groups cover sender/account ownership evidence, configured
  transfers, debt interpretation histories and remembered merchant identities.
  29 authored scenarios at eight monetary scales produce 232 regression cases;
  unchanged name-only cases are repeats, not independent message formats.
- Configured notification transfers require a unique sender-derived source and
  unique whole destination identifier. Body bank names and ambiguous accounts
  do not establish an own transfer. Existing shared-reference mirror matching
  remains available when complementary observations establish both sides.
- Explicit remembered merchant corrections normalize ordinary Unicode spaces,
  retaining exact-name and phone safeguards. Unknown merchant names do not
  automatically imply groceries or consent.
- Fresh-database Android histories verify lender separation, observed versus
  estimated outstanding debt, repayment replay and remembered-category consent.
  These do not diagnose a particular installed user's debt or repair previous
  account-review decisions. Voice entry is outside this change.
- Release readiness still requires current-head Android CI and physical-device
  acceptance with invented data. See `tools/python_lab/README.md` for commands,
  acceptance criteria and coverage limits.

## Remote enrichment privacy

- Raw SMS, amounts, balances, account numbers and transaction codes must never be sent to the enrichment Worker.
- Online merchant/entity lookup is **off by default**.
- A user can enable or disable online lookup from Settings.
- Only a descriptor that passes `EntityDescriptorPrivacyPolicy` may be sent.
- The Android client supplies a random install-scoped UUID solely for fair rate-limit partitioning; it is not authentication and contains no financial/device identity.
- The Worker applies both per-install/anonymous and edge-wide rate limits and fails closed if limiter bindings are unavailable.

## CI and APK publication

The Android CI workflow has three responsibilities:

1. `build`: Worker validation, unit tests, lint, debug APK assembly, then upload the APK as a workflow artifact.
2. `instrumentation`: run Android instrumentation only when explicitly requested through a manual workflow run with `run_instrumentation` enabled (default off).
3. `publish`: after successful build checks on a push to `main`, build a release-signed APK with the existing protected signing secrets and replace the `ci-apk` attachments with only `PesaTrack-Full.apk` and `PesaTrack-Update.apk`. These are identical signed APKs; signing/version compatibility checks fail closed. Missing secrets block publication. Manual review/build runs retain artifacts but cannot replace the rolling release. Physical-phone upgrade compatibility remains unverified.

R1 external-release device acceptance is **NOT RUN** for the current signed
candidate. `docs/acceptance/R1_DEVICE_ACCEPTANCE_TEMPLATE.md` now defines
repeatable M-Pesa PDF, limited Equity PDF, backup/restore, app-lock and signed
upgrade checks with explicit PASS/FAIL/NOT RUN outcomes. This is an acceptance
**plan**, not Android instrumentation or actual Redmi device evidence; the
rolling `ci-apk` channel remains a development preview.

N2 statement-feature admission is **ON HOLD** until R1 has actual signed-SHA
physical-phone PASS evidence and T1 has executed exact-candidate-SHA Android
persistence PASS evidence (migrations, backup, ingestion atomicity, replay,
debt and money aggregates). Existing supported import correctness and privacy
fixes can still proceed with their own tests and reviews; new sources,
assurance promotion and automatic statement-derived financial behavior cannot
be declared ready. The hold is a review policy, not an automated PR check.
See `docs/acceptance/N2_STATEMENT_FEATURE_GATE.md` and tracker issue #537.

PR updates and merges run build checks automatically. Marking a PR ready does not start another run. Android 7 security and API compatibility emulator suites are manual review tools; the former weekly compatibility schedule is disabled. Manual signed releases also default to build-only validation. Emulator validation is opt-in through run_instrumentation; when explicitly enabled, it must pass before signing. Agents must not start instrumentation based on an older plan without a current user request.

The build/test jobs require only read access to repository contents. Release write permission is scoped to the publish job.

## Phase 3C — Statement category boundary (29 October 2026)

M-Pesa Statements continue using the existing **exact receipt, account, amount
and bounded date** verification for approved Activity category projection. An
explicit one-off Statement correction has precedence; the reverse
`Remember in Activity + Statements` action requires its own verified receipt
and user consent. Bank statements such as Equity do **not** acquire these links
from matching names, amounts or dates alone.

The Equity/bank document view supports reversible **source-row-only** labels
in the existing `statement_category_labels_v2` table (expense labels for debits,
income labels for credits). They are annotations, not proven financial event
types. Bank PDF legs, cash totals, Activity, debts, source overlap and other
imported files remain unchanged. Missing bank references mean a full automatic
bank-to-Activity category bridge is deliberately **not yet available**. The
independent cross-product Insights report remains a future phase. See
`docs/superpowers/plans/2026-10-29-statements-phase3c-category-bridge.md`.

## Tests

Current repository coverage includes JVM tests plus Android instrumentation. Important existing test areas include:
- message relevance/extraction;
- corpus health;
- duplicate/mirror and replay behavior;
- debt and salary logic;
- migration;
- canonical ingestion atomicity;
- connected UI journeys;
- security backup/restore integration.

The next test expansion should add broader migration fixtures, performance benchmarks and repeatable physical-device acceptance. API-level emulator coverage remains available through explicit manual reviews.

## Repository and release hardening

- Android CI third-party actions are pinned to immutable commit SHAs.
- CI/deployment use an exact Wrangler version.
- Dependabot watches Gradle and GitHub Actions dependencies.
- `SECURITY.md`, `CONTRIBUTING.md` and `CODEOWNERS` define review/privacy expectations.
- The repository contains a privacy-policy source and a Play release checklist.
- SMS-permission surfaces provide an explicit disclosure before requesting historical SMS access.
- Release builds accept explicit version code/name inputs; a protected release identity and signed rolling APK already exist. Signing continuity and actual physical-phone upgrade acceptance remain release gates, independently of a successful workflow.
- Historical SMS import reports scan/match/insert progress, supports cooperative cancellation, and retains a short-lived checkpoint so interrupted imports can resume by SMS date/id without rescanning the completed portion. Activity review/duplicate work is now bounded to unresolved/recent rows, duplicate matching stops at the policy time window, and month/account lookups use v33 ledger indexes. Physical-device large-ledger measurement still remains.
- T4 first diagnostic slice: normal-process debug builds install Android StrictMode main-thread disk read/write warnings after backup recovery. It logs warnings without crashing; release builds and the isolated PDF process do not install it. Source wiring tests pass; runtime Logcat evidence, off-main-thread store-call migration and timed large-history lock measurements remain **not verified**.

## Release status

Not yet public-store ready. Remaining release blockers include:
- protect `main` with required CI checks;
- clean stale branches;
- verify signing-secret environment protection and independently recoverable offline signing-key custody; the Gradle wrapper and rolling signed APK already exist;
- obtain an actual PASS on the final-candidate-SHA R1 physical-device acceptance sheet and exact-SHA emulator persistence checks;
- publish the privacy policy at a stable HTTPS URL and complete Google Play READ_SMS / Financial features declarations;
- Redmi/Xiaomi real-history acceptance;
- performance hardening for long imports/large ledgers;
- architecture decomposition of the largest stores/screens.

## Architecture rule for next work

_Visual rhythm polish (3 November 2026; branch verification pending):_
The current native UI is receiving a bounded visual consistency pass:
shared text-weight and neutral-card tokens, a slimmer selected state within
the approved five-tab bar, more proportionate Plan/More controls, and 48dp
date/month/analytics tap areas. The purple identity, illustrated hero cards,
financial labels, account routes, stored values, statement evidence and
permissions are unchanged. The Accounts five-screen redesign has merged
through PR #604; this pass does not modify its screen files. A new JVM token
contract and the existing five-tab Compose navigation contract describe the
target dimensions. Local Gradle execution is blocked by the unavailable
Gradle 9.5 distribution; exact-head Android CI and Redmi font-scale/device
visual acceptance remain separate and cannot be claimed by source inspection.
See `docs/superpowers/specs/2026-11-03-visual-rhythm-polish.md`.

Improve architecture incrementally during approved feature and fix work: extract focused responsibilities only in related code, preserve financial behavior and tests, and avoid whole-app rewrites. Preserve the latest approved five visible bottom tabs Home / Activity / Plan / Accounts / More, with Accounts linked directly to its existing destination; do not revert to the old four-tab arrangement. Keep parser expansion evidence-driven.

## Owed to me history review

### Coordinated smart notifications (PR #378)

The existing opt-in Activity reminder from #360 now shares one worker, posted notification and daily budget with material account review, new They Owe Me payment review and occasional discovery. All phone categories are opt-in; existing Activity preferences and its seven-day unchanged-evidence pause are preserved. Quiet hours, quiet summaries, snooze, persisted dismissal, foreground/import suppression, current-evidence deep links and ledger-driven cancellation prevent routine nagging. Discovery defaults to an in-app Accounts card and stops after discovery/use/dismissal.

The manual phone-notification preview offers a one-time sample now or after approximately 1, 10, 20 or 30 minutes (1 minute selected by default). This is for appearance testing only; it does not change real reminder frequency or create financial records. Delivery depends on Android notification, channel, battery and floating-banner settings.

Payment prompts require a unique locally recorded phone, lending history predating a new live notification, and the existing journal's valid-source checks. Historical SMS/catch-up and statements never produce retrospective debt prompts. Loan/repayment actions open the existing explicit confirmation dialog; Gift/Other dismiss the suggestion without changing money records. Failed/interrupted SMS imports remain suppressed until a successful consented import. No new financial schema, parser, workflow, permission, telemetry, signing or statement changes. Exact CI and APK evidence are tracked in [PR #378](https://github.com/jameswaweru377-lab/PesaTrack/pull/378); instrumentation and physical-device banner/navigation acceptance remain paused and unverified.

Personal receivables use a separate local journal. Find in transactions searches imported M-Pesa and bank history by name or phone. Loans and possible repayments require explicit user confirmation; gifts/not-loan decisions are remembered per person. Bulk selection includes only eligible displayed outgoing rows and all selected records are previewed before an atomic save. Shared bills preserve the user's remaining expense category and fees; original cash movements are never duplicated. Activity exposes Owed to me/Repayments filters and debt labels. Schema 37 adds personal_receivable_review_exclusions; encrypted backups from schema 34–36 are bridged with missing tables empty.

Implementation verification is tracked in the history-review PR. Android instrumentation and device acceptance remain unrun unless explicitly requested. Build/lint/unit evidence does not prove physical-device migration or user journeys.

### Shared-bill refinement (implementation verification pending)

Activity now separates Money lent (full-payment recipient prefill) from Shared bill (blank person and amount, explicit existing-person/local-record selection). Shared bill retains the source category and requires a positive share strictly below the payment in both UI and atomic save. Detail and person history show the person, category, original bill and remaining own share; fees remain separate. Existing category allocations retain edit/remove access, but the new Split payment action is replaced by Shared bill. Existing partial loans are not guessed to be shared bills.

Explicit shared intent uses the existing journal event_key namespace shared:UUID; kind remains LENT, schema stays 37 and generic encrypted backup preserves the key. No previous journal rows are rewritten. Source snapshots are revalidated before entry save. No new permissions, telemetry or remote financial processing. Instrumentation remains off; new integration/journey fixtures may be compiled without being executed.

### Sender-first historical SMS privacy and import performance (21 November 2026, review branch)

`feature/privacy-first-sms-import-20261121` introduces an offline sender-first reader: the initial SMS provider projection requests only IDs, addresses and dates; only trusted financial sender IDs are selected in bounded body queries that bind both SMS ID and sender. The existing 38-bank sender directory, versioned message-pack sender aliases and explicit user-approved names in Import History form the allowlist. Unknown and personal senders are not read by the import reader; financial provider promotional messages may still be read locally but do not become transactions without relevant evidence. Salary candidate and original-message lookup reuse this reader; original-message lookup additionally filters transaction references in the trusted-ID provider query before retrieving bodies. Approval changes invalidate older partial-scan checkpoints and stop in-flight scans; revocation is synchronized with body reads. A second pass after account confirmation is skipped only after a confirmed complete scan with no unowned financial events; unknown/cancelled scans and duplicate unassigned credits still trigger reconciliation. Interrupted ownership replay leaves the account-review page retryable, with an explicit accounts-only path if message access remains unavailable. Existing pending-transfer reconciliation remains. Large-inbox device performance has not been measured.

No financial data deletion, schema migration, permission expansion, network service, signing or workflow change. Android `READ_SMS` still provides system-wide permission; sender restrictions are enforced within the app. Kotlin compilation, device-specific sender aliases, true scan-speed gains, and physical-phone acceptance must be separately verified before declaring this ready for release.

## B2 ownership and Activity review


Explicit ownership consent is separate from identity and account discovery. Legacy accounts require an explicit transfer-matching choice; optional profile name and full phone number are only hints. Activity offers user-reviewed bank-to-M-Pesa pairs only with two confirmed owned accounts, complementary transactions, a transaction-code cross-reference, identical recorded movement timestamps and uniqueness. Ordered three-name evidence is strong, two names require review, and this implementation confirms neither automatically. Confirmation preserves both source observations, fees, native observed balances and authoritative corrections; stale/ambiguous pairs cannot apply.

Schema v38 adds consent and pair decisions without backfill or ledger rewrites. Older supported encrypted v34–v37 backups migrate with empty consent. CSV import remains supported; PDF extraction, OCR and encrypted PDF import remain future phases. See the implementation tracker for exact validation and remaining acceptance gates.

B2 correction safety: either confirmed entry offers Undo transfer match. The saved pre-confirm projection restores both rows atomically, marks the match rejected, and removes only balance anchors copied by that match. Individual financial edits/deletion are guarded until undo; salary-cycle IDs remain rebuildable derived grouping. Added source/mirror mutation, rule/debt/exclusion, interrupted undo, encrypted restore, unrelated balance-anchor, replay and real detail-screen cancel/undo regressions. Review approved conditional on final-head CI; execution remains pending.

B2 review update: the user reinstated the instrumentation pause. Automatic B2 PR emulator execution has been removed; manual review remains opt-in only after a new explicit request. Final-head emulator and physical-device acceptance remain incomplete, independently of build/unit/lint success.

_22 December 2026: Phase 1 cash-flow labels and spending read safeguard (#860)_

Home explains recorded outflow separately from net cash movement. Activity identifies fees as recorded fees without assigning them to a provider. A malformed saved receivable share makes the affected period unavailable rather than reporting a guessed total; no stored rows are changed. Unused Plan overview parameters and unreachable legacy metric controls are removed. Nairobi clock changes are excluded from #861. Device acceptance remains pending.

_22 December 2026: Phase 2 Home, Activity and Reports (#861) candidate_

The Home dashboard uses existing trusted money-in and outflow values, an emerald Safe to Spend card, and fee-excluded category spending. Activity adds evidence-based M-Pesa and entry-fee filters and a weekly comparison. Reports adds a day view and merchant/biller payments, and keeps native local export. The five deferred Nairobi clock files, schema and permissions are unchanged. Device acceptance remains pending.

_22 December 2026: Phase 3 Plan and Accounts (#861) candidate_

Plan links existing Budget, Savings, Bills and Payday flows. Calendar-month budgets show spending, limit, a planned daily pace and exact over-limit status; weekly and pay-cycle budgets are not mixed into that card. Existing savings and bill evidence remain authoritative. Wallet cards distinguish older, estimated, recorded and missing balances; protected savings and liabilities stay separate. No historical, schema, permission or Nairobi clock changes. Device acceptance pending.

_22 December 2026: Phase 4 Onboarding, Settings and Profile (#861) candidate_

Welcome uses the emerald sample M-Pesa card; PIN and local profile still precede the historical SMS choice. Future live notifications require separate Android access and approved sources. Optional quick setup follows successful ownership setup and uses existing Salary, Pay Cycle and Budget screens. Grouped settings link existing reports, security, masking and backup. Profile uses current-revision Home evidence for its habits summary and exposes existing Accounts. No schema, permissions, identity inference or Nairobi clock changes. Device acceptance pending.

_22 December 2026: Phase 5 Quick Log and transaction details (#861) candidate_

Quick Log uses the existing manual entry store, duplicate token, owned-account selector, income/expense choice and category grid. Transaction details read a revision-keyed snapshot on IO, distinguish loading/missing/read failure, and load original SMS and merchant history on demand. Existing note, receipt, rule, category and split writes retain canonical policies and execute off the UI thread. Balance masking removes sensitive detail content until unhidden. Existing split accounting, schema, SMS access and five deferred Nairobi files are unchanged. Device acceptance pending.
