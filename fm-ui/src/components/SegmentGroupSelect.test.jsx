import { act, fireEvent, render, screen } from "@testing-library/react";
import SegmentGroupSelect from "./SegmentGroupSelect";

const groups = [
  { id: 1, name: "Food", position: 3 },
  { id: 2, name: "Transport", position: 4 },
];

function jsonResponse(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
    text: () => Promise.resolve(typeof body === "string" ? body : ""),
  });
}

async function choose(value) {
  await act(async () => {
    fireEvent.change(screen.getByRole("combobox", { name: "Group for Car" }), { target: { value } });
  });
}

test("shows the segment's group", () => {
  render(<SegmentGroupSelect segment={{ id: 9, name: "Car", group: groups[1] }} groups={groups} onSegmentChanged={jest.fn()} />);

  expect(screen.getByRole("combobox", { name: "Group for Car" })).toHaveValue("2");
});

test("choosing a group saves it and passes back the updated segment", async () => {
  const updated = { id: 9, name: "Car", group: groups[0] };
  global.fetch = jest.fn(() => jsonResponse(200, updated));
  const onSegmentChanged = jest.fn();
  render(<SegmentGroupSelect segment={{ id: 9, name: "Car", group: null }} groups={groups} onSegmentChanged={onSegmentChanged} />);

  await choose("1");

  expect(global.fetch).toHaveBeenCalledWith(
    "http://localhost:8080/segments/segment/9/group",
    expect.objectContaining({ method: "PATCH", body: JSON.stringify({ groupId: 1 }) })
  );
  expect(onSegmentChanged).toHaveBeenCalledWith(updated);
});

test("choosing No group sends no group", async () => {
  global.fetch = jest.fn(() => jsonResponse(200, { id: 9, name: "Car", group: null }));
  render(<SegmentGroupSelect segment={{ id: 9, name: "Car", group: groups[0] }} groups={groups} onSegmentChanged={jest.fn()} />);

  await choose("");

  expect(global.fetch.mock.calls[0][1].body).toBe(JSON.stringify({ groupId: null }));
});

test("shows an error when saving fails", async () => {
  global.fetch = jest.fn(() => jsonResponse(400, "This group does not exist"));
  const onSegmentChanged = jest.fn();
  render(<SegmentGroupSelect segment={{ id: 9, name: "Car", group: null }} groups={groups} onSegmentChanged={onSegmentChanged} />);

  await choose("2");

  expect(screen.getByRole("alert")).toHaveTextContent("This group does not exist");
  expect(onSegmentChanged).not.toHaveBeenCalled();
});
