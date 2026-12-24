import { act, fireEvent, render, screen, within } from "@testing-library/react";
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

function dashboardFor(month, { uncategorised = [], typeChecks = [], spending = 230 } = {}) {
  return {
    month,
    summary: {
      takeHomePay: 2500,
      otherIncome: 0,
      tithe: 250,
      availableIncome: 2250,
      spending,
      saved: 500,
      leftOver: 2250 - spending - 500,
      savingsRate: 0.2,
    },
    groups: [
      {
        groupId: 5,
        groupName: "Transport",
        segments: [{ segmentId: 1, segmentName: "Car", actual: 20, budget: 100, carriedOver: 150 }],
      },
    ],
    uncategorised,
    typeChecks,
  };
}

const coffee = {
  id: 9,
  date: "2026-03-02",
  amount: -3.2,
  category: "Card Purchase",
  paid_to: "COFFEE SHOP",
  memo: "",
  segment: "Undefined",
  type: "SPENDING",
};

function setupFetchMock(dashboardResponse) {
  global.fetch = jest.fn((url, options = {}) => {
    if (url.includes("/dashboard?month=")) {
      const month = url.split("month=")[1];
      return dashboardResponse ? dashboardResponse(month) : jsonResponse(200, dashboardFor(month));
    }
    if (url.endsWith("/segments")) return jsonResponse(200, []);
    if (url.includes("/type-preview")) return jsonResponse(200, { matchingTransactionCount: 0 });
    if (options.method === "PATCH") {
      return jsonResponse(200, { transaction: { type: "TRANSFER" }, updatedTransactionCount: 0 });
    }
    return jsonResponse(200, []);
  });
}

function dashboardCalls() {
  return global.fetch.mock.calls.map(([url]) => url).filter((url) => url.includes("/dashboard?month="));
}

async function renderPage() {
  await act(async () => {
    render(<MonthlyDashboard />);
  });
}

test("opens on this month with its summary and budgets", async () => {
  setupFetchMock();

  await renderPage();

  expect(dashboardCalls()).toEqual([`http://localhost:8080/dashboard?month=${thisMonthIso()}`]);
  expect(screen.getByText("£2,250.00")).toBeInTheDocument();
  expect(screen.getByRole("rowheader", { name: "Car" })).toBeInTheDocument();
  expect(screen.getByText("Nothing left to categorise this month.")).toBeInTheDocument();
});

test("moves to the previous and next month", async () => {
  setupFetchMock();
  await renderPage();

  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Previous month" }));
  });
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Next month" }));
  });
  await act(async () => {
    fireEvent.change(screen.getByLabelText("Month"), { target: { value: "2026-01" } });
  });

  const previous = shiftMonth(thisMonthIso(), -1);
  expect(dashboardCalls().map((url) => url.split("month=")[1])).toEqual([
    thisMonthIso(),
    previous,
    thisMonthIso(),
    "2026-01",
  ]);
});

test("the carry-over switch changes what is available", async () => {
  setupFetchMock();
  await renderPage();

  const carRow = () => within(screen.getByRole("rowheader", { name: "Car" }).closest("tr"));
  expect(carRow().getByText("£250.00")).toBeInTheDocument();
  await act(async () => {
    fireEvent.click(screen.getByLabelText("Include carry-over from earlier months"));
  });

  expect(carRow().queryByText("£250.00")).not.toBeInTheDocument();
  expect(carRow().getByText("£80.00")).toBeInTheDocument();
});

test("categorising a transaction reloads the month", async () => {
  let calls = 0;
  setupFetchMock((month) => {
    calls += 1;
    return jsonResponse(200, calls === 1 ? dashboardFor(month, { uncategorised: [coffee] }) : dashboardFor(month, { spending: 226.8 }));
  });
  await renderPage();

  expect(screen.getByRole("heading", { name: "Uncategorised (1)" })).toBeInTheDocument();
  await act(async () => {
    fireEvent.change(screen.getByRole("combobox", { name: "Type for transaction 9" }), { target: { value: "TRANSFER" } });
  });

  expect(dashboardCalls()).toHaveLength(2);
  expect(screen.getByRole("heading", { name: "Uncategorised (0)" })).toBeInTheDocument();
  expect(screen.getByText("£226.80")).toBeInTheDocument();
});

test("lists savings moves and card payments that aren't marked as transfers", async () => {
  const cardPayment = { ...coffee, id: 12, paid_to: "BARCLAYCARD", amount: -300, segment: "Credit card payment" };
  setupFetchMock((month) => jsonResponse(200, dashboardFor(month, { typeChecks: [cardPayment] })));

  await renderPage();

  expect(screen.getByRole("heading", { name: "Check these are transfers (1)" })).toBeInTheDocument();
  expect(screen.getByRole("combobox", { name: "Type for transaction 12" })).toHaveValue("SPENDING");
});

test("shows no transfer checks when there are none", async () => {
  setupFetchMock();

  await renderPage();

  expect(screen.queryByRole("heading", { name: /Check these are transfers/ })).not.toBeInTheDocument();
});

test("shows an error with a retry when the month can't load", async () => {
  let fail = true;
  setupFetchMock((month) => (fail ? jsonResponse(500, null) : jsonResponse(200, dashboardFor(month))));
  await renderPage();

  expect(screen.getByText("Couldn't load this month. Please try again.")).toBeInTheDocument();
  fail = false;
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Retry" }));
  });

  expect(screen.getByText("£2,250.00")).toBeInTheDocument();
});
