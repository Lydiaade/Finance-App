# Finance rules

The categories, accounts and money rules the app is built around. They replace the original Excel tracker, so nobody needs to open it to build a feature. Read this before changing anything that calculates money totals.

This repo is public: keep balances, salary and account numbers out of this file.

## Starting segments

| Group | Segments |
| --- | --- |
| Income | Salary, Other income, Gifts received |
| Giving | Tithe |
| Bills | Phone, TV and broadband, Subscriptions |
| Food | Supermarket, Eating out |
| Transport | Travel card, Other transport, Car |
| Travel | Travel and holidays |
| Leisure | Shopping, Fitness, Hobbies |
| Personal care | Hair, Hygiene and health, Pampering |
| Home and learning | Home and property, Learning and development |
| Other | Cultural expenses, Cash withdrawal, Repayments from others, Extra student loan payments, Other |

The app has no groups today: a segment is only a name. They are planned as part of the monthly dashboard work.

## Accounts and pots

| Type | What to track |
| --- | --- |
| Everyday | Two current accounts and a credit card |
| Savings | Personal, high interest, holiday and long-term savings |
| ISAs | Help to Buy ISA, cash ISA, and stocks and shares ISA |
| Long term | Workplace pensions |
| Debt | Student loan and credit card balance |

## Rules

1. **Available income** is take-home pay plus other income, minus tithe.
2. **Spending** is every purchase on any account, minus refunds and money others pay back. Transfers are excluded.
3. **Saved** is money moved into savings and investments, minus money moved back out.
4. **Left over** is available income, minus spending, minus saved.
5. **Savings rate** is saved divided by take-home pay. Pension payments are left out because they come out before take-home pay.
6. **Net worth** is all account, investment and pension balances, minus debts.
7. **ISA allowance used** counts new money paid into every ISA. Growth and transfers between ISAs don’t count.
8. **A tax year** runs from 6 April to 5 April. The monthly view uses calendar months, April to March.
9. **Limits and rates** are stored by tax year, never fixed in the code.
