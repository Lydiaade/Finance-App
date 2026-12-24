import { render, screen } from "@testing-library/react";
import CurrentAccountOverview from "./CurrentAccountOverview";

test("shows totals from the backend instead of placeholder figures", async () => {
  global.fetch = jest.fn(() =>
    Promise.resolve({
      ok: true,
      json: () =>
        Promise.resolve({
          startingBalance: 3000,
          totalInflow: 4000,
          totalOutflow: 1000,
          currentBalance: 6000,
        }),
    })
  );

  render(<CurrentAccountOverview />);

  expect(screen.getByText("Loading balances…")).toBeInTheDocument();
  expect(await screen.findByText("Current Balance: £6000")).toBeInTheDocument();
  expect(screen.getByText("Opening Balances: £3000")).toBeInTheDocument();
  expect(screen.getByText("Total Inflow: £4000")).toBeInTheDocument();
  expect(screen.getByText("Total Outflow: £1000")).toBeInTheDocument();
});

test("shows an error message when the overview cannot be loaded", async () => {
  global.fetch = jest.fn(() => Promise.reject(new Error("network down")));

  render(<CurrentAccountOverview />);

  expect(await screen.findByText("Balances are unavailable right now")).toBeInTheDocument();
});
