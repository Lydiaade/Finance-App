import { act, fireEvent, render, screen, within } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import SetBudgets from "./SetBudgets";
import { thisMonthIso } from "../helpers/budgets";
import { shiftMonth } from "../helpers/dashboard";

function jsonResponse(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
    text: () => Promise.resolve(typeof body === "string" ? body : ""),
  });
}

function planFor(month) {
  return {
    startMonth: month,
    availableIncomeAverage: 2290,
    carryOverBudgets: true,
    savingsTarget: {
      segmentId: 9,
      segmentName: "Savings",
      groupName: "Savings",
      averageLastThreeMonths: 480,
      monthlyAmount: 500,
      enteredAmount: 500,
      period: "MONTH",
    },
    lines: [
      {
        segmentId: 2,
        segmentName: "Transport",
        groupName: "Essentials",
        averageLastThreeMonths: 148.6,
        monthlyAmount: 160,
        enteredAmount: 160,
        period: "MONTH",
      },
      {
        segmentId: 3,
        segmentName: "Supermarket",
        groupName: "Essentials",
        averageLastThreeMonths: 205.3,
        monthlyAmount: null,
        enteredAmount: null,
        period: null,
      },
      {
        segmentId: 4,
        segmentName: "Holidays",
        groupName: "Lifestyle",
        averageLastThreeMonths: 85,
        monthlyAmount: 100,
        enteredAmount: 1200,
        period: "YEAR",
      },
    ],
  };
}

function setupFetchMock(
  save = (body) => jsonResponse(200, planFor(body.startMonth))
) {
  const saves = [];
  global.fetch = jest.fn((url, options = {}) => {
    if (options.method === "PUT") {
      const body = JSON.parse(options.body);
      saves.push(body);
      return save(body);
    }
    return jsonResponse(200, planFor(url.split("month=")[1]));
  });
  return saves;
}

async function renderPage() {
  await act(async () => {
    render(
      <MemoryRouter initialEntries={["/budgets"]}>
        <Routes>
          <Route path="/budgets" element={<SetBudgets />} />
          <Route path="/" element={<p>Month screen</p>} />
        </Routes>
      </MemoryRouter>
    );
  });
}

async function save() {
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Save budgets" }));
  });
}

test("shows each spending segment with its average and budget, and yearly budgets as entered", async () => {
  setupFetchMock();
  await renderPage();

  expect(global.fetch).toHaveBeenCalledWith(
    `http://localhost:8080/budgets/plan?month=${thisMonthIso()}`
  );
  const holidays = screen
    .getByRole("rowheader", { name: /Holidays/ })
    .closest("tr");
  expect(within(holidays).getByText("£85.00")).toBeInTheDocument();
  expect(within(holidays).getByLabelText("Budget for Holidays")).toHaveValue(
    "1200"
  );
  expect(
    within(holidays).getByLabelText("Budget period for Holidays")
  ).toHaveValue("YEAR");
  expect(
    within(holidays).getByText("Sets aside £100.00 a month")
  ).toBeInTheDocument();
  expect(screen.getByLabelText("Budget for Supermarket")).toHaveValue("");
  expect(screen.getByLabelText("Savings target")).toHaveValue("500");
});

test("the total includes the savings target and yearly budgets as monthly amounts", async () => {
  setupFetchMock();
  await renderPage();

  expect(screen.getByText("£760.00 a month")).toBeInTheDocument();
  expect(screen.getByText(/from £2,290.00 available/)).toBeInTheDocument();

  fireEvent.change(screen.getByLabelText("Budget for Supermarket"), {
    target: { value: "220" },
  });
  fireEvent.change(screen.getByLabelText("Budget period for Transport"), {
    target: { value: "YEAR" },
  });

  expect(screen.getByText("£833.33 a month")).toBeInTheDocument();
});

test("saving sends only the changed budgets with the chosen month and carry-over, then returns to the month", async () => {
  const saves = setupFetchMock();
  await renderPage();
  const nextMonth = shiftMonth(thisMonthIso(), 1);

  await act(async () => {
    fireEvent.change(screen.getByLabelText("Starting from"), {
      target: { value: nextMonth },
    });
  });
  fireEvent.change(screen.getByLabelText("Budget for Supermarket"), {
    target: { value: "220" },
  });
  fireEvent.change(screen.getByLabelText("Savings target"), {
    target: { value: "550" },
  });
  fireEvent.click(
    screen.getByLabelText("Carry unspent money into the next month")
  );
  await save();

  expect(global.fetch).toHaveBeenCalledWith(
    `http://localhost:8080/budgets/plan?month=${nextMonth}`
  );
  expect(saves).toEqual([
    {
      startMonth: nextMonth,
      carryOverBudgets: false,
      budgets: [
        { segmentId: 9, amount: 550, period: "MONTH" },
        { segmentId: 3, amount: 220, period: "MONTH" },
      ],
    },
  ]);
  expect(screen.getByText("Month screen")).toBeInTheDocument();
});

test("clearing a budget saves it as £0, which stops it from that month", async () => {
  const saves = setupFetchMock();
  await renderPage();

  fireEvent.change(screen.getByLabelText("Budget for Transport"), {
    target: { value: "" },
  });
  await save();

  expect(saves[0].budgets).toEqual([
    { segmentId: 2, amount: 0, period: "MONTH" },
  ]);
});

test("an amount that isn't £0 or more isn't sent", async () => {
  const saves = setupFetchMock();
  await renderPage();

  fireEvent.change(screen.getByLabelText("Budget for Transport"), {
    target: { value: "-5" },
  });
  await save();

  expect(
    screen.getByText("Enter £0 or more for Transport.")
  ).toBeInTheDocument();
  expect(saves).toHaveLength(0);
});

test("shows the server's reason when saving fails and keeps what was typed", async () => {
  setupFetchMock(() =>
    jsonResponse(400, "The budget for Transport is too large")
  );
  await renderPage();

  fireEvent.change(screen.getByLabelText("Budget for Transport"), {
    target: { value: "99999999999" },
  });
  await save();

  expect(
    screen.getByText("The budget for Transport is too large")
  ).toBeInTheDocument();
  expect(screen.getByLabelText("Budget for Transport")).toHaveValue(
    "99999999999"
  );
  expect(screen.getByRole("button", { name: "Save budgets" })).toBeEnabled();
});

test("budgeting more than comes in is pointed out", async () => {
  setupFetchMock();
  await renderPage();

  fireEvent.change(screen.getByLabelText("Budget for Supermarket"), {
    target: { value: "2000" },
  });

  expect(screen.getByText(/more than comes in/)).toBeInTheDocument();
});

test("Cancel goes back to the month without saving", async () => {
  const saves = setupFetchMock();
  await renderPage();

  expect(screen.getByRole("link", { name: "Cancel" })).toHaveAttribute(
    "href",
    "/"
  );
  expect(saves).toHaveLength(0);
});

test("shows an error with a retry when budgets can't load", async () => {
  let fail = true;
  global.fetch = jest.fn(() =>
    fail ? jsonResponse(500, null) : jsonResponse(200, planFor(thisMonthIso()))
  );
  await renderPage();

  expect(
    screen.getByText("Couldn't load budgets. Please try again.")
  ).toBeInTheDocument();
  fail = false;
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Retry" }));
  });

  expect(screen.getByLabelText("Budget for Transport")).toHaveValue("160");
});

test("carry-over is left as it is unless the switch is changed", async () => {
  const saves = setupFetchMock();
  await renderPage();

  fireEvent.change(screen.getByLabelText("Budget for Supermarket"), {
    target: { value: "220" },
  });
  await save();

  expect(saves[0].carryOverBudgets).toBeNull();
});

test("changing the starting month reloads that month's budgets and drops unsaved changes", async () => {
  setupFetchMock();
  await renderPage();

  fireEvent.change(screen.getByLabelText("Budget for Transport"), {
    target: { value: "999" },
  });
  await act(async () => {
    fireEvent.change(screen.getByLabelText("Starting from"), {
      target: { value: shiftMonth(thisMonthIso(), 2) },
    });
  });

  expect(screen.getByLabelText("Budget for Transport")).toHaveValue("160");
});

test("without a savings segment there's no savings target, and budgets still save", async () => {
  const saves = [];
  global.fetch = jest.fn((url, options = {}) => {
    if (options.method === "PUT") {
      saves.push(JSON.parse(options.body));
      return jsonResponse(204, null);
    }
    return jsonResponse(200, {
      ...planFor(thisMonthIso()),
      savingsTarget: null,
    });
  });
  await renderPage();

  expect(screen.queryByLabelText("Savings target")).not.toBeInTheDocument();
  expect(screen.getByText("£260.00 a month")).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText("Budget for Transport"), {
    target: { value: "170" },
  });
  await save();

  expect(saves[0].budgets).toEqual([
    { segmentId: 2, amount: 170, period: "MONTH" },
  ]);
  expect(screen.getByText("Month screen")).toBeInTheDocument();
});

test("a total equal to what's available isn't flagged as more than comes in", async () => {
  setupFetchMock();
  await renderPage();

  fireEvent.change(screen.getByLabelText("Budget for Supermarket"), {
    target: { value: "1530" },
  });

  expect(screen.getByText("£2,290.00 a month")).toBeInTheDocument();
  expect(screen.queryByText(/more than comes in/)).not.toBeInTheDocument();
});
