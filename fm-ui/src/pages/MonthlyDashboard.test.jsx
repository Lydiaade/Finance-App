import { act, fireEvent, render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import MonthlyDashboard from "./MonthlyDashboard";
import { thisMonthIso } from "../helpers/budgets";
import { shiftMonth } from "../helpers/dashboard";

function jsonResponse(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
    text: () => Promise.resolve(""),
  });
}

const boots = {
  id: 7,
  date: "2026-12-10",
  amount: -12.4,
  paid_to: "Boots",
  accountName: "Everyday account",
  segment: "Undefined",
  type: "SPENDING",
};

function dashboardFor(month, { uncategorised = [], spending = 576.6 } = {}) {
  const takeHomePay = 2500;
  const tithe = 250;
  const saved = 500;
  return {
    month,
    summary: {
      takeHomePay,
      otherIncome: 40,
      tithe,
      availableIncome: 2290,
      spending,
      saved,
      leftOver: 2540 - tithe - spending - saved,
      savingsRate: 0.2,
    },
    groups: [
      {
        groupId: 2,
        groupName: "Giving",
        segments: [
          {
            segmentId: 1,
            segmentName: "Tithe",
            role: "GIVING",
            actual: 250,
            budget: null,
            carriedOver: 0,
          },
        ],
      },
      {
        groupId: 3,
        groupName: "Essentials",
        segments: [
          {
            segmentId: 2,
            segmentName: "Supermarket",
            role: "SPENDING",
            actual: spending,
            budget: 740,
            carriedOver: 0,
          },
        ],
      },
      {
        groupId: 6,
        groupName: "Savings",
        segments: [
          {
            segmentId: 9,
            segmentName: "Savings",
            role: "SAVINGS",
            actual: 500,
            budget: null,
            carriedOver: 0,
          },
        ],
      },
    ],
    uncategorised,
    typeChecks: [],
  };
}

function setupFetchMock(
  dashboard = (month) => jsonResponse(200, dashboardFor(month))
) {
  global.fetch = jest.fn((url, options = {}) => {
    if (url.includes("/dashboard?month="))
      return dashboard(url.split("month=")[1]);
    if (url.includes("/dashboard/differences")) {
      return jsonResponse(200, {
        month: "2026-12",
        throughDay: 20,
        wholeMonth: false,
        segments: [],
      });
    }
    if (options.method === "PATCH")
      return jsonResponse(200, { transaction: {}, updatedTransactionCount: 0 });
    return jsonResponse(200, [
      {
        id: 1,
        name: "Personal care",
        group: { id: 4, name: "Lifestyle", position: 3 },
      },
    ]);
  });
}

function dashboardCalls() {
  return global.fetch.mock.calls
    .map(([url]) => url)
    .filter((url) => url.includes("/dashboard?month="))
    .map((url) => url.split("month=")[1]);
}

async function renderPage() {
  await act(async () => {
    render(
      <MemoryRouter>
        <MonthlyDashboard />
      </MemoryRouter>
    );
  });
}

test("opens on this month and the four amounts add up to the money that came in", async () => {
  setupFetchMock();
  await renderPage();

  expect(dashboardCalls()).toEqual([thisMonthIso()]);
  const legend = screen.getByRole("region", { name: "Where the money went" });
  const amounts = within(legend)
    .getAllByRole("definition")
    .filter((item) => !item.classList.contains("money-legend-note"))
    .map((item) => Number(item.textContent.replace(/[£,]/g, "")));
  expect(amounts.reduce((sum, amount) => sum + amount, 0)).toBeCloseTo(2540, 2);
  expect(screen.getByText("from £2,540.00 in")).toBeInTheDocument();
  expect(screen.getByText("of £740.00 budget")).toBeInTheDocument();
});

test("this month leads with what's left to spend, and a finished month with what was left over", async () => {
  setupFetchMock();
  await renderPage();

  expect(
    screen.getByRole("region", { name: "Left to spend this month" })
  ).toBeInTheDocument();
  expect(screen.queryByText("Left over this month")).not.toBeInTheDocument();

  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Previous month" }));
  });

  expect(screen.getByText("Left over this month")).toBeInTheDocument();
  expect(
    screen.queryByRole("region", { name: "Left to spend this month" })
  ).not.toBeInTheDocument();
});

test("the Month and Year tabs are at the top, with Month chosen", async () => {
  setupFetchMock();
  await renderPage();

  const tabs = screen.getByRole("navigation", { name: "Overview" });
  expect(within(tabs).getByRole("link", { name: "Month" })).toHaveAttribute(
    "aria-current",
    "page"
  );
  expect(within(tabs).getByRole("link", { name: "Year" })).toHaveAttribute(
    "href",
    "/year"
  );
});

test("the budget table shows spending segments only", async () => {
  setupFetchMock();
  await renderPage();

  const table = screen.getByRole("table");
  expect(
    within(table).getByRole("rowheader", { name: /Supermarket/ })
  ).toBeInTheDocument();
  expect(
    within(table).queryByRole("rowheader", { name: /Tithe/ })
  ).not.toBeInTheDocument();
  expect(
    within(table).queryByRole("rowheader", { name: /Savings/ })
  ).not.toBeInTheDocument();
});

test("the arrows move between months", async () => {
  setupFetchMock();
  await renderPage();

  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Previous month" }));
  });
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Next month" }));
  });

  expect(dashboardCalls()).toEqual([
    thisMonthIso(),
    shiftMonth(thisMonthIso(), -1),
    thisMonthIso(),
  ]);
});

test("categorising a payment updates the page", async () => {
  let calls = 0;
  setupFetchMock((month) => {
    calls += 1;
    return jsonResponse(
      200,
      calls === 1
        ? dashboardFor(month, { uncategorised: [boots] })
        : dashboardFor(month, { spending: 589 })
    );
  });
  await renderPage();

  expect(
    screen.getByRole("heading", { name: "1 to categorise" })
  ).toBeInTheDocument();
  await act(async () => {
    fireEvent.change(
      screen.getByRole("combobox", { name: "Segment for Boots on 10/12/2026" }),
      { target: { value: "Personal care" } }
    );
  });

  expect(dashboardCalls()).toHaveLength(2);
  expect(
    screen.getByText("Every payment this month is categorised.")
  ).toBeInTheDocument();
  expect(screen.getAllByText("£589.00").length).toBeGreaterThan(0);
});

test("shows an error with a retry when the month can't load", async () => {
  let fail = true;
  setupFetchMock((month) =>
    fail ? jsonResponse(500, null) : jsonResponse(200, dashboardFor(month))
  );
  await renderPage();

  expect(
    screen.getByText("Couldn't load this month. Please try again.")
  ).toBeInTheDocument();
  fail = false;
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Retry" }));
  });

  expect(screen.getByText("from £2,540.00 in")).toBeInTheDocument();
});
