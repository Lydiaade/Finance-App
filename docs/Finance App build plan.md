# Finance App build plan

24 Dec 2026 · @Lydia

**Build the new design in 12 small tickets, starting with the screens your backend already supports.** You’ll have a new month screen after two tickets, and can stop at the end of any stage with a working app. The screens are on the [design canvas](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu).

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
| 12 | ISA allowance | Both | Small | In review (#57) |

Tickets 5 and 6 are done: the totals use segment roles, so segments can be renamed and merged safely. Your segments were tidied to 17 in six groups (Income, Giving, Essentials, Lifestyle, Other, Savings); the screens below use made-up names, so build them from the real ones.

## Stage 1: the new look

These four tickets give you the new look on the screens you’ll use most. They need only small backend changes.

### 1. Theme and navigation

- [ ] Export the screens from the design canvas and save them in `docs/design/`, because an AI session in the repo can’t see the canvas
- [ ] Put colours, font, spacing and button styles in one `theme.css`, set through Bootstrap’s own variables
- [ ] Remove the fixed `.btn` width in `App.css`
- [ ] Replace the top bar with a sidebar on desktop and a bottom bar on phones: Month, Transactions, Accounts, Settings
- [ ] Use `formatMoney` for every amount, so £2,645.10 never shows as £2645.1

Decided: self-host the Figtree font (the `@fontsource/figtree` package) so the app makes no outside requests. Until ticket 4 builds the Transactions page, the Transactions menu item opens the import and upload history pages.

**Done when:** every existing page uses the new menu and colours, and nothing scrolls sideways on a 390 px phone.

### 2. Month screen

Design: [desktop](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-MixDesktop) and [phone](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-MixPhone)

- [ ] Make the month screen the home page and remove the old Home page
- [ ] Show what’s left over, the money bar and its four amounts, using the existing `/dashboard` data
- [ ] Combine the budget groups into one table, with overspent segments first
- [ ] Keep the “check these are transfers” list, beside the payments to categorise
- [ ] Show the bar correctly when you’ve spent more than came in

Decided: when outgoings are more than money in, “Left over” shows as a red negative and the bar is scaled to what went out. “Of £X budget” and the budget table count spending segments only; tithe and saved have their own amounts.

**Done when:** the four amounts add up to the money that came in, and categorising a payment updates the page.

### 3. Set budgets

Design: [desktop](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-SetBudgets) and [phone](https://claude.ai/artifact/GWn4i29AF2UHisRi29ZEGu#artboard-SetBudgetsPhone)

- [ ] Return each segment’s average for the last three full months
- [ ] Save all changed budgets in one request, so they succeed or fail together
- [ ] Store whether a budget was entered per month or per year, so £1,200 a year still shows that way
- [ ] Add a savings target line at the top, using the existing Savings budget
- [ ] Move the carry-over switch here and remember the choice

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

- [ ] Give each segment a role: take-home pay, other income, tithe, spending, reduces spending, saved or transfer
- [ ] Set the role on existing segments from their current name and group, once
- [ ] Change `DashboardService` to use roles instead of names and group names
- [ ] Add the roles to `docs/finance-rules.md`
- [ ] Back up the database before running it

**Done when:** every past month shows the same totals as before, and renaming Salary changes none of them.

### 6. Merge, archive and groups

- [ ] Merge one segment into another, moving its transactions and payee rules in one step
- [ ] Preview what will move, and decide what happens when both segments have a budget
- [ ] Archive a segment: hidden from pick lists, still shown in past months
- [ ] Add, rename and reorder groups
- [ ] Block duplicate and blank names when adding a segment
- [ ] Cut the starting list to about 15 for new databases; merge your existing ones yourself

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

## Run each ticket with few AI credits

Use one fresh session per ticket, without the six-agent process. For tickets marked Both, do the backend first, then the frontend in a new session.

- **Get a separate review only for tickets 3, 5, 6, 10 and 11**, because they change your data or your totals.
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
