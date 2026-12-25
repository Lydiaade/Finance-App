import { render, screen } from "@testing-library/react";
import CurrentAccountOverview from "./CurrentAccountOverview";

test("shows totals from the backend instead of placeholder figures", async () => {
  global.fetch = jest.fn(() =>
    Promise.resolve({
      ok: true,
      json: () =>
        Promise.resolve({
          startingBalance: 3000,
          totalIncome: 4000,
          totalSpending: 1000,
          netTransfers: -500,
          currentBalance: 5500,
        }),
    })
  );

  render(<CurrentAccountOverview />);

  expect(screen.getByText("Loading balances…")).toBeInTheDocument();
  expect(await screen.findByText("Current Balance: £5,500.00")).toBeInTheDocument();
  expect(screen.getByText("Opening Balances: £3,000.00")).toBeInTheDocument();
  expect(screen.getByText("Income: £4,000.00")).toBeInTheDocument();
  expect(screen.getByText("Spending: £1,000.00")).toBeInTheDocument();
  expect(screen.getByText("Transfers (net): -£500.00")).toBeInTheDocument();
});

test("shows an error message when the overview cannot be loaded", async () => {
  global.fetch = jest.fn(() => Promise.reject(new Error("network down")));

  render(<CurrentAccountOverview />);

  expect(await screen.findByText("Balances are unavailable right now")).toBeInTheDocument();
});
