import {
  act,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import Transactions from "./Transactions";
import { thisMonthIso } from "../helpers/budgets";

const accounts = [
  { id: 1, name: "Everyday account" },
  { id: 2, name: "Credit card" },
];

const segments = [
  { id: 10, name: "Supermarket", group: { name: "Essentials", position: 1 } },
  { id: 11, name: "Personal care", group: { name: "Lifestyle", position: 2 } },
  {
    id: 12,
    name: "Old",
    archived: true,
    group: { name: "Other", position: 3 },
  },
];

function row(id, paidTo, segment, extra = {}) {
  return {
    id,
    date: "2026-12-20",
    amount: -42.18,
    category: "Debit",
    paid_to: paidTo,
    memo: "",
    segment,
    type: "SPENDING",
    accountName: "Everyday account",
    ...extra,
  };
}

function page(content, totalElements = content.length) {
  return { content, totalElements };
}

function response(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
    text: () => Promise.resolve(typeof body === "string" ? body : ""),
  });
}

let searches;
let patches;

let moveRequests;

function mockFetch({
  list,
  cards,
  failSearch = false,
  suggestions = () => [],
  linkedMoves = 0,
  updatedTransactionCount = 0,
}) {
  searches = [];
  patches = [];
  moveRequests = [];
  global.fetch = jest.fn((url, options = {}) => {
    if (url.endsWith("/transactions/moves/suggestions")) {
      return response(200, suggestions());
    }
    if (url.endsWith("/transactions/moves/link-clear")) {
      return response(200, { linked: linkedMoves });
    }
    if (url.includes("/move") && options.method) {
      moveRequests.push({
        method: options.method,
        path: url.replace(/^https?:\/\/[^/]+/, ""),
        body: JSON.parse(options.body),
      });
      return response(url.endsWith("dismiss") ? 204 : 200, {});
    }
    if (url.endsWith("/accounts")) return response(200, accounts);
    if (url.endsWith("/segments")) return response(200, segments);
    if (url.includes("/transactions/search?")) {
      const params = Object.fromEntries(new URL(url).searchParams);
      searches.push(params);
      if (failSearch) return response(500, "");
      return response(
        200,
        params.uncategorised === "true" ? cards(params) : list(params)
      );
    }
    if (url.endsWith("/segment") && options.method === "PATCH") {
      patches.push(JSON.parse(options.body));
      return response(200, { transaction: {}, updatedTransactionCount });
    }
    throw new Error(`Unexpected request ${url}`);
  });
}

async function renderPage(path = "/transactions") {
  render(
    <MemoryRouter initialEntries={[path]}>
      <Transactions />
    </MemoryRouter>
  );
  await screen.findByRole("option", { name: "Credit card" });
  await screen.findAllByRole("option", { name: "Supermarket" });
}

// Lets any reload still in flight (after a save or filter change) finish inside act.
async function settleReload() {
  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 0));
  });
}

afterEach(settleReload);

const listRegion = () => screen.getByRole("region", { name: "Transactions" });

test("opens on every month with payments to categorise above the list", async () => {
  mockFetch({
    list: () => page([row(1, "ASDA", "Supermarket")]),
    cards: () => page([row(2, "Boots", "Undefined", { amount: -12.4 })]),
  });

  await renderPage();

  expect(await screen.findByText("1 to categorise")).toBeInTheDocument();
  expect(within(listRegion()).getByText("ASDA")).toBeInTheDocument();
  expect(within(listRegion()).queryByText("Boots")).not.toBeInTheDocument();
  expect(within(listRegion()).getByText("1 of 1")).toBeInTheDocument();
  expect(within(listRegion()).getByText("-£42.18")).toBeInTheDocument();
  expect(screen.getByLabelText("Month")).toHaveValue("");
  expect(searches).toContainEqual({
    page: "0",
    size: "25",
    uncategorised: "false",
  });
  expect(screen.queryByRole("option", { name: "Old" })).not.toBeInTheDocument();
});

test("every filter is sent to the search, and search text waits for typing to stop", async () => {
  mockFetch({ list: () => page([]), cards: () => page([]) });
  await renderPage();
  await screen.findByText("No transactions match these filters.");

  fireEvent.change(screen.getByLabelText("Month"), {
    target: { value: thisMonthIso() },
  });
  fireEvent.change(screen.getByLabelText("Account"), {
    target: { value: "2" },
  });
  fireEvent.change(screen.getByLabelText("Segment"), {
    target: { value: "Supermarket" },
  });
  fireEvent.change(screen.getByLabelText("Search"), {
    target: { value: " asda " },
  });

  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 400));
  });

  expect(searches[searches.length - 1]).toEqual({
    page: "0",
    size: "25",
    search: "asda",
    month: thisMonthIso(),
    accountId: "2",
    segment: "Supermarket",
  });
  expect(searches.filter((params) => params.search === " asda ")).toEqual([]);
});

test("choosing Uncategorised shows only the payments to categorise", async () => {
  mockFetch({
    list: () => page([row(1, "ASDA", "Supermarket")]),
    cards: () => page([row(2, "Boots", "Undefined")]),
  });
  await renderPage();
  await screen.findByText("1 to categorise");

  searches.length = 0;
  fireEvent.change(screen.getByLabelText("Segment"), {
    target: { value: "Undefined" },
  });

  await waitFor(() => expect(searches).toHaveLength(1));
  expect(searches[0].uncategorised).toBe("true");
  expect(
    screen.queryByRole("region", { name: "Transactions" })
  ).not.toBeInTheDocument();
  expect(await screen.findByText("1 to categorise")).toBeInTheDocument();
});

test("a card saves its segment without a payee rule when Always use this is unticked", async () => {
  let categorised = false;
  mockFetch({
    list: () => page([]),
    cards: () => page(categorised ? [] : [row(2, "Boots", "Undefined")]),
  });
  await renderPage();
  await screen.findByText("1 to categorise");
  await screen.findAllByRole("option", { name: "Personal care" });

  fireEvent.click(screen.getByLabelText("Always use this for Boots"));
  categorised = true;
  await act(async () => {
    fireEvent.change(screen.getByLabelText("Segment for Boots on 20/12/2026"), {
      target: { value: "Personal care" },
    });
  });

  expect(patches).toEqual([
    {
      segment: "Personal care",
      applyToExisting: false,
      rememberForPayee: false,
    },
  ]);
  await waitFor(() =>
    expect(screen.queryByText("1 to categorise")).not.toBeInTheDocument()
  );
});

test("changing a row's segment remembers it for the payee", async () => {
  mockFetch({
    list: () => page([row(1, "ASDA", "Supermarket")]),
    cards: () => page([]),
  });
  await renderPage();
  await within(
    await screen.findByRole("region", { name: "Transactions" })
  ).findAllByRole("option", { name: "Personal care" });

  await act(async () => {
    fireEvent.change(screen.getByLabelText("Segment for ASDA on 20/12/2026"), {
      target: { value: "Personal care" },
    });
  });

  expect(patches).toEqual([
    {
      segment: "Personal care",
      applyToExisting: false,
      rememberForPayee: true,
    },
  ]);
});

test("Show more adds the next page to the list", async () => {
  mockFetch({
    list: (params) =>
      params.page === "0"
        ? page([row(1, "ASDA", "Supermarket")], 2)
        : page([row(3, "Tesco", "Supermarket")], 2),
    cards: () => page([]),
  });
  await renderPage();
  await screen.findByText("1 of 2");

  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Show more" }));
  });

  expect(await screen.findByText("Tesco")).toBeInTheDocument();
  expect(screen.getByText("ASDA")).toBeInTheDocument();
  expect(screen.getByText("2 of 2")).toBeInTheDocument();
  expect(
    screen.queryByRole("button", { name: "Show more" })
  ).not.toBeInTheDocument();
});

test("shows an error with a retry when transactions can't load", async () => {
  mockFetch({ list: () => page([]), cards: () => page([]), failSearch: true });
  await renderPage();

  expect(
    await screen.findByText("Couldn't load transactions. Please try again.")
  ).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Retry" })).toBeInTheDocument();
});

test("links to adding one and importing a file", async () => {
  mockFetch({ list: () => page([]), cards: () => page([]) });
  await renderPage();
  await screen.findByText("No transactions match these filters.");

  expect(screen.getByRole("link", { name: "Add one" })).toHaveAttribute(
    "href",
    "/addTransaction"
  );
  expect(screen.getByRole("link", { name: "Import file" })).toHaveAttribute(
    "href",
    "/import"
  );
});

test("money in has a plus, and dates from another year show the year", async () => {
  mockFetch({
    list: () =>
      page([row(1, "Salary", "Salary", { amount: 2500, date: "2025-01-27" })]),
    cards: () => page([]),
  });
  await renderPage();

  expect(await screen.findByText("+£2,500.00")).toBeInTheDocument();
  expect(screen.getByText("27 Jan 2025")).toBeInTheDocument();
});

test("the count to categorise is the full total, not just the cards loaded", async () => {
  mockFetch({
    list: () => page([]),
    cards: () => page([row(2, "Boots", "Undefined")], 140),
  });
  await renderPage();

  expect(await screen.findByText("140 to categorise")).toBeInTheDocument();
});

test("a link from an account opens on that account", async () => {
  mockFetch({ list: () => page([]), cards: () => page([]) });
  await renderPage("/transactions?accountId=2");

  expect(screen.getByLabelText("Account")).toHaveValue("2");
  expect(searches.every((params) => params.accountId === "2")).toBe(true);
});

test("saving a segment after Show more keeps both pages showing", async () => {
  mockFetch({
    list: (params) =>
      params.size === "50"
        ? page(
            [row(1, "ASDA", "Supermarket"), row(3, "Tesco", "Supermarket")],
            2
          )
        : params.page === "0"
        ? page([row(1, "ASDA", "Supermarket")], 2)
        : page([row(3, "Tesco", "Supermarket")], 2),
    cards: () => page([]),
  });
  await renderPage();
  await screen.findByText("1 of 2");
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Show more" }));
  });
  await screen.findByText("2 of 2");

  await act(async () => {
    fireEvent.change(screen.getByLabelText("Segment for Tesco on 20/12/2026"), {
      target: { value: "Personal care" },
    });
  });

  await waitFor(() =>
    expect(
      searches.filter((params) => params.uncategorised !== "true").pop()
    ).toMatchObject({ page: "0", size: "50" })
  );
  expect(await screen.findByText("2 of 2")).toBeInTheDocument();
  expect(screen.getByText("Tesco")).toBeInTheDocument();
});

const suggestion = {
  out: row(21, "BARCLAYCARD", "Undefined", {
    amount: -278.45,
    date: "2026-12-02",
  }),
  in: row(22, "PAYMENT RECEIVED", "Undefined", {
    amount: 278.45,
    date: "2026-12-03",
    accountName: "Credit card",
  }),
};

test("moves that look alike are suggested, and can be linked or said to be different", async () => {
  let answered = false;
  mockFetch({
    list: () => page([]),
    cards: () => page([]),
    suggestions: () => (answered ? [] : [suggestion]),
  });
  await renderPage();

  const card = await screen.findByRole("region", {
    name: "1 looks like a move between your accounts",
  });
  expect(
    within(card).getByText("Everyday account → Credit card")
  ).toBeInTheDocument();
  expect(
    within(card).getByText(
      "£278.45 out on 2 December, and £278.45 in on 3 December"
    )
  ).toBeInTheDocument();

  answered = true;
  await act(async () => {
    fireEvent.click(within(card).getByRole("button", { name: "Link them" }));
  });
  expect(moveRequests).toEqual([
    {
      method: "POST",
      path: "/transactions/moves/link",
      body: { outTransactionId: 21, inTransactionId: 22 },
    },
  ]);
  await waitFor(() =>
    expect(
      screen.queryByRole("region", { name: /looks like a move/ })
    ).not.toBeInTheDocument()
  );
});

test("Not the same dismisses the suggestion", async () => {
  mockFetch({
    list: () => page([]),
    cards: () => page([]),
    suggestions: () => [suggestion],
  });
  await renderPage();

  await act(async () => {
    fireEvent.click(
      await screen.findByRole("button", { name: "Not the same" })
    );
  });

  expect(moveRequests[0].path).toBe("/transactions/moves/dismiss");
});

test("a payment can be marked as moved to another account, and a move shows where it went", async () => {
  mockFetch({
    list: () =>
      page([
        row(1, "RAINY DAY", "Undefined", {
          type: "TRANSFER",
          transferAccountId: 2,
          transferAccountName: "Credit card",
        }),
        row(3, "VANGUARD", "Supermarket"),
      ]),
    cards: () => page([]),
  });
  await renderPage();

  expect(
    screen.getByLabelText("Segment for RAINY DAY on 20/12/2026")
  ).toHaveValue("move:2");
  expect(
    screen.getByRole("option", { name: "Moved to Credit card", selected: true })
  ).toBeInTheDocument();

  await act(async () => {
    fireEvent.change(
      screen.getByLabelText("Segment for VANGUARD on 20/12/2026"),
      {
        target: { value: "move:2" },
      }
    );
  });

  expect(moveRequests).toEqual([
    {
      method: "PUT",
      path: "/transactions/transaction/3/move",
      body: { accountId: 2, rememberForPayee: true },
    },
  ]);
});

test("Match moves links the clear matches and says how many", async () => {
  mockFetch({ list: () => page([]), cards: () => page([]), linkedMoves: 37 });
  await renderPage();

  fireEvent.click(screen.getByRole("button", { name: "Match moves" }));

  expect(await screen.findByRole("status")).toHaveTextContent(
    "Linked 37 moves between your accounts."
  );
});

test("says how many other payments to the payee got the same segment", async () => {
  mockFetch({
    list: () => page([]),
    cards: () => page([row(1, "TESCO", "Undefined")]),
    updatedTransactionCount: 14,
  });
  await renderPage();

  fireEvent.change(await screen.findByLabelText(/^Segment for TESCO/), {
    target: { value: "Supermarket" },
  });

  expect(
    await screen.findByText(
      "Supermarket also used for 14 other uncategorised payments to TESCO."
    )
  ).toBeInTheDocument();
});
