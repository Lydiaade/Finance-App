import { act, fireEvent, render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import YearView from "./YearView";

function jsonResponse(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
  });
}

const months = [
  "04",
  "05",
  "06",
  "07",
  "08",
  "09",
  "10",
  "11",
  "12",
  "01",
  "02",
  "03",
].map((month, index) => `${index < 9 ? 2026 : 2027}-${month}`);
const nine = (values) => [...values, null, null, null];
const summary = {
  takeHomePay: 2000,
  otherIncome: 0,
  tithe: 100,
  availableIncome: 1900,
  spending: 350,
  saved: 500,
  leftOver: 1050,
  savingsRate: 0.25,
};

function yearFor(start) {
  return {
    start,
    months,
    monthsSoFar: 9,
    accounts: [
      {
        id: 1,
        name: "Everyday account",
        type: "CURRENT",
        owed: false,
        balances: nine(Array(9).fill(2050)),
        startBalance: 1000,
        endBalance: 2050,
        change: 1050,
      },
      {
        id: 2,
        name: "Student loan",
        type: "LOAN",
        owed: true,
        balances: nine(Array(9).fill(-9800)),
        startBalance: -10000,
        endBalance: -9800,
        change: 200,
      },
      {
        id: 3,
        name: "New ISA",
        type: "ISA",
        owed: false,
        balances: nine([null, null, null, null, 100, 100, 100, 100, 100]),
        startBalance: null,
        endBalance: 100,
        change: null,
      },
    ],
    netWorthStart: -9000,
    netWorthEnd: -7650,
    netWorthChange: 1250,
    changes: [
      { label: "Left over from your pay", amount: 1050 },
      { label: "Student loan going down", amount: 200 },
    ],
    monthTotals: [],
    summary,
    spendingBudget: 600,
    segments: [
      {
        segmentName: "Supermarket",
        total: 350,
        months: [
          null,
          300,
          null,
          null,
          null,
          null,
          null,
          null,
          50,
          null,
          null,
          null,
        ],
      },
    ],
  };
}

function setupFetch({ allowance = 20000 } = {}) {
  window.localStorage.clear();
  global.fetch = jest.fn((url) => {
    if (url.includes("/dashboard/year?start="))
      return jsonResponse(200, yearFor(url.split("start=")[1]));
    if (url.includes("/isa/allowance")) {
      return jsonResponse(200, {
        startYear: 2026,
        label: "2026/27",
        startDate: "2026-04-06",
        endDate: "2027-04-05",
        allowance,
        paidIn: 3000,
        left: allowance === null ? null : allowance - 3000,
        countingSegments: [],
      });
    }
    throw new Error(`Unexpected request ${url}`);
  });
}

function yearCalls() {
  return global.fetch.mock.calls
    .map(([url]) => url)
    .filter((url) => url.includes("/dashboard/year"))
    .map((url) => url.split("start=")[1]);
}

async function renderPage() {
  await act(async () => {
    render(
      <MemoryRouter initialEntries={["/year"]}>
        <YearView />
      </MemoryRouter>
    );
  });
}

beforeEach(() => {
  jest.useFakeTimers({ doNotFake: ["nextTick", "setImmediate"] });
  jest.setSystemTime(new Date(2026, 11, 20));
});

afterEach(() => {
  jest.useRealTimers();
});

test("opens on this tax year with net worth, how much it changed, and what changed it", async () => {
  setupFetch();
  await renderPage();

  expect(yearCalls()).toEqual(["2026-04"]);
  expect(screen.getByRole("heading", { name: "2026/27" })).toBeInTheDocument();
  const netWorth = screen.getByRole("region", { name: "Net worth" });
  expect(within(netWorth).getByText("-£7,650.00")).toBeInTheDocument();
  expect(
    within(netWorth).getByText("Up £1,250.00 since 1 April")
  ).toBeInTheDocument();
  expect(
    within(netWorth).getByText(
      /doesn’t count New ISA, with no balance on 1 April/
    )
  ).toBeInTheDocument();
  expect(screen.getByText("Student loan going down")).toBeInTheDocument();
  expect(
    screen.getByText(
      "Money you owe isn’t drawn on the chart, but it counts in the total."
    )
  ).toBeInTheDocument();
});

test("the tax year shows the ISA allowance left", async () => {
  setupFetch();
  await renderPage();

  const isa = screen.getByRole("region", { name: "ISA allowance" });
  expect(within(isa).getByText("£17,000.00 left")).toBeInTheDocument();
  expect(
    within(isa).getByText("2026/27 tax year, ends 5 April 2027")
  ).toBeInTheDocument();
  expect(global.fetch).toHaveBeenCalledWith(
    expect.stringContaining("/isa/allowance?taxYear=2026")
  );
});

test("with no allowance entered, the ISA card links to the Accounts screen", async () => {
  setupFetch({ allowance: null });
  await renderPage();

  expect(
    screen.getByRole("link", { name: "Enter it on the Accounts screen" })
  ).toHaveAttribute("href", "/accounts");
});

test("the calendar year switch is remembered and hides the ISA allowance", async () => {
  setupFetch();
  await renderPage();

  await act(async () => {
    fireEvent.click(screen.getByLabelText("Calendar year"));
  });

  expect(yearCalls()).toEqual(["2026-04", "2026-01"]);
  expect(screen.getByRole("heading", { name: "2026" })).toBeInTheDocument();
  expect(
    screen.queryByRole("region", { name: "ISA allowance" })
  ).not.toBeInTheDocument();
  expect(window.localStorage.getItem("fm-year-kind")).toBe("calendar");
});

test("the arrows move between years", async () => {
  setupFetch();
  await renderPage();

  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Previous year" }));
  });

  expect(yearCalls()).toEqual(["2026-04", "2025-04"]);
  expect(screen.getByRole("heading", { name: "2025/26" })).toBeInTheDocument();
});

test("the year's money bar and spending use the year's totals", async () => {
  setupFetch();
  await renderPage();

  expect(screen.getByText("£2,000.00 came in")).toBeInTheDocument();
  expect(screen.getByText("of £600.00 budget")).toBeInTheDocument();
  const byMonth = screen.getByRole("region", { name: "Spending by month" });
  const supermarket = within(byMonth).getByRole("row", { name: /Supermarket/ });
  expect(supermarket).toHaveTextContent("Supermarket–300––––––50350");
});

test("shows an error with a retry when the year can't load", async () => {
  setupFetch();
  const working = global.fetch;
  global.fetch = jest.fn(() => jsonResponse(500, null));
  await renderPage();

  expect(
    screen.getByText("Couldn't load this year. Please try again.")
  ).toBeInTheDocument();
  global.fetch = working;
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Retry" }));
  });
  expect(screen.getByRole("region", { name: "Net worth" })).toBeInTheDocument();
});
