# Finance App build plan

27 Dec 2026 · @Lydia

**Tickets 1 to 14, 17 and 18 are done. Ticket 19, ISAs that are also savings or investments, is next. Two are left for later: payslips and the tax view.** The app works at the end of every ticket, so you can stop after any of them. The screens are on the [design canvas](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu).

## Tickets at a glance

| # | Ticket | Work | Size | Status |
| --- | --- | --- | --- | --- |
| 1 | Theme and navigation | Frontend | Small | Done (#48) |
| 2 | Month screen | Frontend | Medium | Done (#49) |
| 3 | Set budgets | Both, with a separate review | Medium | Done (#50) |
| 4 | Transactions and imports | Both | Medium | Done (#51) |
| 5 | Segment roles | Backend | Medium | Done (#45) |
| 6 | Merge, archive and groups | Both | Medium | Done (#46) |
| 7 | Segments and payee rules screens | Both | Medium | Done (#52) |
| 8 | Flexible accounts | Backend | Medium | Done (#53) |
| 9 | Accounts screens | Both | Medium | Done (#54) |
| 10 | Column matching | Both | Large | Done (#55) |
| 11 | Dated balances and net worth | Both | Medium | Done (#56) |
| 12 | ISA allowance | Both | Small | Done (#57) |
| 17 | Linked transfers | Both, with a separate review | Medium | Done (#60) |
| 13 | Overview tabs and month insights | Both | Medium | Done (#61) |
| 14 | Year view | Both | Medium | Done (#62) |
| 18 | More date formats in bank files | Both | Small | Done (#69) |
| 19 | ISAs that are also savings or investments | Both, with a separate review | Medium | In review |
| 15 | Payslips and tax rates | Both, with a separate review | Large | Later |
| 16 | Tax view | Both | Medium | Later |

**Ticket 19 is next.** Tickets 15 and 16, the tax work, are left until later; build 15 before 16.

Tickets 5 and 6 are done: the totals use segment roles, so segments can be renamed and merged safely. Your segments were tidied to 17 in six groups (Income, Giving, Essentials, Lifestyle, Other, Savings); the screens below use made-up names, so build them from the real ones.

## Stage 1: the new look

These four tickets give you the new look on the screens you’ll use most. They need only small backend changes.

### 1. Theme and navigation

- [x] Export the screens from the design canvas and save them in `docs/design/`, because an AI session in the repo can’t see the canvas
- [x] Put colours, font, spacing and button styles in one `theme.css`, set through Bootstrap’s own variables
- [x] Remove the fixed `.btn` width in `App.css`
- [x] Replace the top bar with a sidebar on desktop and a bottom bar on phones: Month, Transactions, Accounts, Settings
- [x] Use `formatMoney` for every amount, so £2,645.10 never shows as £2645.1

Decided: self-host the Figtree font (the `@fontsource/figtree` package) so the app makes no outside requests. Until ticket 4 builds the Transactions page, the Transactions menu item opens the import and upload history pages.

**Done when:** every existing page uses the new menu and colours, and nothing scrolls sideways on a 390 px phone.

### 2. Month screen

Design: [desktop](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-MixDesktop) and [phone](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-MixPhone)

- [x] Make the month screen the home page and remove the old Home page
- [x] Show what’s left over, the money bar and its four amounts, using the existing `/dashboard` data
- [x] Combine the budget groups into one table, with overspent segments first
- [x] Keep the “check these are transfers” list, beside the payments to categorise
- [x] Show the bar correctly when you’ve spent more than came in

Decided: when outgoings are more than money in, “Left over” shows as a red negative and the bar is scaled to what went out. “Of £X budget” and the budget table count spending segments only; tithe and saved have their own amounts.

**Done when:** the four amounts add up to the money that came in, and categorising a payment updates the page.

### 3. Set budgets

Design: [desktop](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-SetBudgets) and [phone](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-SetBudgetsPhone)

- [x] Return each segment’s average for the last three full months
- [x] Save all changed budgets in one request, so they succeed or fail together
- [x] Store whether a budget was entered per month or per year, so £1,200 a year still shows that way
- [x] Add a savings target line at the top, using the existing Savings budget
- [x] Move the carry-over switch here and remember the choice

Decided: the savings target is the Savings segment’s budget. “From £X available” uses the average available income over the last three full months. Carry-over becomes a setting stored on the server, so every screen and device use the same totals.

**Done when:** you can change several budgets from a chosen month in one save, and earlier months don’t change.

### 4. Transactions and imports

Design: [transactions](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-Transactions), [add one](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-AddTransaction) and [import](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-Import)

- [x] Add a paged endpoint for all accounts, reusing the filters in `TransactionSpecifications` and adding search
- [x] Build the shared transaction list, with segment changes made in the row
- [x] Put import, its results and past imports on one page
- [x] Ask for confirmation before undoing an import

Decided: saving a payee rule becomes optional, with “Always use this for [payee]” ticked by default (today a rule is always saved). A transaction’s type is changed in its row, next to the segment. “Columns already matched” stays hidden until ticket 10.

Built: the Transactions page opens on all months, so it isn't empty before this month's file is imported. The old upload pages redirect to the Import page. Add transaction asks “What happened?”, and “Moved between my accounts” saves a transfer out of the chosen account; the Type picker moved to the transaction's row.

**Done when:** you can find any transaction by payee, month, account or segment from one page.

## Across tickets

Decided: giving a transaction a segment with the Savings or Transfer only role sets its type to Transfer, so a payee rule for savings counts as saved without a second step. The designs leave out empty, loading and error states; add them as each screen is built.

## Stage 2: segments you can change safely

Ticket 5 comes first because it separates a segment’s name from how it counts.

### 5. Segment roles

- [x] Give each segment a role: take-home pay, other income, tithe, spending, reduces spending, saved or transfer
- [x] Set the role on existing segments from their current name and group, once
- [x] Change `DashboardService` to use roles instead of names and group names
- [x] Add the roles to `docs/finance-rules.md`
- [ ] Back up the database before running it

**Done when:** every past month shows the same totals as before, and renaming Salary changes none of them.

### 6. Merge, archive and groups

- [x] Merge one segment into another, moving its transactions and payee rules in one step
- [x] Preview what will move, and decide what happens when both segments have a budget
- [x] Archive a segment: hidden from pick lists, still shown in past months
- [x] Add, rename and reorder groups
- [x] Block duplicate and blank names when adding a segment
- [x] Cut the starting list to about 15 for new databases; merge your existing ones yourself

**Done when:** merging Groceries into Food leaves every monthly total unchanged.

### 7. Segments and payee rules screens

Design: [segments](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-Segments), [merge](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-Merge) and [payee rules](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-Rules)

- [x] Show segments in groups that open and close
- [x] Put rename, merge, move, role and archive in a menu on each row
- [x] Let payee rules be edited, and show how often each is used

Needs small backend additions: a transaction count for each segment, and a usage count and pattern editing for payee rules. Do ticket 3 first, because budgets move off this screen. Decided: keep Delete in the row menu, for unused segments only.

Built: Settings has Segments and Payee rules tabs. Groups start closed and the app remembers which you open; each group has its own menu (rename, move up or down, delete when empty). Merge is its own page. The Payee rules tab lists exact rules (made from a transaction) as well as “contains” rules. “Times used” counts the transactions a rule matches that are in its segment, and editing a rule doesn't change transactions already categorised. The old budget column is gone from this screen.

**Done when:** every segment can be renamed directly, including unused ones.

## Stage 3: accounts and imports for any bank

After this stage, adding a new bank needs no code.

### 8. Flexible accounts

- [x] Let the bank be any name instead of a fixed list
- [x] Add account types: current, credit card, savings, ISA, investments, pension and loan
- [x] Make the sort code and account number optional
- [x] Add an endpoint to edit name, bank, type and main account
- [x] Save the main account choice, which is ignored today
- [x] Update the rule that spots money moved into savings, so it covers ISAs and investments too

Built: accounts saved as Debit or Credit read as Current and Credit card, with no data change needed. The edit endpoint also takes the sort code and account number; a field left out keeps its value, and a blank one clears it. A suggested bank typed in any case is saved as suggested, so “BARCLAYS” becomes “Barclays” when the account is next edited. A new account is only the main one when that box is ticked. Imports check only the parts an account has, so an account with neither isn't checked until column matching (ticket 10). Pension accounts count as holding savings too.

**Done when:** your existing accounts still work, and a credit card can be saved with no sort code.

### 9. Accounts screens

Design: [accounts](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-Accounts), [one account](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-Account) and [add or edit](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-AddAccount)

- [x] Group accounts by type, with a total for each group
- [x] Use one form for adding and editing
- [x] Keep the form filled in and show the reason if saving fails
- [x] Leave net worth and ISA allowance off until tickets 11 and 12

Built: groups are Everyday (current accounts and credit cards), Savings (savings and ISAs), Investments and pensions, and Borrowing. Each account shows “imported” with its last import date, or “updated” with its balance date if it has never been imported, so the form leaves out “How will you keep it up to date?”. Deleting an account moved into the edit form, behind a confirmation. The account page lists its transactions; segments are changed on the Transactions page, which the account page links to with that account chosen. The old account pages and links redirect to the new ones.

Needs small backend additions: one account’s money in, money out and moved to savings for a month, and each account’s last import date.

**Done when:** you can add an account, rename it and see both changes without refreshing.

### 10. Column matching

Design: [match the columns](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-MatchColumns)

Run this as two sessions: backend, then frontend. You need one sample file from your credit card and one from Halifax, with personal details removed.

- [x] Save a column match for each account: date, payee, amount, note, date format and whether purchases are positive
- [x] Support files with separate money in and money out columns
- [x] Give Barclays accounts their current match automatically
- [x] Check the account number only when the file and the account both have one
- [x] Show the matching screen the first time a new layout is imported

Built without real sample files: tested against made-up files in the usual card and Halifax layouts. A Barclays file is recognised by its columns and an Account cell holding a sort code and account number, and keeps its own rules (payee and memo split, sort code and account number check). Other files can also say which column is the account number and the bank's kind of payment. Masked account numbers (XXXX1234) match on their last digits. The matching screen also asks how dates are written, and shows the purchases choice only when there's one amount column.

The design doesn’t yet show the date format choice or separate money in and money out columns. Keep Barclays’s payee and memo split (one column, separated by tabs) as part of its preset.

**Done when:** Barclays files import as before, and your card file imports with purchases counted as spending.

### 18. More date formats in bank files

- [x] Read full month names (27 February 2026) as well as short ones
- [x] Read dates with a time and time zone (2026-07-28 20:39:32+00:00), using the date it was in the UK
- [x] Read dates that can only mean one thing whatever format is saved, so accounts already matched need no change

Built: the date reading and guessing are in `DateFormatOption`. The saved format now only decides between day first and month first (05/06/2026).

**Done when:** files from both banks import with no rows skipped for their date, and a payment just after midnight in summer lands on the right day.

## Stage 4: net worth and ISA allowance

These replace the last parts of the spreadsheet.

### 11. Dated balances and net worth

- [x] Record a balance and date for accounts with no files, keeping the history
- [x] Calculate net worth from every account, with loans and card balances taken off
- [x] Show when each balance was last updated

Built: every account has Update balance and a balance history on its page; the latest dated balance (opening or recorded) is what the balance is worked out from, with later transactions added. A balance on a date is the end of that day. Card and loan balances are entered as the amount owed and saved as negative; a loan always counts as owed. Changing the balance moved out of the edit form, so earlier balances are kept. Net worth is the Accounts screen's balances added up.

**Done when:** net worth equals the group totals on the Accounts screen.

### 12. ISA allowance

- [x] Store the allowance for each tax year
- [x] Add up new money paid into every ISA from 6 April to 5 April
- [x] Leave out growth and transfers between ISAs

Built: segments can be marked “Count towards ISA allowance” in Settings. Money going out in those segments from any account except an ISA counts as paid in, so the ISAs themselves don’t need files. The allowance is entered for each tax year on the Accounts screen, with last year’s suggested. Known limits are in docs/finance-rules.md.

**Done when:** the amount paid in matches your own ISA records for this tax year.

### 19. ISAs that are also savings or investments

Design: [add an account](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-AddAccount) and [accounts](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-Accounts)

An ISA is a tax wrapper around savings or investments, not a type of its own. Today an account is either an ISA or one of those, so a stocks and shares ISA is grouped with savings.

- [x] Take ISA out of the account types, and add an optional kind of ISA: cash, Help to Buy, stocks and shares, or Lifetime
- [x] On the add and edit forms, show “This is an ISA” only for Savings and Investments. Existing accounts can be changed at any time, keeping their transactions and balances, and the ISA allowance is worked out again from their past moves. Savings offers cash, Help to Buy and Lifetime; Investments offers stocks and shares and Lifetime. Refuse any other pairing in the backend too
- [x] Add a Flyway migration that turns existing ISA accounts into Savings with the kind “not set”, and ask for the type and kind on the Accounts screen. Never guess from the name
- [x] Use the kind of ISA instead of `BankAccountType.ISA` in `MoveRules` and `IsaService`. Money into any ISA counts as saved and towards the allowance, each once
- [x] Group ISAs with the savings or investments they hold, with an ISA label beside the name, and list what was paid into each ISA under the allowance
- [x] Show the £4,000 Lifetime ISA limit, which is part of the overall allowance. Store it by tax year like the allowance
- [x] Update rule 7, the accounts table in `docs/finance-rules.md` and the Help page

Built: the kind of ISA is `BankAccount.isaKind` (`IsaKind`), added by `V4__isa_kind.sql`, which also holds the Lifetime ISA limit on `isa_allowances`. `MoveRules` and `IsaService` check the kind instead of the account type.

**Done when:** net worth, saved and ISA allowance used are the same before and after the migration, and a stocks and shares ISA shows under Investments and still uses the allowance.

## Stage 5: transfers, insights and tax

Tickets 17, 13 and 14 are done. Tickets 15 and 16 are left until later.

### 17. Linked transfers

Design: [transactions](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-Transactions) and [move between accounts](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-AddTransfer)

Do this first, because the accounts chart in ticket 14 relies on it. Today a transaction can be typed as a transfer, but the app doesn’t know which account the money went to.

- [x] Link the two sides of a transfer, so each one knows the other account
- [x] Ask for From and To when adding money moved between accounts
- [x] After an import, suggest pairs: the same amount out of one account and into another within 3 days
- [x] Let people link a pair or say it’s not the same, and never link without asking
- [x] When the other account has no bank file, add its side automatically. If a file brings that side in later, match it on account, amount and date. The current duplicate check also compares payee and note, so it would add it twice
- [x] Let a payee rule say which account the money goes to
- [x] Work out how a move counts from the two account types: into savings, ISAs, investments or a pension is saved, and paying off a card or loan is neither spending nor saving. Transfers that aren’t linked keep counting by their segment
- [x] Count a move into an ISA towards the allowance because of the account it went to. Keep the “Count towards ISA allowance” setting for moves that aren’t linked, and never count a move twice
- [x] Show “Moved to” or “Moved from” and the account name in the transaction list
- [x] Undoing an import unlinks its transfers. Keep the other side if it came from a file or was typed in, and remove it if the app added it

Decided: a linked move has no segment; it shows “Moved to” or “Moved from” and the account instead. The savings target on Set budgets is compared with the month’s whole Saved total. Money moved back out of savings still reduces saved. An account “with no bank file” is one that has never had a file imported.

Built: a transaction is made a move by choosing “Moved to” or “Moved from” an account in its segment list (on Transactions, and in payee rules). Two sides each marked as a move to the other’s account link up to 10 days apart. Adding a move uses a payment already imported (same amount, within 3 days) instead of adding it twice, and says so.

**Done when:** moving £500 from Everyday to Savings changes both balances, leaves net worth and spending the same, and counts as saved once, whether you import one file or both.

### 13. Overview tabs and month insights

Design: [desktop](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-MixDesktop) and [phone](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-MixPhone)

- [x] Rename Month to Overview in the menu, and add Month and Year tabs at the top of the page
- [x] Add a setting to each segment: spread through the month (food), or set aside (bills, holidays). Save it like the ISA setting: in the segment’s menu, and kept when segments merge
- [x] Show what’s left to spend: all budgets left, including money carried over, minus the set aside ones and any spending without a budget. Divide it by the days left, counting from the latest import
- [x] Mark today’s date on the spread budgets, and say when one is on course to go over: spent so far ÷ days gone × days in the month
- [x] Show what’s different: each segment against its average by the same day over the last 3 months, biggest change first
- [x] Open a segment to see its top payees
- [x] For a finished month, lead with what’s left over and what was different. Hide left to spend and today’s markers
- [x] Update the tithe, spent and saved colours in `theme.css` to `#6478BE`, `#D07A35` and `#2F9E80`, which are easier to tell apart

Decided: the Tax tab stays hidden until ticket 16. New segments are “spread through the month” until marked “set aside”.

Built: the Year tab, like the Tax tab, appears when its ticket (14) is built, so there are no tabs yet. Left to spend and the today markers show for this month once it has budgets; days left count from the day after the latest import. “On course to be over” shows for spread budgets not yet over. What’s different compares spending so far with the same days of the 3 months before (a finished month whole), and opening a segment shows its top two payees and the rest added up.

**Done when:** left to spend equals the Left column added up without the set aside budgets, minus any spending without a budget.

### 14. Year view

Design: [tax year](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-Year), [calendar year](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-YearCalendar) and [phone](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-YearPhone)

- [x] Add one endpoint that takes a start month and returns 12 months: each account’s balance at the end of each month, each month’s totals, and spending by segment and month
- [x] Work out a past balance, because the app only works out today’s now. Start from the nearest balance entered, plus or minus the transactions between. Leave a gap where there’s no data
- [x] Load the year’s transactions once, instead of running the month calculation 12 times, because each run loads everything since your first budget
- [x] Draw one line for each account with Recharts, which is already installed, and show exact amounts on hover or tap
- [x] Show net worth, how much it has changed and what changed it
- [x] In the tax year view, show the ISA allowance left from `GET /isa/allowance?taxYear=`. If no allowance is entered for that year, link to the Accounts screen
- [x] Show the year’s money bar using the existing `MoneyBar` component, spending by segment and the monthly table
- [x] Add a switch between tax year (April to March) and calendar year (January to December), and remember the choice. Leave future months empty, and let people move between years

**Done when:** the latest net worth equals the Accounts screen, and every yearly total equals its month screens added together.

Decided: “Pension, interest and growth” in What changed it is the change in net worth that the other lines don’t explain.

Built: endpoint `GET /dashboard/year?start=yyyy-MM`. A past balance comes from the nearest balance entered, before or after (the earlier one on a tie); months before an account’s first balance or transaction are gaps. This month’s point is today’s balance, as on the Accounts screen. The net worth change only counts accounts with a balance at both ends, and the page names any it leaves out. Each loan gets its own line in What changed it; credit cards fall into the last line. Recharts was reinstalled (it was removed in #58). Up to 8 accounts are drawn, keeping the largest, each with a fixed colour checked for colour blindness; the table lists every account.

To fill in earlier months, enter old balances from your spreadsheet with Update balance and their real dates.

### 15. Payslips and tax rates

Design: [add a payslip](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-AddPayslip)

Left until later. Bank files only show take-home pay, so the tax view needs payslips.

Decided for when it's built: the payslip form also asks for the student loan plan (remembered from the last payslip) and optional taxable benefits. Each tax year's rates are in their own file in the backend's resources, not in the code. The calculation is a separate Java package in the backend with no database access, for England only. The ISA allowance stays entered on the Accounts screen.

- [ ] Save each payslip: pay date, gross pay, tax code, pension, income tax, National Insurance, student loan and taxable benefits
- [ ] Keep each tax year's rates in its own file, starting with 2025/26 and [2026/27](https://www.gov.uk/guidance/rates-and-thresholds-for-employers-2026-to-2027)
- [ ] Write the tax calculation as its own package with no database access, so it can become a separate app later
- [ ] Cover the three ways a pension can be paid, the 40% and 45% bands, and the allowance shrinking above £100,000
- [ ] Match each payslip to the salary payment in the bank

**Done when:** the calculation matches a real payslip to within £1. Keep real payslips out of the repo, because it is public.

### 16. Tax view

Design: [desktop](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-Tax) and [phone](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-TaxPhone)

Left until later. Do this after ticket 15.

- [ ] Add the Tax tab, covering 6 April to 5 April by pay date
- [ ] Show where gross pay went, the tax bands and the room left before the next one
- [ ] Compare payslips with the expected deductions, and flag anything more than £1 out
- [ ] Let tithe and offering be marked as Gift Aid, as a segment setting like the ISA one, and show what can be claimed back: £25 for every £100 taxed at 40%
- [ ] Show the ISA allowance left near the top, the same way as the Year view
- [ ] Say that the figures are estimates

**Done when:** a finished tax year matches your P60.

## Run each ticket with few AI credits

Use one fresh session per ticket, without the six-agent process. For tickets marked Both, do the backend first, then the frontend in a new session.

- **Get a separate review only for tickets 15 and 17**, because they change your data or your totals.
- **Give it only the screens it needs.** Name the one or two files in `docs/design/` for that ticket.
- **Match the design’s look, not its code.** Build it with your React and Bootstrap components.
- **Check each screen yourself** on desktop and at phone width before merging.

### Prompt to copy

```text
Ticket: [number and title]
Tasks: [paste the checklist]
Done when: [paste the line]
Design: docs/design/[file]. Match the look using our existing React and
react-bootstrap components and theme.css.
Rules: read docs/finance-rules.md if this changes any money total.
Leave alone: anything not listed above.

Work in this session without other agents. Give me a plan of up to 8 lines
and wait for my OK. Then make the change with tests, run only the related
tests while building, and run the full suite once at the end.
```
