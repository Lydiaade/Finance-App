import { render, screen } from "@testing-library/react";
import MoneyBar from "./MoneyBar";

const summary = {
  takeHomePay: 2500,
  otherIncome: 40,
  tithe: 250,
  spending: 576.6,
  saved: 500,
  leftOver: 1213.4,
  savingsRate: 0.2,
};

test("shows what's left over and the four amounts with their notes", () => {
  render(<MoneyBar summary={summary} spendingBudget={740} />);

  expect(screen.getByText("Left over this month")).toBeInTheDocument();
  expect(screen.getAllByText("£1,213.40")).toHaveLength(2);
  expect(screen.getByText("£250.00")).toBeInTheDocument();
  expect(screen.getByText("from £2,540.00 in")).toBeInTheDocument();
  expect(screen.getByText("£576.60")).toBeInTheDocument();
  expect(screen.getByText("of £740.00 budget")).toBeInTheDocument();
  expect(screen.getByText("20% of take-home pay")).toBeInTheDocument();
  expect(screen.getByText("48% of money in")).toBeInTheDocument();
  expect(document.querySelectorAll(".money-bar-part")).toHaveLength(4);
});

test("when more went out than came in, left over is red and the bar has no left-over part", () => {
  render(
    <MoneyBar
      summary={{ ...summary, spending: 2000, leftOver: -210 }}
      spendingBudget={null}
    />
  );

  const totals = screen.getAllByText("-£210.00");
  expect(totals[0]).toHaveClass("text-danger");
  expect(screen.getByText("More went out than came in")).toBeInTheDocument();
  expect(screen.getByText("No budgets set")).toBeInTheDocument();
  expect(
    document.querySelector(".money-bar-part.money-bar-leftOver")
  ).toBeNull();
  expect(document.querySelectorAll(".money-bar-part")).toHaveLength(3);
});

test("without take-home pay there's no savings rate", () => {
  render(
    <MoneyBar
      summary={{ ...summary, takeHomePay: 0, savingsRate: null }}
      spendingBudget={null}
    />
  );

  expect(screen.getByText("No take-home pay this month")).toBeInTheDocument();
});
