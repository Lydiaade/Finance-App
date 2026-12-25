import { render, screen, within } from "@testing-library/react";
import AccountsYear from "./AccountsYear";

const year = {
  start: "2026-04",
  months: ["2026-04", "2026-05", "2026-06"],
  monthsSoFar: 2,
  accounts: [
    {
      id: 1,
      name: "Everyday account",
      owed: false,
      balances: [1200, 1500, null],
      startBalance: 1000,
      endBalance: 1500,
      change: 500,
    },
    {
      id: 2,
      name: "Credit card",
      owed: true,
      balances: [-80, -120, null],
      startBalance: -100,
      endBalance: -120,
      change: -20,
    },
  ],
  netWorthStart: 900,
  netWorthEnd: 1380,
  netWorthChange: 480,
};

test("lists each account at the start and end of the year, with net worth", () => {
  render(<AccountsYear year={year} />);

  const table = screen.getByRole("table");
  expect(
    within(table).getByRole("row", { name: /Everyday account/ })
  ).toHaveTextContent("£1,000.00£1,500.00+£500.00");
  expect(
    within(table).getByRole("row", { name: /Credit card/ })
  ).toHaveTextContent("-£20.00");
  expect(
    within(table).getByRole("row", { name: /Net worth/ })
  ).toHaveTextContent("£900.00£1,380.00+£480.00");
  expect(
    within(table).getByRole("columnheader", { name: "Now" })
  ).toBeInTheDocument();
  expect(
    screen.getByText(
      "Money you owe isn’t drawn on the chart, but it counts in the total."
    )
  ).toBeInTheDocument();
});
