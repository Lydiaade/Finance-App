import { act, fireEvent, render, screen, within } from "@testing-library/react";
import MonthDifferences from "./MonthDifferences";

function response(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
  });
}

const thisMonth = {
  month: "2026-12",
  throughDay: 20,
  wholeMonth: false,
  segments: [
    { segmentName: "Holidays", actual: 0, usual: 85, difference: -85 },
    {
      segmentName: "Shopping and leisure",
      actual: 118.5,
      usual: 71.5,
      difference: 47,
    },
    { segmentName: "Bills", actual: 44, usual: 44, difference: 0 },
  ],
};

function mockFetch(differences = thisMonth) {
  global.fetch = jest.fn((url) => {
    if (url.includes("/dashboard/differences"))
      return response(200, differences);
    if (url.includes("/dashboard/payees")) {
      return response(200, [
        { payee: "Amazon", amount: 62 },
        { payee: "H&M", amount: 34.5 },
        { payee: "Ikea", amount: 12 },
        { payee: "Argos", amount: 10 },
      ]);
    }
    throw new Error(`Unexpected request ${url}`);
  });
}

async function renderCard(month = "2026-12") {
  render(<MonthDifferences month={month} />);
  await act(async () => {});
}

test("each segment is compared with its usual spending by the same day, biggest change first", async () => {
  mockFetch();
  await renderCard();

  expect(
    screen.getByRole("heading", { name: "What’s different this month" })
  ).toBeInTheDocument();
  expect(
    screen.getByText(
      "Compared with your usual spending by the 20th, over the last 3 months"
    )
  ).toBeInTheDocument();
  const rows = screen.getAllByRole("button");
  expect(rows[0]).toHaveTextContent("Holidays£0.00, usually £85.00£85.00 less");
  expect(rows[1]).toHaveTextContent(
    "Shopping and leisure£118.50, usually £71.50£47.00 more"
  );
  expect(screen.getByText(/Bills is the same as usual/)).toBeInTheDocument();
});

test("choosing a segment shows who was paid, with the rest added up", async () => {
  mockFetch();
  await renderCard();

  await act(async () => {
    fireEvent.click(
      screen.getByRole("button", { name: /Shopping and leisure/ })
    );
  });

  const where = screen.getByText("Where it went").parentElement;
  expect(within(where).getByText("Amazon")).toBeInTheDocument();
  expect(within(where).getByText("H&M")).toBeInTheDocument();
  expect(within(where).getByText("Other payees")).toBeInTheDocument();
  expect(within(where).getByText("£22.00")).toBeInTheDocument();
  expect(global.fetch).toHaveBeenCalledWith(
    expect.stringContaining("segment=Shopping%20and%20leisure")
  );
});

test("a finished month is compared whole", async () => {
  mockFetch({ ...thisMonth, wholeMonth: true, throughDay: 30 });
  await renderCard("2026-11");

  expect(
    screen.getByRole("heading", { name: "What was different" })
  ).toBeInTheDocument();
});

test("a month not started yet shows nothing", async () => {
  mockFetch({
    month: "2027-01",
    throughDay: 0,
    wholeMonth: false,
    segments: [],
  });
  const { container } = render(<MonthDifferences month="2027-01" />);
  await act(async () => {});

  expect(container).toBeEmptyDOMElement();
});

test("says when there's nothing to compare yet", async () => {
  mockFetch({
    month: "2026-12",
    throughDay: 25,
    wholeMonth: false,
    segments: [],
  });
  await renderCard();

  expect(screen.getByText("No spending to compare yet.")).toBeInTheDocument();
  expect(screen.queryByText(/Choose a segment/)).not.toBeInTheDocument();
});
