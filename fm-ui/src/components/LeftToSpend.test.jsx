import { render, screen } from "@testing-library/react";
import LeftToSpend from "./LeftToSpend";

test("shows what's left to spend, about how much a day, and what's set aside", () => {
  render(
    <LeftToSpend
      month="2026-12"
      left={{
        total: 57.4,
        inBudgets: 163.4,
        setAside: [
          { name: "Holidays", left: 100 },
          { name: "Bills", left: 6 },
        ],
        daysLeft: 11,
        perDay: 5.22,
      }}
    />
  );

  expect(screen.getByText("£57.40")).toBeInTheDocument();
  expect(
    screen.getByText("About £5 a day until 31 December")
  ).toBeInTheDocument();
  expect(
    screen.getByText(
      "£163.40 left in your budgets, minus £100.00 for Holidays and £6.00 for Bills set aside"
    )
  ).toBeInTheDocument();
});

test("says so when there's nothing left to spend", () => {
  render(
    <LeftToSpend
      month="2026-12"
      left={{
        total: -20,
        inBudgets: -20,
        setAside: [],
        daysLeft: 11,
        perDay: -1.8,
      }}
    />
  );

  expect(
    screen.getByText("Nothing left to spend until 31 December")
  ).toBeInTheDocument();
  expect(screen.getByText("-£20.00")).toHaveClass("text-danger");
});
