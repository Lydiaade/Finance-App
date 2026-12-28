import { render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import Accounts from "./Accounts";

function response(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
    text: () => Promise.resolve(""),
  });
}

function summary(id, name, accountType, balance, extra = {}) {
  return {
    id,
    name,
    bankName: null,
    accountType,
    mainAccount: false,
    balance,
    balanceFrom: 0,
    balanceFromDate: "2025-12-01",
    lastImportedAt: null,
    ...extra,
  };
}

function renderPage(accounts, status = 200) {
  global.fetch = jest.fn((url) => {
    if (url.includes("/isa/allowance")) {
      return response(200, {
        startYear: 2026,
        label: "2026/27",
        allowance: 20000,
        suggestedAllowance: null,
        paidIn: 3000,
        left: 17000,
        countingSegments: ["ISA"],
      });
    }
    if (url.endsWith("/accounts/net-worth")) {
      const total = Array.isArray(accounts)
        ? accounts.reduce(
            (sum, account) => sum + Math.round(account.balance * 100),
            0
          ) / 100
        : 0;
      return response(status, {
        netWorth: total,
        accountCount: accounts.length,
      });
    }
    return response(status, accounts);
  });
  render(
    <MemoryRouter>
      <Accounts />
    </MemoryRouter>
  );
}

test("accounts are grouped by type, each group with its total", async () => {
  renderPage([
    summary(1, "Everyday account", "CURRENT", 1842.16, {
      bankName: "Barclays",
      lastImportedAt: "2025-12-20T09:00:00",
      mainAccount: true,
    }),
    summary(2, "Credit card", "CREDIT_CARD", -312.4, {
      bankName: "Barclaycard",
    }),
    summary(3, "Cash ISA", "SAVINGS", 4200, { isaKind: "CASH" }),
    summary(4, "Student loan", "LOAN", -24100),
  ]);

  const everyday = await screen.findByRole("region", { name: "Everyday" });
  expect(within(everyday).getByText("£1,529.76")).toBeInTheDocument();
  expect(
    within(everyday).getByText("Barclays, imported 20 Dec 2025")
  ).toBeInTheDocument();
  expect(
    within(everyday).getByText("Barclaycard, updated 1 Dec 2025")
  ).toBeInTheDocument();
  expect(within(everyday).getByText("Main")).toBeInTheDocument();
  expect(
    within(everyday).getByRole("link", { name: /Everyday account/ })
  ).toHaveAttribute("href", "/accounts/1");
  expect(
    within(screen.getByRole("region", { name: "Savings" })).getByText(
      "Cash ISA"
    )
  ).toBeInTheDocument();
  expect(
    within(screen.getByRole("region", { name: "Borrowing" })).getAllByText(
      "-£24,100.00"
    )
  ).toHaveLength(2);
  expect(
    screen.queryByRole("region", { name: "Investments and pensions" })
  ).not.toBeInTheDocument();
  expect(await screen.findByText("£17,000.00 left")).toBeInTheDocument();
});

test("net worth is shown and equals the group totals added up", async () => {
  renderPage([
    summary(1, "Everyday account", "CURRENT", 1842.16),
    summary(2, "Credit card", "CREDIT_CARD", -312.4),
    summary(3, "Cash ISA", "SAVINGS", 4200, { isaKind: "CASH" }),
    summary(4, "Workplace pension", "PENSION", 12300),
    summary(5, "Student loan", "LOAN", -24100),
  ]);

  const netWorth = await screen.findByRole("region", { name: "Net worth" });
  expect(within(netWorth).getByText("-£6,070.24")).toBeInTheDocument();
  const groupTotals = [
    ...document.querySelectorAll(".account-group-total"),
  ].map((total) => Number(total.textContent.replace(/[£,]/g, "")));
  expect(
    groupTotals.reduce((sum, total) => sum + Math.round(total * 100), 0) / 100
  ).toBe(-6070.24);
});

test("an account with no bank or dates just shows its name", async () => {
  renderPage([summary(1, "Pot", "SAVINGS", 10, { balanceFromDate: null })]);

  const savings = await screen.findByRole("region", { name: "Savings" });
  expect(within(savings).getByRole("link")).toHaveTextContent(/^Pot£10\.00$/);
});

test("says how to start when there are no accounts", async () => {
  renderPage([]);

  expect(await screen.findByText(/No accounts yet/)).toBeInTheDocument();
  expect(screen.getByRole("link", { name: "Add account" })).toHaveAttribute(
    "href",
    "/accounts/new"
  );
});

test("shows an error with a retry when accounts can't load", async () => {
  renderPage("", 500);

  expect(
    await screen.findByText("Couldn't load your accounts.")
  ).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Retry" })).toBeInTheDocument();
});

test("an ISA is grouped with what it holds and labelled ISA", async () => {
  renderPage([
    summary(1, "Stocks and shares ISA", "INVESTMENTS", 8420, {
      isaKind: "STOCKS_AND_SHARES",
    }),
    summary(2, "General investments", "INVESTMENTS", 100),
  ]);

  const investments = await screen.findByRole("region", {
    name: "Investments and pensions",
  });
  const isa = within(investments).getByRole("link", {
    name: /Stocks and shares ISA/,
  });
  expect(within(isa).getByText("ISA")).toBeInTheDocument();
  expect(
    within(
      within(investments).getByRole("link", { name: /General investments/ })
    ).queryByText("ISA")
  ).not.toBeInTheDocument();
});

test("ISAs whose kind isn't set are listed with a link to choose it", async () => {
  renderPage([
    summary(1, "Old ISA", "SAVINGS", 500, { isaKind: "NOT_SET" }),
    summary(2, "Rainy day", "SAVINGS", 100),
  ]);

  const note = await screen.findByRole("alert", { name: "ISAs to check" });
  expect(within(note).getByRole("link", { name: "Old ISA" })).toHaveAttribute(
    "href",
    "/accounts/1/edit"
  );
  expect(
    within(note).queryByRole("link", { name: "Rainy day" })
  ).not.toBeInTheDocument();
});

test("without ISAs to check there's no note", async () => {
  renderPage([summary(1, "Rainy day", "SAVINGS", 100)]);

  await screen.findByRole("region", { name: "Savings" });
  expect(
    screen.queryByRole("alert", { name: "ISAs to check" })
  ).not.toBeInTheDocument();
});
