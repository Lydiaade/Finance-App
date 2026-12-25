import { render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import MonthBudgets from "./MonthBudgets";

const lines = [
  {
    segmentId: 2,
    segmentName: "Transport",
    role: "SPENDING",
    actual: 142.1,
    budget: 100,
    carriedOver: 60,
  },
  {
    segmentId: null,
    segmentName: "Uncategorised",
    role: null,
    actual: 26.6,
    budget: null,
    carriedOver: 0,
  },
  {
    segmentId: 3,
    segmentName: "Shopping and leisure",
    role: "SPENDING",
    actual: 118.5,
    budget: 100,
    carriedOver: 0,
  },
];

function renderBudgets(props = {}) {
  render(
    <MemoryRouter>
      <MonthBudgets lines={lines} spending={287.2} {...props} />
    </MemoryRouter>
  );
  return screen.getByRole("table");
}

test("one table, overspent first, with what's left or over", () => {
  const table = renderBudgets();

  const rows = within(table).getAllByRole("row").slice(1);
  expect(
    rows.map((row) => within(row).getByRole("rowheader").textContent)
  ).toEqual(["Shopping and leisure", "Transport", "Uncategorised"]);
  expect(within(rows[0]).getByText("£18.50 over")).toHaveClass("text-danger");
  expect(within(rows[1]).getByText("£17.90")).toBeInTheDocument();
  expect(within(rows[2]).getByText("None")).toBeInTheDocument();
});

test("the budget includes carry-over and says so", () => {
  const table = renderBudgets();

  const transport = within(table)
    .getByRole("rowheader", { name: /Transport/ })
    .closest("tr");
  expect(within(transport).getByText("£160.00")).toBeInTheDocument();
  expect(
    within(transport).getByText("incl. £60.00 carried over")
  ).toBeInTheDocument();
});

test("shows how much is left to spend across all budgets", () => {
  renderBudgets({ spending: 200 });

  expect(screen.getByText("£60.00 left in total")).toBeInTheDocument();
});

test("shows how far over budget the month is when spending is more than all budgets", () => {
  renderBudgets();

  expect(screen.getByText("£27.20 over budget")).toHaveClass("text-danger");
});

test("Edit budgets goes to the Set budgets screen", () => {
  renderBudgets();

  expect(screen.getByRole("link", { name: "Edit budgets" })).toHaveAttribute(
    "href",
    "/budgets"
  );
});

test("a month with no spending says so", () => {
  render(
    <MemoryRouter>
      <MonthBudgets lines={[]} spending={0} />
    </MemoryRouter>
  );

  expect(
    screen.getByText("No spending or budgets this month yet.")
  ).toBeInTheDocument();
});

const today = { day: 20, daysInMonth: 31, label: "20 December" };

test("this month marks today on spread budgets and warns when one is on course to go over", () => {
  render(
    <MemoryRouter>
      <MonthBudgets
        lines={[
          {
            segmentId: 1,
            segmentName: "Transport",
            actual: 142.1,
            budget: 160,
            carriedOver: 0,
            setAside: false,
          },
          {
            segmentId: 2,
            segmentName: "Holidays",
            actual: 0,
            budget: 100,
            carriedOver: 0,
            setAside: true,
          },
        ]}
        spending={142.1}
        today={today}
      />
    </MemoryRouter>
  );

  expect(
    screen.getByText("The line on each bar is today, 20 December")
  ).toBeInTheDocument();
  expect(
    screen.getAllByText("On course to be £60 over").length
  ).toBeGreaterThan(0);
  const table = document.querySelector(".month-budget-table");
  expect(table.querySelectorAll(".budget-today")).toHaveLength(1);
});

test("a finished month has no today markers or warnings", () => {
  render(
    <MemoryRouter>
      <MonthBudgets
        lines={[
          {
            segmentId: 1,
            segmentName: "Transport",
            actual: 142.1,
            budget: 160,
            carriedOver: 0,
            setAside: false,
          },
        ]}
        spending={142.1}
      />
    </MemoryRouter>
  );

  expect(document.querySelectorAll(".budget-today")).toHaveLength(0);
  expect(screen.queryByText(/On course/)).not.toBeInTheDocument();
});
