import { act, fireEvent, render, screen, within } from "@testing-library/react";
import BalanceHistory from "./BalanceHistory";

function response(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
    text: () => Promise.resolve(typeof body === "string" ? body : ""),
  });
}

let history;
let requests;

function mockFetch({ postStatus = 201 } = {}) {
  requests = [];
  global.fetch = jest.fn((url, options = {}) => {
    const method = options.method ?? "GET";
    if (method === "GET") return response(200, history);
    requests.push({
      method,
      url: url.replace(/^https?:\/\/[^/]+/, ""),
      body: options.body ? JSON.parse(options.body) : undefined,
    });
    if (method === "POST") {
      if (postStatus !== 201)
        return response(postStatus, "The balance date can't be in the future");
      const body = JSON.parse(options.body);
      history = [
        { id: 9, balance: body.balance, balanceDate: body.balanceDate },
        ...history,
      ];
      return response(201, history[0]);
    }
    history = history.filter((entry) => !url.endsWith(`/${entry.id}`));
    return response(204, "");
  });
}

async function renderHistory(onChanged = jest.fn()) {
  render(<BalanceHistory accountId="4" onChanged={onChanged} />);
  await act(async () => {});
  return onChanged;
}

beforeEach(() => {
  history = [
    { id: 2, balance: 12300, balanceDate: "2026-12-01" },
    { id: 1, balance: 11000, balanceDate: "2026-06-01" },
  ];
});

test("lists balances newest first", async () => {
  mockFetch();
  await renderHistory();

  const rows = within(
    screen.getByRole("region", { name: "Balance history" })
  ).getAllByRole("listitem");
  expect(rows.map((row) => row.textContent)).toEqual([
    "1 December 2026£12,300.00Delete",
    "1 June 2026£11,000.00Delete",
  ]);
});

test("updating the balance adds it to the history and refreshes the account", async () => {
  mockFetch();
  const onChanged = await renderHistory();

  fireEvent.click(screen.getByRole("button", { name: "Update balance" }));
  fireEvent.change(screen.getByLabelText("Balance (£)"), {
    target: { value: "12750.50" },
  });
  fireEvent.change(screen.getByLabelText("On"), {
    target: { value: "2026-12-20" },
  });
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Save balance" }));
  });

  expect(requests).toEqual([
    {
      method: "POST",
      url: "/accounts/account/4/balances",
      body: { balance: 12750.5, balanceDate: "2026-12-20" },
    },
  ]);
  expect(await screen.findByText("20 December 2026")).toBeInTheDocument();
  expect(screen.getAllByRole("listitem")).toHaveLength(3);
  expect(onChanged).toHaveBeenCalled();
  expect(
    screen.queryByRole("button", { name: "Save balance" })
  ).not.toBeInTheDocument();
});

test("a failed update keeps the form with the reason", async () => {
  mockFetch({ postStatus: 400 });
  await renderHistory();

  fireEvent.click(screen.getByRole("button", { name: "Update balance" }));
  fireEvent.change(screen.getByLabelText("Balance (£)"), {
    target: { value: "5" },
  });
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Save balance" }));
  });

  expect(
    screen.getByText("The balance date can't be in the future")
  ).toBeInTheDocument();
  expect(screen.getByLabelText("Balance (£)")).toHaveValue(5);
});

test("a balance is needed before saving", async () => {
  mockFetch();
  await renderHistory();

  fireEvent.click(screen.getByRole("button", { name: "Update balance" }));
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Save balance" }));
  });

  expect(screen.getByText("Enter the balance, or 0.")).toBeInTheDocument();
  expect(requests).toEqual([]);
});

test("a mistaken balance can be deleted", async () => {
  mockFetch();
  const onChanged = await renderHistory();

  await act(async () => {
    fireEvent.click(
      screen.getByRole("button", {
        name: "Delete the balance on 1 December 2026",
      })
    );
  });

  expect(requests).toEqual([
    {
      method: "DELETE",
      url: "/accounts/account/4/balances/2",
      body: undefined,
    },
  ]);
  expect(screen.getAllByRole("listitem")).toHaveLength(1);
  expect(onChanged).toHaveBeenCalled();
});

test("an account with no entered balances says how it stays up to date", async () => {
  history = [];
  mockFetch();
  await renderHistory();

  expect(
    screen.getByText(/No balances entered since the account was added/)
  ).toBeInTheDocument();
});

test("a card or loan asks for the amount owed and saves it as owed", async () => {
  history = [];
  mockFetch();
  render(
    <BalanceHistory accountId="4" accountType="LOAN" onChanged={jest.fn()} />
  );
  await act(async () => {});

  fireEvent.click(screen.getByRole("button", { name: "Update balance" }));
  fireEvent.change(screen.getByLabelText("Amount you owe (£)"), {
    target: { value: "24100" },
  });
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Save balance" }));
  });

  expect(requests[0].body.balance).toBe(-24100);
});
