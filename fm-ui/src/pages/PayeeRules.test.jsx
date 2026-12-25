import { act, fireEvent, render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import PayeeRules from "./PayeeRules";

const segments = [
  {
    id: 1,
    name: "Food",
    role: "SPENDING",
    group: { name: "Living", position: 1 },
  },
  {
    id: 2,
    name: "Transport",
    role: "SPENDING",
    group: { name: "Living", position: 1 },
  },
  {
    id: 3,
    name: "Savings",
    role: "SAVINGS",
    group: { name: "Savings", position: 2 },
  },
  { id: 4, name: "Old", role: "SPENDING", archived: true },
];

const rules = [
  {
    id: 5,
    pattern: "ASDA",
    segment: "Food",
    matchType: "CONTAINS",
    timesUsed: 31,
  },
  {
    id: 6,
    pattern: "RAINY DAY",
    segment: "Savings",
    matchType: "EXACT",
    timesUsed: 12,
  },
];

function response(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
    text: () => Promise.resolve(typeof body === "string" ? body : ""),
  });
}

let requests;

function mockFetch({
  loadedRules = rules,
  previewCount = 3,
  patchStatus = 200,
} = {}) {
  requests = [];
  global.fetch = jest.fn((url, options = {}) => {
    const method = options.method ?? "GET";
    const path = url.replace(/^https?:\/\/[^/]+/, "");
    if (method !== "GET")
      requests.push({
        method,
        path,
        body: options.body ? JSON.parse(options.body) : undefined,
      });
    if (path === "/segments") return response(200, segments);
    if (path === "/payee-rules" && method === "GET")
      return response(200, loadedRules);
    if (path.startsWith("/payee-rules/preview"))
      return response(200, { matchingUncategorisedCount: previewCount });
    if (path === "/payee-rules" && method === "POST") {
      return response(201, {
        rule: { id: 7, pattern: "GREGGS", segment: "Food" },
        updatedTransactionCount: 3,
      });
    }
    if (method === "PATCH") {
      return patchStatus === 200
        ? response(200, {})
        : response(400, "There's already a rule for ASDA");
    }
    if (method === "DELETE") return response(204, "");
    throw new Error(`Unexpected request ${method} ${url}`);
  });
}

async function renderPage() {
  render(
    <MemoryRouter initialEntries={["/payee-rules"]}>
      <PayeeRules />
    </MemoryRouter>
  );
  await screen.findByText("ASDA");
  await screen.findAllByRole("option", { name: "Transport" });
}

const rulesTable = () => screen.getByRole("table");

test("lists every rule with its segment and how often it's used", async () => {
  mockFetch();
  await renderPage();

  const rows = within(rulesTable()).getAllByRole("row").slice(1);
  expect(rows.map((row) => row.textContent)).toEqual([
    "ASDAPayee containsFood31Edit",
    "RAINY DAYExactly this payeeSavings, transfer12Edit",
  ]);
  expect(screen.getByRole("link", { name: "Payee rules" })).toHaveClass(
    "active"
  );
});

test("says how to make a rule when there are none", async () => {
  mockFetch({ loadedRules: [] });
  render(
    <MemoryRouter>
      <PayeeRules />
    </MemoryRouter>
  );

  expect(await screen.findByText(/No rules yet/)).toBeInTheDocument();
});

test("adding a rule offers to fill in the matching uncategorised transactions", async () => {
  mockFetch();
  await renderPage();

  fireEvent.change(screen.getByLabelText("Payee contains"), {
    target: { value: "greggs" },
  });
  fireEvent.change(screen.getByLabelText("Use this segment"), {
    target: { value: "Food" },
  });
  expect(
    screen.getByText(
      "Covers every payee containing GREGGS, such as GREGGS 1204."
    )
  ).toBeInTheDocument();
  expect(
    await screen.findByLabelText("Also apply to 3 uncategorised transactions")
  ).toBeChecked();
  expect(screen.queryByRole("option", { name: "Old" })).not.toBeInTheDocument();

  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Add rule" }));
  });

  expect(requests).toEqual([
    {
      method: "POST",
      path: "/payee-rules",
      body: { pattern: "greggs", segment: "Food", applyToUncategorised: true },
    },
  ]);
  expect(
    await screen.findByText(
      "Rule saved. 3 uncategorised transactions moved to Food."
    )
  ).toBeInTheDocument();
});

test("a rule needs at least three characters and a segment", async () => {
  mockFetch();
  await renderPage();

  fireEvent.change(screen.getByLabelText("Payee contains"), {
    target: { value: "AS" },
  });
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Add rule" }));
  });

  expect(
    screen.getByText("Enter at least 3 characters and choose a segment.")
  ).toBeInTheDocument();
  expect(requests).toEqual([]);
});

test("a rule's pattern and segment can be edited", async () => {
  mockFetch();
  await renderPage();

  fireEvent.click(
    screen.getByRole("button", { name: "Edit the rule for ASDA" })
  );
  const dialog = screen.getByRole("dialog");
  fireEvent.change(within(dialog).getByLabelText("Payee contains"), {
    target: { value: " ASDA STORES " },
  });
  fireEvent.change(within(dialog).getByLabelText("Use this segment"), {
    target: { value: "Transport" },
  });
  await act(async () => {
    fireEvent.click(within(dialog).getByRole("button", { name: "Save" }));
  });

  expect(requests).toEqual([
    {
      method: "PATCH",
      path: "/payee-rules/5",
      body: { pattern: "ASDA STORES", segment: "Transport" },
    },
  ]);
  expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
});

test("an exact rule is labelled as one when edited", async () => {
  mockFetch();
  await renderPage();

  fireEvent.click(
    screen.getByRole("button", { name: "Edit the rule for RAINY DAY" })
  );

  expect(
    within(screen.getByRole("dialog")).getByLabelText("Payee is exactly")
  ).toHaveValue("RAINY DAY");
});

test("a failed edit keeps the dialog open with the reason", async () => {
  mockFetch({ patchStatus: 400 });
  await renderPage();

  fireEvent.click(
    screen.getByRole("button", { name: "Edit the rule for RAINY DAY" })
  );
  await act(async () => {
    fireEvent.click(
      within(screen.getByRole("dialog")).getByRole("button", { name: "Save" })
    );
  });

  expect(
    within(screen.getByRole("dialog")).getByText(
      "There's already a rule for ASDA"
    )
  ).toBeInTheDocument();
});

test("a rule can be deleted from its edit dialog", async () => {
  mockFetch();
  await renderPage();

  fireEvent.click(
    screen.getByRole("button", { name: "Edit the rule for ASDA" })
  );
  await act(async () => {
    fireEvent.click(
      within(screen.getByRole("dialog")).getByRole("button", {
        name: "Delete rule",
      })
    );
  });

  expect(requests).toEqual([
    { method: "DELETE", path: "/payee-rules/5", body: undefined },
  ]);
});
