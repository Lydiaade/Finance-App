import { act, fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import MergeSegment from "./MergeSegment";

const living = { id: 2, name: "Living", position: 1 };
const segments = [
  {
    id: 11,
    name: "Groceries",
    role: "SPENDING",
    group: living,
    archived: false,
  },
  { id: 12, name: "Food", role: "SPENDING", group: living, archived: false },
  { id: 13, name: "Savings", role: "SAVINGS", group: null, archived: false },
  { id: 14, name: "Old car", role: "SPENDING", group: living, archived: true },
];

function response(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
    text: () => Promise.resolve(typeof body === "string" ? body : ""),
  });
}

function mockFetch({
  preview = { transactionCount: 12, ruleCount: 2, monthlyBudget: null },
  mergeStatus = 200,
} = {}) {
  global.fetch = jest.fn((url, options = {}) => {
    if (url.endsWith("/segments")) return response(200, segments);
    if (url.endsWith("/merge-preview")) return response(200, preview);
    if (url.endsWith("/merge") && options.method === "POST") {
      return response(
        mergeStatus,
        mergeStatus === 200 ? {} : "Choose a segment that isn't archived"
      );
    }
    throw new Error(`Unexpected request ${url}`);
  });
}

async function renderPage() {
  render(
    <MemoryRouter initialEntries={["/segments/11/merge"]}>
      <Routes>
        <Route path="/segments/:id/merge" element={<MergeSegment />} />
        <Route path="/segments" element={<p>Segments page</p>} />
      </Routes>
    </MemoryRouter>
  );
  await screen.findByRole("heading", { name: "Merge Groceries" });
}

test("shows what would move and offers every other active segment", async () => {
  mockFetch();
  await renderPage();

  expect(screen.getByText("12")).toBeInTheDocument();
  expect(screen.getByText("2")).toBeInTheDocument();
  expect(screen.getByText("None set")).toBeInTheDocument();
  const options = screen
    .getAllByRole("option")
    .map((option) => option.textContent);
  expect(options).toEqual(["Choose a segment", "Food", "Savings"]);
  expect(screen.getByRole("button", { name: "Merge" })).toBeDisabled();
});

test("merging into a segment that counts the same way keeps the totals and returns to segments", async () => {
  mockFetch({
    preview: { transactionCount: 12, ruleCount: 2, monthlyBudget: 50 },
  });
  await renderPage();

  fireEvent.change(screen.getByLabelText("Merge into"), {
    target: { value: "12" },
  });
  expect(screen.getByText("What moves to Food")).toBeInTheDocument();
  expect(
    screen.getByText(
      "Budgets for the same month are added together. Your totals stay the same, and Groceries is removed."
    )
  ).toBeInTheDocument();
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Merge into Food" }));
  });

  expect(global.fetch).toHaveBeenCalledWith(
    expect.stringMatching(/\/segments\/segment\/11\/merge$/),
    expect.objectContaining({
      method: "POST",
      body: JSON.stringify({ targetSegmentId: 12 }),
    })
  );
  expect(await screen.findByText("Segments page")).toBeInTheDocument();
});

test("warns when the segment chosen counts differently", async () => {
  mockFetch();
  await renderPage();

  fireEvent.change(screen.getByLabelText("Merge into"), {
    target: { value: "13" },
  });

  expect(
    screen.getByText(
      "Savings counts as Savings, so Groceries's transactions will count that way too."
    )
  ).toBeInTheDocument();
});

test("a failed merge stays on the page with the reason", async () => {
  mockFetch({ mergeStatus: 400 });
  await renderPage();

  fireEvent.change(screen.getByLabelText("Merge into"), {
    target: { value: "12" },
  });
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Merge into Food" }));
  });

  expect(
    await screen.findByText("Choose a segment that isn't archived")
  ).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Merge into Food" })).toBeEnabled();
});
