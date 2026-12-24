import { render, screen, within } from "@testing-library/react";
import BudgetTable from "./BudgetTable";

const groups = [
  {
    groupId: 5,
    groupName: "Transport",
    segments: [
      { segmentId: 1, segmentName: "Car", actual: 20, budget: 100, carriedOver: 150 },
      { segmentId: 2, segmentName: "Travel card", actual: 130, budget: 100, carriedOver: -10 },
      { segmentId: 3, segmentName: "Other transport", actual: 12, budget: null, carriedOver: 0 },
    ],
  },
];

function rowFor(name) {
  return screen.getByRole("rowheader", { name }).closest("tr");
}

test("with carry-over, available includes what was carried over", () => {
  render(<BudgetTable groups={groups} includeCarryOver />);

  const car = within(rowFor("Car"));
  expect(car.getByText("£150.00")).toBeInTheDocument();
  expect(car.getByText("£250.00")).toBeInTheDocument();
  expect(car.getByText("£230.00")).toBeInTheDocument();
  expect(screen.getByRole("columnheader", { name: "Carried over" })).toBeInTheDocument();
});

test("without carry-over, only this month's budget counts", () => {
  render(<BudgetTable groups={groups} includeCarryOver={false} />);

  const car = within(rowFor("Car"));
  expect(car.getAllByText("£100.00")).toHaveLength(2);
  expect(car.getByText("£80.00")).toBeInTheDocument();
  expect(screen.queryByRole("columnheader", { name: "Carried over" })).not.toBeInTheDocument();
});

test("overspending is shown as an amount over", () => {
  render(<BudgetTable groups={groups} includeCarryOver />);

  const travel = within(rowFor("Travel card"));
  expect(travel.getByText("£40.00 over")).toHaveClass("text-danger");
});

test("a segment without a budget shows its actual and dashes", () => {
  render(<BudgetTable groups={groups} includeCarryOver />);

  const other = within(rowFor("Other transport"));
  expect(other.getByText("£12.00")).toBeInTheDocument();
  expect(other.getAllByText("—")).toHaveLength(4);
  expect(other.queryByRole("progressbar")).not.toBeInTheDocument();
});

test("a refund bigger than the spending shows a negative actual and an empty bar", () => {
  render(
    <BudgetTable
      groups={[{ groupId: 1, groupName: "Leisure", segments: [{ segmentId: 7, segmentName: "Hobbies", actual: -20, budget: 100, carriedOver: 0 }] }]}
      includeCarryOver
    />
  );

  const hobbies = within(rowFor("Hobbies"));
  expect(hobbies.getByText("-£20.00")).toBeInTheDocument();
  expect(hobbies.getByText("£120.00")).toBeInTheDocument();
  expect(hobbies.getByRole("progressbar")).toHaveAttribute("aria-valuenow", "0");
});

test("saving more than planned is not shown as overspending", () => {
  render(
    <BudgetTable
      groups={[{ groupId: 11, groupName: "Pots", segments: [{ segmentId: 8, segmentName: "Savings", role: "SAVINGS", actual: 600, budget: 500, carriedOver: 0 }] }]}
      includeCarryOver={false}
    />
  );

  const saved = within(rowFor("Savings")).getByText("£100.00 more than planned");
  expect(saved).not.toHaveClass("text-danger");
});

test("says so when there is nothing to show", () => {
  render(<BudgetTable groups={[]} includeCarryOver />);

  expect(screen.getByText("No budgets or spending this month yet.")).toBeInTheDocument();
});
