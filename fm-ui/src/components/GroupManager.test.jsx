import { act, fireEvent, render, screen } from "@testing-library/react";
import GroupManager from "./GroupManager";

const groups = [
  { id: 1, name: "Income", position: 0 },
  { id: 2, name: "Pets", position: 1 },
  { id: 3, name: "Savings", position: 2 },
];
const segments = [
  { id: 10, name: "Salary", group: groups[0] },
  { id: 11, name: "Savings", group: groups[2] },
];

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

function renderManager() {
  const onGroupsChanged = jest.fn();
  render(<GroupManager groups={groups} segments={segments} onGroupsChanged={onGroupsChanged} />);
  return onGroupsChanged;
}

async function click(name) {
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name }));
  });
}

test("lists groups in order with how many segments each holds", () => {
  setupFetchMock();
  renderManager();

  expect(screen.getAllByRole("listitem").map((item) => item.textContent.split("(")[0].trim())).toEqual(["Income", "Pets", "Savings"]);
  expect(screen.getByText("Income").textContent).toContain("(1)");
});

test("the first group can't move up, the last can't move down, and groups with segments can't be deleted", () => {
  setupFetchMock();
  renderManager();

  expect(screen.getByRole("button", { name: "Move Income up" })).toBeDisabled();
  expect(screen.getByRole("button", { name: "Move Savings down" })).toBeDisabled();
  expect(screen.getByRole("button", { name: "Delete Income" })).toBeDisabled();
  expect(screen.getByRole("button", { name: "Delete Pets" })).toBeEnabled();
});

test("moving a group sends the direction and reloads", async () => {
  const requests = setupFetchMock();
  const onGroupsChanged = renderManager();

  await click("Move Pets up");

  expect(requests[0]).toEqual({ url: "http://localhost:8080/segments/groups/2/move", method: "POST", body: { direction: "up" } });
  expect(onGroupsChanged).toHaveBeenCalled();
});

test("renaming a group saves the new name", async () => {
  const requests = setupFetchMock();
  const onGroupsChanged = renderManager();

  await click("Rename Pets");
  fireEvent.change(screen.getByLabelText("New name for Pets"), { target: { value: "Animals " } });
  await click("Save");

  expect(requests[0]).toEqual({ url: "http://localhost:8080/segments/groups/2", method: "PATCH", body: { name: "Animals" } });
  expect(onGroupsChanged).toHaveBeenCalled();
  expect(screen.queryByLabelText("New name for Pets")).not.toBeInTheDocument();
});

test("adding a group and deleting an empty one", async () => {
  const requests = setupFetchMock((url, options) => jsonResponse(options.method === "DELETE" ? 204 : 201, { id: 4, name: "Car", position: 3 }));
  renderManager();

  fireEvent.change(screen.getByLabelText("New group name"), { target: { value: "Car" } });
  await click("Add group");
  await click("Delete Pets");

  expect(requests[0]).toEqual({ url: "http://localhost:8080/segments/groups", method: "POST", body: { name: "Car" } });
  expect(requests[1]).toEqual({ url: "http://localhost:8080/segments/groups/2", method: "DELETE", body: undefined });
  expect(screen.getByLabelText("New group name")).toHaveValue("");
});

test("shows the reason when a change is refused", async () => {
  setupFetchMock(() => jsonResponse(400, "A group named 'Income' already exists"));
  const onGroupsChanged = renderManager();

  fireEvent.change(screen.getByLabelText("New group name"), { target: { value: "income" } });
  await click("Add group");

  expect(screen.getByText("A group named 'Income' already exists")).toBeInTheDocument();
  expect(onGroupsChanged).not.toHaveBeenCalled();
  expect(screen.getByLabelText("New group name")).toHaveValue("income");
});
