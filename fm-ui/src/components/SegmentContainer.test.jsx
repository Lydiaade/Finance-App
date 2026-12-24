import { act, fireEvent, render, screen, within } from "@testing-library/react";
import SegmentContainer from "./SegmentContainer";

function response(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
    text: () => Promise.resolve(typeof body === "string" ? body : JSON.stringify(body ?? {})),
  });
}

const baseSegments = [
  { id: 1, name: "Groceries", role: "SPENDING" },
  { id: 2, name: "Bills", role: "SPENDING" },
  { id: 3, name: "Pension", role: "SAVINGS" },
  { id: 4, name: "Old hobby", role: "SPENDING", archived: true },
];

function setupFetchMock(handlers = {}) {
  const requests = [];
  global.fetch = jest.fn((url, options = {}) => {
    requests.push({ url, method: options.method ?? "GET", body: options.body && JSON.parse(options.body) });
    if (url.includes("/usage")) return handlers.usage ? handlers.usage(url) : response(200, { transactionCount: 0 });
    if (url.includes("/merge-preview")) return response(200, handlers.preview ?? { transactionCount: 12, ruleCount: 2, monthlyBudget: null });
    if (url.includes("/merge")) return handlers.merge ? handlers.merge() : response(200, { segment: { id: 2, name: "Bills" }, movedTransactionCount: 3, movedRuleCount: 1 });
    if (url.includes("/archive")) return response(200, { ...baseSegments[0], archived: JSON.parse(options.body).archived });
    if (options.method === "PATCH") return handlers.rename ? handlers.rename() : response(200, { segment: { id: 1, name: "Food shopping" } });
    if (options.method === "DELETE") return response(204, null);
    if (url.endsWith("/segments/segment") && options.method === "POST") {
      return handlers.add ? handlers.add() : response(201, { id: 9, name: JSON.parse(options.body).name, role: "SPENDING" });
    }
    return response(200, []);
  });
  return requests;
}

function renderContainer(props = {}) {
  const handlers = {
    onSegmentDeleted: jest.fn(),
    onSegmentRenamed: jest.fn(),
    onSegmentChanged: jest.fn(),
    onSegmentsMerged: jest.fn(),
  };
  render(<SegmentContainer segments={baseSegments} groups={[]} budgets={[]} {...handlers} {...props} />);
  return handlers;
}

async function chooseAction(segmentName, action) {
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: `Actions for ${segmentName}` }));
  });
  await act(async () => {
    fireEvent.click(screen.getByText(action));
  });
}

async function click(name) {
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name }));
  });
}

test("archived segments are hidden until asked for", async () => {
  setupFetchMock();
  renderContainer();

  expect(screen.queryByText("Old hobby")).not.toBeInTheDocument();
  await act(async () => {
    fireEvent.click(screen.getByLabelText("Show archived segments (1)"));
  });

  const row = screen.getByText("Old hobby").closest("tr");
  expect(within(row).getByText("Archived")).toBeInTheDocument();
});

test("renaming saves the new name and reports it", async () => {
  const requests = setupFetchMock();
  const { onSegmentRenamed } = renderContainer();

  await chooseAction("Groceries", "Rename");
  fireEvent.change(screen.getByLabelText("New name"), { target: { value: "Food shopping " } });
  await click("Save name");

  expect(requests.at(-1)).toEqual({ url: "http://localhost:8080/segments/segment/1", method: "PATCH", body: { name: "Food shopping" } });
  expect(onSegmentRenamed).toHaveBeenCalledWith(1, "Food shopping");
  expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
});

test("a rename clash keeps the dialog open with the reason", async () => {
  setupFetchMock({ rename: () => response(400, "A different segment named 'Bills' already exists") });
  const { onSegmentRenamed } = renderContainer();

  await chooseAction("Groceries", "Rename");
  fireEvent.change(screen.getByLabelText("New name"), { target: { value: "Bills" } });
  await click("Save name");

  expect(within(screen.getByRole("dialog")).getByText("A different segment named 'Bills' already exists")).toBeInTheDocument();
  expect(onSegmentRenamed).not.toHaveBeenCalled();
});

test("merging moves everything into the chosen segment", async () => {
  const requests = setupFetchMock();
  const { onSegmentsMerged } = renderContainer();

  await chooseAction("Groceries", "Merge into…");
  const dialog = screen.getByRole("dialog");
  expect(within(dialog).queryByRole("option", { name: "Old hobby" })).not.toBeInTheDocument();
  expect(within(dialog).queryByRole("option", { name: "Groceries" })).not.toBeInTheDocument();
  fireEvent.change(within(dialog).getByLabelText("Merge into"), { target: { value: "2" } });
  await click("Merge");

  expect(requests.at(-1)).toEqual({ url: "http://localhost:8080/segments/segment/1/merge", method: "POST", body: { targetSegmentId: 2 } });
  expect(onSegmentsMerged).toHaveBeenCalled();
});

test("the merge dialog previews what will move", async () => {
  setupFetchMock({ preview: { transactionCount: 12, ruleCount: 2, monthlyBudget: 75 } });
  renderContainer();

  await chooseAction("Groceries", "Merge into…");
  fireEvent.change(screen.getByLabelText("Merge into"), { target: { value: "2" } });

  const preview = await screen.findByLabelText("What moves to Bills");
  expect(within(preview).getByText("12")).toBeInTheDocument();
  expect(within(preview).getByText("2")).toBeInTheDocument();
  expect(within(preview).getByText("£75.00")).toBeInTheDocument();
  expect(screen.getByText(/Budgets for the same month are added together. Your totals stay the same, and Groceries is removed./)).toBeInTheDocument();
});

test("adding a segment shows it, or the reason it was refused", async () => {
  setupFetchMock({ add: () => response(400, "A segment named 'Bills' already exists") });
  renderContainer({ onSegmentAdded: jest.fn() });

  fireEvent.change(screen.getByLabelText("Add a new segment"), { target: { value: "Bills" } });
  await act(async () => {
    fireEvent.keyDown(screen.getByLabelText("Add a new segment"), { key: "Enter" });
  });

  expect(screen.getByRole("alert")).toHaveTextContent("A segment named 'Bills' already exists");
  expect(screen.getByLabelText("Add a new segment")).toHaveValue("Bills");
});

test("a new segment is passed back and the box cleared", async () => {
  setupFetchMock();
  const onSegmentAdded = jest.fn();
  renderContainer({ onSegmentAdded });

  fireEvent.change(screen.getByLabelText("Add a new segment"), { target: { value: "Pets" } });
  await act(async () => {
    fireEvent.keyDown(screen.getByLabelText("Add a new segment"), { key: "Enter" });
  });

  expect(onSegmentAdded).toHaveBeenCalledWith({ id: 9, name: "Pets", role: "SPENDING" });
  expect(screen.getByLabelText("Add a new segment")).toHaveValue("");
});

test("merging into a segment with a different role warns how the transactions will count", async () => {
  setupFetchMock();
  renderContainer();

  await chooseAction("Groceries", "Merge into…");
  fireEvent.change(screen.getByLabelText("Merge into"), { target: { value: "3" } });

  expect(screen.getByText(/Pension counts as Savings/)).toBeInTheDocument();
});

test("an unused segment is deleted after confirming", async () => {
  const requests = setupFetchMock();
  const { onSegmentDeleted } = renderContainer();

  await chooseAction("Bills", "Delete");
  expect(screen.getByText("Its budget and payee rules are deleted too.")).toBeInTheDocument();
  expect(requests.some((request) => request.method === "DELETE")).toBe(false);
  await act(async () => {
    fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Delete" }));
  });

  expect(requests.at(-1)).toEqual({ url: "http://localhost:8080/segments/segment/2", method: "DELETE", body: undefined });
  expect(onSegmentDeleted).toHaveBeenCalledWith(2);
});

test("a segment in use can't be deleted and offers archive or merge instead", async () => {
  const requests = setupFetchMock({ usage: () => response(200, { transactionCount: 5 }) });
  const { onSegmentChanged, onSegmentDeleted } = renderContainer();

  await chooseAction("Groceries", "Delete");
  expect(screen.getByText(/5 transactions use this segment, so it can't be deleted/)).toBeInTheDocument();
  expect(within(screen.getByRole("dialog")).queryByRole("button", { name: "Delete" })).not.toBeInTheDocument();
  await click("Archive instead");

  expect(requests.at(-1)).toEqual({ url: "http://localhost:8080/segments/segment/1/archive", method: "PATCH", body: { archived: true } });
  expect(onSegmentChanged).toHaveBeenCalledWith(expect.objectContaining({ id: 1, archived: true }));
  expect(onSegmentDeleted).not.toHaveBeenCalled();
});

test("Merge instead switches to the merge dialog", async () => {
  setupFetchMock({ usage: () => response(200, { transactionCount: 1 }) });
  renderContainer();

  await chooseAction("Groceries", "Delete");
  await click("Merge instead");

  expect(screen.getByLabelText("Merge into")).toBeInTheDocument();
});

test("a failed usage check shows an error and deletes nothing", async () => {
  const requests = setupFetchMock({ usage: () => response(500, null) });
  const { onSegmentDeleted } = renderContainer();

  await chooseAction("Groceries", "Delete");

  expect(screen.getByRole("alert")).toHaveTextContent("Couldn't check how many transactions use this segment");
  expect(requests.some((request) => request.method === "DELETE")).toBe(false);
  expect(onSegmentDeleted).not.toHaveBeenCalled();
});

test("archiving from the menu reports the updated segment", async () => {
  setupFetchMock();
  const { onSegmentChanged } = renderContainer();

  await chooseAction("Groceries", "Archive");

  expect(onSegmentChanged).toHaveBeenCalledWith(expect.objectContaining({ id: 1, archived: true }));
});

test("lists segments in group order with ungrouped segments last", () => {
  setupFetchMock();
  const groups = [
    { id: 1, name: "Food", position: 3 },
    { id: 2, name: "Transport", position: 4 },
  ];
  render(
    <SegmentContainer
      segments={[
        { id: 1, name: "Dog", group: null },
        { id: 2, name: "Car", group: groups[1] },
        { id: 3, name: "Supermarket", group: groups[0] },
        { id: 4, name: "Eating out", group: groups[0] },
      ]}
      groups={groups}
      budgets={[]}
      onSegmentDeleted={jest.fn()}
      onSegmentRenamed={jest.fn()}
    />
  );

  const names = [...document.querySelectorAll("td.segmentName")].map((cell) => cell.textContent);
  expect(names).toEqual(["Eating out", "Supermarket", "Car", "Dog"]);
  expect(screen.getByRole("combobox", { name: "Group for Car" })).toHaveValue("2");
  expect(screen.getByRole("combobox", { name: "Group for Dog" })).toHaveValue("");
});
