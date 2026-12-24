import { act, fireEvent, render, screen } from "@testing-library/react";
import SegmentBudgetCell from "./SegmentBudgetCell";
import { thisMonthIso } from "../helpers/budgets";

const car = { id: 3, name: "Car" };

function jsonResponse(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
    text: () => Promise.resolve(typeof body === "string" ? body : ""),
  });
}

function setupFetchMock(handler = () => jsonResponse(200, {})) {
  const requests = [];
  global.fetch = jest.fn((url, options = {}) => {
    requests.push({ url, method: options.method, body: options.body && JSON.parse(options.body) });
    return handler(url, options);
  });
  return requests;
}

function renderCell(budgets = [], onBudgetsChanged = jest.fn()) {
  render(<SegmentBudgetCell segment={car} budgets={budgets} onBudgetsChanged={onBudgetsChanged} />);
  return onBudgetsChanged;
}

async function clickButton(name) {
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name }));
  });
}

test("shows no budget and a way to set one", () => {
  renderCell();

  expect(screen.getByText("No budget")).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Set budget for Car" })).toBeInTheDocument();
});

test("shows the current monthly budget and an upcoming change", () => {
  renderCell([
    { segmentId: 3, segmentName: "Car", monthlyAmount: 100, startMonth: "2000-01" },
    { segmentId: 3, segmentName: "Car", monthlyAmount: 120, startMonth: "2999-04" },
  ]);

  expect(screen.getByText(/£100.00 a month/)).toBeInTheDocument();
  expect(screen.getByText(/£120.00 from Apr 2999/)).toBeInTheDocument();
});

test("saves a monthly budget from this month", async () => {
  const requests = setupFetchMock();
  const onBudgetsChanged = renderCell();

  await clickButton("Set budget for Car");
  fireEvent.change(screen.getByLabelText("Amount (£)"), { target: { value: "100" } });
  await clickButton("Save budget");

  expect(requests).toEqual([
    {
      url: "http://localhost:8080/budgets/segment/3",
      method: "PUT",
      body: { monthlyAmount: 100, startMonth: thisMonthIso() },
    },
  ]);
  expect(onBudgetsChanged).toHaveBeenCalled();
  expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
});

test("a yearly amount is saved as its monthly share from the chosen month", async () => {
  const requests = setupFetchMock();
  renderCell();

  await clickButton("Set budget for Car");
  fireEvent.change(screen.getByLabelText("Amount (£)"), { target: { value: "1000" } });
  fireEvent.change(screen.getByLabelText("Per"), { target: { value: "year" } });
  fireEvent.change(screen.getByLabelText("Starting from"), { target: { value: "2026-04" } });

  expect(screen.getByText(/That's £83.33 a month/)).toBeInTheDocument();
  await clickButton("Save budget");

  expect(requests[0].body).toEqual({ monthlyAmount: 83.33, startMonth: "2026-04" });
});

test("a negative or missing amount is not sent", async () => {
  const requests = setupFetchMock();
  renderCell();

  await clickButton("Set budget for Car");
  fireEvent.change(screen.getByLabelText("Amount (£)"), { target: { value: "-5" } });
  await clickButton("Save budget");

  expect(screen.getByText("Enter an amount of £0 or more and a start month.")).toBeInTheDocument();
  expect(requests).toHaveLength(0);
});

test("shows the server's reason when saving fails and keeps the dialog open", async () => {
  setupFetchMock(() => jsonResponse(400, "Monthly amount cannot be negative"));
  const onBudgetsChanged = renderCell();

  await clickButton("Set budget for Car");
  fireEvent.change(screen.getByLabelText("Amount (£)"), { target: { value: "10" } });
  await clickButton("Save budget");

  expect(screen.getByText("Monthly amount cannot be negative")).toBeInTheDocument();
  expect(screen.getByRole("dialog")).toBeInTheDocument();
  expect(onBudgetsChanged).not.toHaveBeenCalled();
});

test("an existing budget can be removed", async () => {
  const requests = setupFetchMock(() => jsonResponse(204, null));
  const onBudgetsChanged = renderCell([
    { segmentId: 3, segmentName: "Car", monthlyAmount: 100, startMonth: "2000-01" },
  ]);

  await clickButton("Change budget for Car");
  expect(screen.getByLabelText("Amount (£)")).toHaveValue(100);
  await clickButton("Remove budget");
  expect(requests).toHaveLength(0);
  await clickButton("Delete all budget history");

  expect(requests[0]).toEqual({ url: "http://localhost:8080/budgets/segment/3", method: "DELETE", body: undefined });
  expect(onBudgetsChanged).toHaveBeenCalled();
});
