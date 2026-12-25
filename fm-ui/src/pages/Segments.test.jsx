import { act, fireEvent, render, screen, within } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import Segments from "./Segments";

const income = { id: 1, name: "Income", position: 0 };
const living = { id: 2, name: "Living", position: 1 };
const empty = { id: 3, name: "Spare", position: 2 };

const segments = [
  {
    id: 10,
    name: "Salary",
    role: "TAKE_HOME_PAY",
    group: income,
    archived: false,
  },
  {
    id: 11,
    name: "Supermarket",
    role: "SPENDING",
    group: living,
    archived: false,
  },
  { id: 12, name: "Bills", role: "SPENDING", group: living, archived: false },
  { id: 13, name: "Gifts", role: "SPENDING", group: null, archived: false },
  {
    id: 15,
    name: "ISA",
    role: "SAVINGS",
    group: null,
    archived: false,
    countsTowardsIsa: true,
  },
  { id: 14, name: "Old car", role: "SPENDING", group: living, archived: true },
];
const counts = [
  { segmentId: 10, transactionCount: 12 },
  { segmentId: 11, transactionCount: 1 },
  { segmentId: 12, transactionCount: 36 },
  { segmentId: 13, transactionCount: 0 },
  { segmentId: 14, transactionCount: 4 },
  { segmentId: 15, transactionCount: 2 },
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

function mockFetch(overrides = {}) {
  requests = [];
  global.fetch = jest.fn((url, options = {}) => {
    const method = options.method ?? "GET";
    const path = url.replace(/^https?:\/\/[^/]+/, "");
    requests.push({
      method,
      path,
      body: options.body ? JSON.parse(options.body) : undefined,
    });
    const key = `${method} ${path}`;
    if (overrides[key]) return overrides[key]();
    if (key === "GET /segments") return response(200, segments);
    if (key === "GET /segments/groups")
      return response(200, [living, income, empty]);
    if (key === "GET /segments/transaction-counts")
      return response(200, counts);
    if (key === "POST /segments/segment")
      return response(201, { id: 20, name: "Pets" });
    if (method === "DELETE") return response(204, "");
    return response(200, {});
  });
}

function writes() {
  return requests.filter((request) => request.method !== "GET");
}

async function renderPage() {
  render(
    <MemoryRouter initialEntries={["/segments"]}>
      <Routes>
        <Route path="/segments" element={<Segments />} />
        <Route path="/segments/:id/merge" element={<p>Merge page</p>} />
      </Routes>
    </MemoryRouter>
  );
  await screen.findByText("5 segments in 3 groups");
}

function group(name) {
  return screen.getByRole("region", { name });
}

function openGroup(name) {
  fireEvent.click(
    within(group(name)).getByRole("button", { name: new RegExp(`^${name}`) })
  );
}

async function chooseFromMenu(label, item) {
  fireEvent.click(screen.getByRole("button", { name: label }));
  fireEvent.click(await screen.findByRole("button", { name: item }));
}

async function submit(name) {
  await act(async () => {
    fireEvent.click(
      within(screen.getByRole("dialog")).getByRole("button", { name })
    );
  });
}

beforeEach(() => {
  localStorage.clear();
  mockFetch();
});

test("groups are listed in order, closed, with how many segments each has", async () => {
  await renderPage();

  const toggles = screen
    .getAllByRole("button", { expanded: false })
    .filter((button) => button.classList.contains("segment-group-toggle"));
  expect(toggles.map((button) => button.textContent)).toEqual([
    "Income1",
    "Living2",
    "Spare0",
    "No group2",
  ]);
  expect(screen.queryByText("Supermarket")).not.toBeInTheDocument();
});

test("opening a group shows each segment with how it counts and how often it's used", async () => {
  await renderPage();

  openGroup("Living");

  const rows = within(group("Living")).getAllByRole("listitem");
  expect(rows.map((row) => row.textContent)).toEqual([
    expect.stringContaining("BillsSpending, 36 transactions"),
    expect.stringContaining("SupermarketSpending, 1 transaction"),
  ]);
  expect(
    within(group("Living")).getByRole("button", { name: /^Living/ })
  ).toHaveAttribute("aria-expanded", "true");
});

test("open groups are remembered", async () => {
  await renderPage();
  openGroup("Income");

  expect(JSON.parse(localStorage.getItem("fm-open-segment-groups"))).toEqual([
    "1",
  ]);
});

test("any segment can be renamed from its menu, even an unused one", async () => {
  await renderPage();
  openGroup("No group");

  await chooseFromMenu("Options for Gifts", "Rename");
  fireEvent.change(screen.getByLabelText("New name"), {
    target: { value: " Presents " },
  });
  await submit("Save");

  expect(writes()).toEqual([
    {
      method: "PATCH",
      path: "/segments/segment/13",
      body: { name: "Presents" },
    },
  ]);
  expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
});

test("a failed rename keeps the dialog open with the reason", async () => {
  mockFetch({
    "PATCH /segments/segment/13": () =>
      response(400, "A segment named 'Bills' already exists"),
  });
  await renderPage();
  openGroup("No group");

  await chooseFromMenu("Options for Gifts", "Rename");
  fireEvent.change(screen.getByLabelText("New name"), {
    target: { value: "Bills" },
  });
  await submit("Save");

  expect(
    within(screen.getByRole("dialog")).getByText(
      "A segment named 'Bills' already exists"
    )
  ).toBeInTheDocument();
});

test("Delete is offered only for a segment no transactions use", async () => {
  await renderPage();
  openGroup("Living");
  openGroup("No group");

  fireEvent.click(screen.getByRole("button", { name: "Options for Bills" }));
  expect(
    screen.queryByRole("button", { name: "Delete" })
  ).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "Options for Bills" }));

  await chooseFromMenu("Options for Gifts", "Delete");
  await submit("Delete");

  expect(writes()).toEqual([
    { method: "DELETE", path: "/segments/segment/13", body: undefined },
  ]);
});

test("a segment can be moved to a group and change how it counts", async () => {
  await renderPage();
  openGroup("No group");

  await chooseFromMenu("Options for Gifts", "Move to a group");
  fireEvent.change(screen.getByLabelText("Group"), { target: { value: "2" } });
  await submit("Save");
  await chooseFromMenu("Options for Gifts", "Change how it counts");
  fireEvent.change(screen.getByLabelText("Counts as"), {
    target: { value: "GIVING" },
  });
  await submit("Save");

  expect(writes()).toEqual([
    {
      method: "PATCH",
      path: "/segments/segment/13/group",
      body: { groupId: 2 },
    },
    {
      method: "PATCH",
      path: "/segments/segment/13/role",
      body: { role: "GIVING" },
    },
  ]);
});

test("Merge into opens the merge page", async () => {
  await renderPage();
  openGroup("Living");

  await chooseFromMenu("Options for Supermarket", "Merge into…");

  expect(screen.getByText("Merge page")).toBeInTheDocument();
});

test("archived segments are hidden until asked for, and can be unarchived", async () => {
  await renderPage();

  expect(screen.queryByText("Old car")).not.toBeInTheDocument();
  fireEvent.click(
    screen.getByRole("button", { name: "Show 1 archived segment" })
  );
  expect(within(group("Archived")).getByText("Old car")).toBeInTheDocument();

  fireEvent.click(screen.getByRole("button", { name: "Options for Old car" }));
  const unarchive = await screen.findByRole("button", { name: "Unarchive" });
  await act(async () => {
    fireEvent.click(unarchive);
  });

  expect(writes()).toEqual([
    {
      method: "PATCH",
      path: "/segments/segment/14/archive",
      body: { archived: false },
    },
  ]);
});

test("Add segment can put the new segment straight into a group", async () => {
  await renderPage();

  fireEvent.click(screen.getByRole("button", { name: "Add segment" }));
  fireEvent.change(screen.getByLabelText("Name"), {
    target: { value: "Pets" },
  });
  fireEvent.change(screen.getByLabelText("Group"), { target: { value: "2" } });
  await act(async () => {
    fireEvent.click(
      within(screen.getByRole("dialog")).getByRole("button", {
        name: "Add segment",
      })
    );
  });

  expect(writes()).toEqual([
    { method: "POST", path: "/segments/segment", body: { name: "Pets" } },
    {
      method: "PATCH",
      path: "/segments/segment/20/group",
      body: { groupId: 2 },
    },
  ]);
});

test("Add group adds a group", async () => {
  await renderPage();

  fireEvent.click(screen.getByRole("button", { name: "Add group" }));
  fireEvent.change(screen.getByLabelText("Name"), {
    target: { value: "Pets" },
  });
  await act(async () => {
    fireEvent.click(
      within(screen.getByRole("dialog")).getByRole("button", {
        name: "Add group",
      })
    );
  });

  expect(writes()).toEqual([
    { method: "POST", path: "/segments/groups", body: { name: "Pets" } },
  ]);
});

test("a group can be renamed and moved, and deleted only when it's empty", async () => {
  await renderPage();

  fireEvent.click(
    screen.getByRole("button", { name: "Options for the Income group" })
  );
  expect(screen.getByRole("button", { name: "Move up" })).toHaveClass(
    "disabled"
  );
  expect(
    screen.queryByRole("button", { name: "Delete group" })
  ).not.toBeInTheDocument();
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Move down" }));
  });

  await chooseFromMenu("Options for the Spare group", "Delete group");
  await submit("Delete group");

  expect(writes()).toEqual([
    {
      method: "POST",
      path: "/segments/groups/1/move",
      body: { direction: "down" },
    },
    { method: "DELETE", path: "/segments/groups/3", body: undefined },
  ]);
});

test("shows an error with a retry when segments can't load", async () => {
  mockFetch({ "GET /segments/transaction-counts": () => response(500, "") });
  render(
    <MemoryRouter>
      <Segments />
    </MemoryRouter>
  );

  expect(
    await screen.findByText("Couldn't load how often each segment is used.")
  ).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Retry" })).toBeInTheDocument();
});

test("a segment can be marked as counting towards the ISA allowance, and unmarked", async () => {
  await renderPage();
  openGroup("No group");

  expect(
    within(group("No group")).getByText(
      /Savings, 2 transactions, counts towards ISA allowance/
    )
  ).toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "Options for Gifts" }));
  const mark = await screen.findByRole("button", {
    name: "Count towards ISA allowance",
  });
  await act(async () => {
    fireEvent.click(mark);
  });
  fireEvent.click(screen.getByRole("button", { name: "Options for ISA" }));
  const unmark = await screen.findByRole("button", {
    name: "Stop counting towards ISA allowance",
  });
  await act(async () => {
    fireEvent.click(unmark);
  });

  expect(writes()).toEqual([
    {
      method: "PATCH",
      path: "/segments/segment/13/isa",
      body: { countsTowardsIsa: true },
    },
    {
      method: "PATCH",
      path: "/segments/segment/15/isa",
      body: { countsTowardsIsa: false },
    },
  ]);
});

test("a segment can be set aside or spread through the month", async () => {
  await renderPage();
  openGroup("No group");

  fireEvent.click(screen.getByRole("button", { name: "Options for Gifts" }));
  const setAside = await screen.findByRole("button", {
    name: "Set aside each month",
  });
  await act(async () => {
    fireEvent.click(setAside);
  });

  expect(writes()).toEqual([
    {
      method: "PATCH",
      path: "/segments/segment/13/set-aside",
      body: { setAside: true },
    },
  ]);
});
