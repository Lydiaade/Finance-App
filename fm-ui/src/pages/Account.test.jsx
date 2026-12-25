import { act, fireEvent, render, screen, within } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import Account from "./Account";

function response(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
    text: () => Promise.resolve(""),
  });
}

const summaries = [
  {
    id: 1,
    name: "Everyday account",
    bankName: "Barclays",
    accountType: "CURRENT",
    mainAccount: true,
    balance: 1842.16,
    balanceFrom: 1000,
    balanceFromDate: "2026-11-01",
    lastImportedAt: null,
  },
];

function row(id, paidTo, amount, segment, type = "SPENDING") {
  return {
    id,
    date: "2025-12-20",
    amount,
    paid_to: paidTo,
    segment,
    type,
    accountName: "Everyday account",
  };
}

let searches;

function mockFetch({
  pages = [[row(1, "Asda", -42.18, "Supermarket")]],
  total = 1,
} = {}) {
  searches = [];
  global.fetch = jest.fn((url) => {
    if (url.endsWith("/accounts/summary")) return response(200, summaries);
    if (url.endsWith("/balances")) return response(200, []);
    if (url.includes("/month?month=")) {
      return response(200, {
        month: "2026-12",
        moneyIn: 2540,
        moneyOut: 792.65,
        movedToSavings: 500,
      });
    }
    if (url.includes("/transactions/search?")) {
      const params = Object.fromEntries(new URL(url).searchParams);
      searches.push(params);
      return response(200, {
        content: pages[Number(params.page)],
        totalElements: total,
      });
    }
    throw new Error(`Unexpected request ${url}`);
  });
}

async function renderPage(path = "/accounts/1") {
  render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/accounts/:id" element={<Account />} />
      </Routes>
    </MemoryRouter>
  );
}

test("shows the balance, how it's worked out, and this month", async () => {
  mockFetch();
  await renderPage();

  expect(
    await screen.findByRole("heading", { name: "Everyday account" })
  ).toBeInTheDocument();
  expect(screen.getByText("£1,842.16")).toBeInTheDocument();
  expect(
    screen.getByText("Worked out from £1,000.00 on 1 November 2026")
  ).toBeInTheDocument();
  const month = screen.getByRole("region", { name: "This month" });
  expect(within(month).getByText("£2,540.00")).toBeInTheDocument();
  expect(within(month).getByText("£792.65")).toBeInTheDocument();
  expect(within(month).getByText("£500.00")).toBeInTheDocument();
  expect(screen.getByRole("link", { name: "Edit" })).toHaveAttribute(
    "href",
    "/accounts/1/edit"
  );
  expect(screen.getByRole("link", { name: "Import file" })).toHaveAttribute(
    "href",
    "/import?account=1"
  );
});

test("lists the account's transactions with their segments", async () => {
  mockFetch({
    pages: [
      [
        row(1, "Asda", -42.18, "Supermarket"),
        row(2, "Employer", 2500, "Salary"),
        row(3, "Pot", -500, "Savings", "TRANSFER"),
        row(4, "Boots", -3, "Undefined"),
        {
          ...row(5, "Rainy day", -500, "Undefined", "TRANSFER"),
          transferAccountName: "Rainy day savings",
        },
      ],
    ],
    total: 5,
  });
  await renderPage();

  const list = await screen.findByRole("region", { name: "Transactions" });
  const rows = within(list)
    .getAllByRole("row")
    .slice(1)
    .map((tr) => tr.textContent);
  expect(rows).toEqual([
    "Asda20 Dec 2025Supermarket-£42.18",
    "Employer20 Dec 2025Salary+£2,500.00",
    "Pot20 Dec 2025Savings, transfer-£500.00",
    "Boots20 Dec 2025Uncategorised-£3.00",
    "Rainy day20 Dec 2025Moved to Rainy day savings-£500.00",
  ]);
  expect(searches[0]).toEqual({ accountId: "1", page: "0", size: "25" });
  expect(
    within(list).getByRole("link", { name: /Transactions page/ })
  ).toHaveAttribute("href", "/transactions?accountId=1");
});

test("Show more loads the next page", async () => {
  mockFetch({
    pages: [
      [row(1, "Asda", -42.18, "Supermarket")],
      [row(2, "Tesco", -10, "Supermarket")],
    ],
    total: 2,
  });
  await renderPage();
  await screen.findByText("1 of 2");

  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Show more" }));
  });

  expect(screen.getByText("Tesco")).toBeInTheDocument();
  expect(screen.getByText("2 of 2")).toBeInTheDocument();
});

test("an account that doesn't exist says so", async () => {
  mockFetch();
  await renderPage("/accounts/99");

  expect(
    await screen.findByText("This account doesn't exist.")
  ).toBeInTheDocument();
});
