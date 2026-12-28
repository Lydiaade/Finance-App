# Finance rules

The categories, accounts and money rules the app is built around. They replace the original Excel tracker, so nobody needs to open it to build a feature. Read this before changing anything that calculates money totals.

This repo is public: keep balances, salary and account numbers out of this file.

## Starting segments

| Group | Segments |
| --- | --- |
| Income | Salary, Other income |
| Giving | Tithe |
| Essentials | Bills, Supermarket, Transport, Home and learning |
| Lifestyle | Eating out, Shopping, Leisure, Personal care, Holidays |
| Other | Repayments from others, Credit card payment, Other |
| Savings | Savings, Investments |

The app creates these groups and segments on its first startup (`StartingSegments.java`, kept in sync with this table). On the Segments page, segments can be renamed, merged (moving their transactions, payee rules and budgets, with budgets for the same month added together) or archived (hidden from pickers but kept for history), and groups can be added, renamed and reordered. Only unused segments can be deleted. After a merge, carry-over is worked out from the combined budget history. It can differ slightly from the two segments' separate carry-overs: if the segment you merged away had stopped budgeting (£0) while the target still had a budget, its leftover from before the stop carries on; and the target's spending from before its own budget started now counts against the combined budget.

### Segment roles

Each segment has a role, and the monthly totals use the role, never the segment or group name, so renaming or regrouping a segment can't change the totals. New segments are Spending until you change them.

| Role | How it counts | Starting segments |
| --- | --- | --- |
| Take-home pay | Income; the base for the savings rate | Salary |
| Other income | Income | Other income, Gifts received |
| Spending | Spending (refunds reduce it) | Most segments |
| Repayment | Money in reduces spending (rule 2) | Repayments from others |
| Giving | Tithe, kept apart from spending (rule 1) | Tithe |
| Savings | Transfers count as saved (rule 3) | Savings, Investments |
| Transfer only | Counted nowhere, for example paying off the card | Credit card payment |

Moves to savings and card payments should be typed Transfer; the monthly review lists Savings and Transfer only segments that aren't.

- Moving a segment that is still Spending into the Income, Giving or Savings group gives it that group's role. A role you've chosen is kept.
- Changing a role recalculates every month, including past months and budget carry-over, because the totals are always worked out from the current roles.

## Accounts and pots

| Type | What to track |
| --- | --- |
| Everyday | Two current accounts and a credit card |
| Savings | Personal, high interest, holiday and long-term savings, and the cash and Help to Buy ISAs |
| Investments | The stocks and shares ISA |
| Long term | Workplace pensions |
| Debt | Student loan and credit card balance |

An ISA isn't a type of account: it's a Savings or Investments account marked "This is an ISA", with its kind. Savings can be a cash, Help to Buy or Lifetime ISA; Investments can be a stocks and shares or Lifetime ISA. An ISA is grouped, and counted as saved, with the savings or investments it holds. Accounts that were the old ISA type became Savings with the kind not set, until it's chosen on the Accounts screen; they still count as ISAs. An account can be changed to or from an ISA at any time, keeping its transactions and balances.

## Rules

1. **Available income** is take-home pay plus other income, minus tithe.
2. **Spending** is every purchase on any account, minus refunds and money others pay back. Transfers are excluded.
3. **Saved** is money moved into savings and investments, minus money moved back out. A move between two of your accounts that's linked (or marked as a move to an account) counts from the two account types: into savings, an ISA, investments or a pension is saved, back out again takes it off, and paying off a card or loan, or moving between two everyday accounts, is neither spending nor saving. It's counted once, on the side in the account that doesn't hold savings, in that side's month; until that side is known, on the only side there is. Moves that aren't linked or marked keep counting by their segment.
   - **Matching the two sides.** The same amount out of one account and into another within 3 days (5 for a payment into a credit card) could be a move. It's linked without asking only when something else shows it is one (a payee rule, the other account's bank in the payee, or a card's "payment received"), neither side has been given a segment or a type other than Transfer, and only one account fits. A clue on one side only, like "payment received", is enough only when there's a single payment it could be. Everything else is suggested. A payee rule names one account, so its account is a guess that a clear match overrides; an account you chose yourself never is. A link you undo isn't made again.
4. **Left over** is available income, minus spending, minus saved.
5. **Savings rate** is saved divided by take-home pay. Pension payments are left out because they come out before take-home pay.
6. **Net worth** is all account, investment and pension balances, minus debts. Card and loan balances are what's owed, so they count as negative; a loan always does, even if entered without the minus. Net worth is the Accounts screen's balances added up, so it equals the group totals.
   - **An account's balance** is worked out from its latest dated balance (the one entered when it was added, or one entered since with Update balance), plus the transactions after that date. A balance on a date is the balance at the end of that day, so that day's transactions are already in it. Earlier balances are kept as a history.
7. **ISA allowance used** counts new money paid into every ISA (any account with a kind of ISA). Growth and transfers between ISAs don’t count. In the app, money counts when it goes out of any account except an ISA in a segment marked “Count towards ISA allowance”, so money from savings, investments or a card counts as new money. Money taken back out doesn’t give allowance back. Known limits: a payment into an ISA from an account not in the app isn’t seen, and flexible ISAs, where withdrawals can be paid back without using allowance, aren’t handled. The allowance for each tax year is entered in the app. The Accounts screen lists what moved into each ISA; money counted by its segment doesn't say which ISA it went to, so it's shown on its own. The Lifetime ISA limit is part of the allowance, not extra to it, and is entered for each tax year like the allowance (£4,000 is suggested when no earlier year has one). Because the allowance is worked out from the moves each time, changing an account to or from an ISA changes what counts, including for past months.
8. **A tax year** runs from 6 April to 5 April. The monthly view uses calendar months, April to March.
9. **Limits and rates** are stored by tax year, never fixed in the code.
