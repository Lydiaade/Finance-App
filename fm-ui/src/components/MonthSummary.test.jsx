import { render, screen } from "@testing-library/react";
import MonthSummary from "./MonthSummary";

const summary = {
  takeHomePay: 2500,
  otherIncome: 100,
  tithe: 250,
  availableIncome: 2350,
  spending: 230,
  saved: 500,
  leftOver: 1620,
  savingsRate: 0.2,
};

test("shows every figure for the month", () => {
  render(<MonthSummary summary={summary} />);

  expect(screen.getByText("£2,500.00")).toBeInTheDocument();
  expect(screen.getByText("£2,350.00")).toBeInTheDocument();
  expect(screen.getByText("£230.00")).toBeInTheDocument();
  expect(screen.getByText("£1,620.00")).toBeInTheDocument();
  expect(screen.getByText("20.0%")).toBeInTheDocument();
});

test("shows a dash for the savings rate without take-home pay, and a negative left over in red", () => {
  render(<MonthSummary summary={{ ...summary, savingsRate: null, leftOver: -75 }} />);

  expect(screen.getByText("—")).toBeInTheDocument();
  expect(screen.getByText("-£75.00")).toHaveClass("text-danger");
});
