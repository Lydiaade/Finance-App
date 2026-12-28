import { act, fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import IsaAllowance from "./IsaAllowance";

function response(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
    text: () => Promise.resolve(typeof body === "string" ? body : ""),
  });
}

function year(extra = {}) {
  return {
    startYear: 2026,
    label: "2026/27",
    startDate: "2026-04-06",
    endDate: "2027-04-05",
    allowance: 20000,
    suggestedAllowance: null,
    paidIn: 3000,
    left: 17000,
    countingSegments: ["ISA"],
    isaAccounts: [],
    paidInWithoutAccount: 0,
    lifetimeLimit: null,
    suggestedLifetimeLimit: 4000,
    lifetimePaidIn: 0,
    lifetimeLeft: null,
    ...extra,
  };
}

let saved;

function mockFetch(loaded, saveStatus = 200) {
  saved = [];
  global.fetch = jest.fn((url, options = {}) => {
    if (options.method === "PUT") {
      saved.push({
        url: url.replace(/^https?:\/\/[^/]+/, ""),
        body: JSON.parse(options.body),
      });
      if (saveStatus !== 200)
        return response(saveStatus, "The allowance must be £0 or more");
      const amount = JSON.parse(options.body).amount;
      return response(200, year({ allowance: amount, left: amount - 3000 }));
    }
    return response(200, loaded);
  });
}

async function renderCard() {
  render(
    <MemoryRouter>
      <IsaAllowance />
    </MemoryRouter>
  );
  await act(async () => {});
}

test("shows what's left, how much is paid in and the tax year", async () => {
  mockFetch(year());
  await renderCard();

  expect(screen.getByText("£17,000.00 left")).toBeInTheDocument();
  expect(
    screen.getByText(
      /£3,000.00 paid in of £20,000.00 this tax year \(2026\/27\)/
    )
  ).toBeInTheDocument();
  expect(
    screen.getByLabelText("15% of the ISA allowance used")
  ).toBeInTheDocument();
});

test("going over the allowance says by how much", async () => {
  mockFetch(year({ paidIn: 21000, left: -1000 }));
  await renderCard();

  expect(screen.getByText("£1,000.00 over")).toBeInTheDocument();
});

test("a new tax year asks for its allowance, starting from last year's", async () => {
  mockFetch(year({ allowance: null, left: null, suggestedAllowance: 20000 }));
  await renderCard();

  expect(screen.getByLabelText("Allowance for 2026/27 (£)")).toHaveValue(20000);
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
  });

  expect(saved).toEqual([
    { url: "/isa/allowance/2026", body: { amount: 20000 } },
  ]);
  expect(screen.getByText("£17,000.00 left")).toBeInTheDocument();
});

test("the allowance can be changed, and a failed save shows why", async () => {
  mockFetch(year(), 400);
  await renderCard();

  fireEvent.click(screen.getByRole("button", { name: "Change" }));
  fireEvent.change(screen.getByLabelText("Allowance for 2026/27 (£)"), {
    target: { value: "15000" },
  });
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
  });

  expect(saved[0].body).toEqual({ amount: 15000 });
  expect(
    screen.getByText("The allowance must be £0 or more")
  ).toBeInTheDocument();
  expect(screen.getByLabelText("Allowance for 2026/27 (£)")).toHaveValue(15000);
});

test("says how to start counting when no segment counts yet", async () => {
  mockFetch(year({ paidIn: 0, left: 20000, countingSegments: [] }));
  await renderCard();

  expect(
    screen.getByText(/No segments count towards it yet/)
  ).toBeInTheDocument();
  expect(screen.getByRole("link", { name: "Settings" })).toHaveAttribute(
    "href",
    "/segments"
  );
});

test("lists what went into each ISA, and money counted only by segment", async () => {
  mockFetch(
    year({
      isaAccounts: [
        { accountId: 3, name: "Rainy day", isaKind: "CASH", paidIn: 2500 },
        { accountId: 4, name: "Vanguard", isaKind: "NOT_SET", paidIn: 0 },
      ],
      paidInWithoutAccount: 500,
    })
  );
  await renderCard();

  const list = screen.getByRole("list");
  expect(list).toHaveTextContent("Rainy day · Cash ISA£2,500.00");
  expect(list).toHaveTextContent("Vanguard · ISA£0.00");
  expect(list).toHaveTextContent("Counted by segment, ISA not known£500.00");
  expect(screen.queryByText(/Lifetime ISA:/)).not.toBeInTheDocument();
});

test("with a Lifetime ISA, its limit is shown and saved with the allowance", async () => {
  mockFetch(
    year({
      isaAccounts: [
        { accountId: 5, name: "Moneybox", isaKind: "LIFETIME", paidIn: 1000 },
      ],
      lifetimePaidIn: 1000,
    })
  );
  await renderCard();

  expect(
    screen.getByText(/Lifetime ISA: £1,000.00 paid in/)
  ).toBeInTheDocument();
  fireEvent.click(screen.getByRole("button", { name: "Enter its limit" }));
  expect(
    screen.getByLabelText("Lifetime ISA limit for 2026/27 (£)")
  ).toHaveValue(4000);
  fireEvent.change(
    screen.getByLabelText("Lifetime ISA limit for 2026/27 (£)"),
    {
      target: { value: "4500" },
    }
  );
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Save" }));
  });

  expect(saved[0].body).toEqual({ amount: 20000, lifetimeLimit: 4500 });
});
