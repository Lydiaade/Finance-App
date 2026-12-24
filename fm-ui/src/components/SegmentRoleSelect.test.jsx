import { act, fireEvent, render, screen } from "@testing-library/react";
import SegmentRoleSelect from "./SegmentRoleSelect";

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
    fireEvent.change(screen.getByRole("combobox", { name: "Role for House deposit" }), { target: { value } });
  });
}

test("shows the segment's role", () => {
  render(<SegmentRoleSelect segment={{ id: 4, name: "House deposit", role: "SAVINGS" }} onSegmentChanged={jest.fn()} />);

  expect(screen.getByRole("combobox", { name: "Role for House deposit" })).toHaveValue("SAVINGS");
});

test("choosing a role saves it and passes back the updated segment", async () => {
  const updated = { id: 4, name: "House deposit", role: "SAVINGS" };
  global.fetch = jest.fn(() => jsonResponse(200, updated));
  const onSegmentChanged = jest.fn();
  render(<SegmentRoleSelect segment={{ id: 4, name: "House deposit", role: "SPENDING" }} onSegmentChanged={onSegmentChanged} />);

  await choose("SAVINGS");

  expect(global.fetch).toHaveBeenCalledWith(
    "http://localhost:8080/segments/segment/4/role",
    expect.objectContaining({ method: "PATCH", body: JSON.stringify({ role: "SAVINGS" }) })
  );
  expect(onSegmentChanged).toHaveBeenCalledWith(updated);
});

test("shows an error and keeps the old role when saving fails", async () => {
  global.fetch = jest.fn(() => jsonResponse(400, "Role is required"));
  const onSegmentChanged = jest.fn();
  render(<SegmentRoleSelect segment={{ id: 4, name: "House deposit", role: "SPENDING" }} onSegmentChanged={onSegmentChanged} />);

  await choose("GIVING");

  expect(screen.getByRole("alert")).toHaveTextContent("Role is required");
  expect(onSegmentChanged).not.toHaveBeenCalled();
  expect(screen.getByRole("combobox", { name: "Role for House deposit" })).toHaveValue("SPENDING");
});
