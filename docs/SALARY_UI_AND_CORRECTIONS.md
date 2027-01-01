# Salary and pay-cycle presentation

Salary is one page: the next payday, the last salary, six months of bars, your salary details and payslips. "See all" opens every recorded salary, where one can be removed. Setup asks who pays, the account, the usual amount, the days it usually comes and how money is counted; nothing is filled in that the person did not give.

From the first usual day, Home and the Salary page ask "Has your salary come?" with the usual amount ready. The day and time are kept in Kenyan time. A bonus or overtime is part of the one received amount and only noted beside it in `salary_extras`. More money within 14 days of a salary is extra income and never starts a pay cycle. Only money from the employer belongs here. Savings paid back are sorted in Review as "My savings": money in, but not income, salary or new saving. A salary belongs to the month its payday range starts in, so one that comes on the 1st does not skip the next payday.

Receipt dates use the Material calendar picker. UTC picker dates are read as the same calendar day in Kenya. Future dates are unavailable. The source matcher, not the amount alone, recognizes future matching payment messages. An expected payday does not invent a receipt.

Removal requires confirmation. A purely manual receipt is excluded from totals; an SMS-backed receipt (including a manual entry later enriched with its payment code) remains ordinary income. Salary boundaries are rebuilt atomically with the correction. The saved employer matcher remains enabled. Explicit user corrections survive message replay, and removed receipts are hidden from optional salary suggestions. Explicitly adding the same removed manual receipt restores its row rather than creating a duplicate. A captured payment whose salary label was removed blocks a duplicate manual entry; it can be marked as salary again from Activity.

Activity puts the date range, spending, separate fees, income and transfers above compact transaction rows. Category labels are readable, with an optional explanation of cycle boundaries. Home puts the account overview before the spending breakdown.

Validation added: timezone/calendar day tests; database removal, replay, late SMS and re-entry tests; Compose calendar, account grid, manual entry and confirmation tests. Android CI runs the full existing suite, lint and emulator checks. These checks do not replace verification on a physical phone.
