import { act, fireEvent, render, screen } from "@testing-library/react";
import CategorisePanel from "./CategorisePanel";

const boots = {
  id: 7,
  date: "2026-12-10",
  amount: -12.4,
  paid_to: "Boots",
  accountName: "Everyday account",
  segment: "Undefined",
  type: "SPENDING",
};
const card = {
  id: 8,
  date: "2026-12-02",
  amount: -300,
  paid_to: "BARCLAYCARD",
  accountName: "Everyday account",
  segment: "Credit card payment",
  type: "SPENDING",
};

function jsonResponse(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
    text: () => Promise.resolve(typeof body === "string" ? body : ""),
  });
}

function setupFetchMock(
  patch = () =>
    jsonResponse(200, { transaction: {}, updatedTransactionCount: 0 })
) {
  const patches = [];
  global.fetch = jest.fn((url, options = {}) => {
    if (options.method === "PATCH") {
      patches.push({ url, body: JSON.parse(options.body) });
      return patch();
    }
    return jsonResponse(200, [
      {
        id: 1,
        name: "Personal care",
        group: { id: 4, name: "Lifestyle", position: 3 },
      },
      {
        id: 2,
        name: "Supermarket",
        group: { id: 3, name: "Essentials", position: 2 },
      },
      {
        id: 3,
        name: "Old hobby",
        archived: true,
        group: { id: 4, name: "Lifestyle", position: 3 },
      },
    ]);
  });
  return patches;
}

async function renderPanel(props) {
  const onChanged = jest.fn();
  await act(async () => {
    render(
      <CategorisePanel
        uncategorised={[]}
        typeChecks={[]}
        onChanged={onChanged}
        {...props}
      />
    );
  });
  return onChanged;
}

test("lists payments to categorise with their date and account", async () => {
  setupFetchMock();
  await renderPanel({ uncategorised: [boots] });

  expect(
    screen.getByRole("heading", { name: "1 to categorise" })
  ).toBeInTheDocument();
  expect(screen.getByText("Boots")).toBeInTheDocument();
  expect(screen.getByText("£12.40")).toBeInTheDocument();
  expect(screen.getByText("10 Dec, Everyday account")).toBeInTheDocument();
});

test("segments are offered by group, without archived ones", async () => {
  setupFetchMock();
  await renderPanel({ uncategorised: [boots] });

  const select = screen.getByRole("combobox", {
    name: "Segment for Boots on 10/12/2026",
  });
  expect(
    [...select.querySelectorAll("optgroup")].map((group) => group.label)
  ).toEqual(["Essentials", "Lifestyle"]);
  expect(
    screen.queryByRole("option", { name: "Old hobby" })
  ).not.toBeInTheDocument();
});

test("choosing a segment saves it for that payment only and refreshes the month", async () => {
  const patches = setupFetchMock();
  const onChanged = await renderPanel({ uncategorised: [boots] });

  await act(async () => {
    fireEvent.change(
      screen.getByRole("combobox", { name: "Segment for Boots on 10/12/2026" }),
      { target: { value: "Personal care" } }
    );
  });

  expect(patches).toEqual([
    {
      url: "http://localhost:8080/transactions/transaction/7/segment",
      body: { segment: "Personal care", applyToExisting: false, rememberForPayee: true },
    },
  ]);
  expect(onChanged).toHaveBeenCalled();
});

test("a transfer to check can be marked as a transfer", async () => {
  const patches = setupFetchMock();
  const onChanged = await renderPanel({ typeChecks: [card] });

  expect(
    screen.getByRole("heading", { name: "Check these are transfers" })
  ).toBeInTheDocument();
  expect(screen.getByText("Credit card payment")).toBeInTheDocument();
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Mark as transfer" }));
  });

  expect(patches[0]).toEqual({
    url: "http://localhost:8080/transactions/transaction/8/type",
    body: { type: "TRANSFER", applyToExisting: false },
  });
  expect(onChanged).toHaveBeenCalled();
});

test("shows the reason when saving fails and doesn't refresh", async () => {
  setupFetchMock(() => jsonResponse(404, "This transaction does not exist"));
  const onChanged = await renderPanel({ typeChecks: [card] });

  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Mark as transfer" }));
  });

  expect(screen.getByRole("alert")).toHaveTextContent(
    "This transaction does not exist"
  );
  expect(onChanged).not.toHaveBeenCalled();
});

test("on phones the list opens from a summary button", async () => {
  setupFetchMock();
  await renderPanel({ uncategorised: [boots], typeChecks: [card] });

  const toggle = screen.getByRole("button", { name: /2 payments to check/ });
  expect(toggle).toHaveAttribute("aria-expanded", "false");
  expect(document.getElementById("categorise-body")).toHaveClass(
    "d-none",
    "d-md-block"
  );
  fireEvent.click(toggle);
  expect(toggle).toHaveAttribute("aria-expanded", "true");
  expect(document.getElementById("categorise-body")).toHaveClass("d-block");
});

test("says when everything is categorised", async () => {
  setupFetchMock();
  await renderPanel({});

  expect(
    screen.getByText("Every payment this month is categorised.")
  ).toBeInTheDocument();
});

test("long lists show the first five with a button for the rest", async () => {
  setupFetchMock();
  const payments = Array.from({ length: 7 }, (_, index) => ({
    ...boots,
    id: 100 + index,
    paid_to: `Shop ${index + 1}`,
  }));
  await renderPanel({ uncategorised: payments });

  expect(screen.getByText("Shop 5")).toBeInTheDocument();
  expect(screen.queryByText("Shop 6")).not.toBeInTheDocument();
  fireEvent.click(
    screen.getByRole("button", { name: "Show all 7 to categorise" })
  );

  expect(screen.getByText("Shop 7")).toBeInTheDocument();
  expect(
    screen.queryByRole("button", { name: /Show all/ })
  ).not.toBeInTheDocument();
});
