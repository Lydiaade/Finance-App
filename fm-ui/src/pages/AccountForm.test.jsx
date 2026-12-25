import { act, fireEvent, render, screen, within } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import AccountForm from "./AccountForm";

function response(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
    text: () => Promise.resolve(typeof body === "string" ? body : ""),
  });
}

const existing = {
  id: 1,
  name: "Everyday account",
  bankName: "BARCLAYS",
  accountType: "CURRENT",
  sortCode: "11-22-33",
  accountNumber: "12345678",
  currentBalance: 1000,
  currentBalanceDate: "2026-11-01",
  mainBankAccount: true,
};

let requests;

function mockFetch({ saveStatus = 200, saveMessage = "" } = {}) {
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
    if (path === "/accounts/banks") return response(200, ["Barclays", "Monzo"]);
    if (path === "/accounts/account/1" && method === "GET")
      return response(200, existing);
    if (method === "DELETE") return response(204, "");
    if (saveStatus !== 200) return response(saveStatus, saveMessage);
    if (method === "POST") return response(201, { id: 7 });
    return response(200, existing);
  });
}

async function renderForm(path) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/accounts/new" element={<AccountForm />} />
        <Route path="/accounts/:id/edit" element={<AccountForm />} />
        <Route path="/accounts/:id" element={<p>Account page</p>} />
        <Route path="/accounts" element={<p>Accounts page</p>} />
      </Routes>
    </MemoryRouter>
  );
  await act(async () => {});
}

async function save(name) {
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name }));
  });
}

test("adding a credit card needs no sort code and opens the new account", async () => {
  mockFetch();
  await renderForm("/accounts/new");

  fireEvent.change(screen.getByLabelText("Name"), {
    target: { value: "Travel card" },
  });
  fireEvent.change(screen.getByLabelText("Bank or provider"), {
    target: { value: "My bank" },
  });
  fireEvent.click(screen.getByLabelText("Credit card"));
  fireEvent.change(screen.getByLabelText("Balance today (£)"), {
    target: { value: "-12.50" },
  });
  await save("Add account");

  expect(requests).toEqual([
    {
      method: "POST",
      path: "/accounts/account",
      body: {
        name: "Travel card",
        accountBank: "My bank",
        accountType: "CREDIT_CARD",
        sortCode: "",
        accountNumber: "",
        currentBalance: -12.5,
        balanceDate: expect.stringMatching(/^\d{4}-\d{2}-\d{2}$/),
        currency: "GBP",
        isMainAccount: false,
      },
    },
  ]);
  expect(screen.getByText("Account page")).toBeInTheDocument();
});

test("a name and type are needed before saving", async () => {
  mockFetch();
  await renderForm("/accounts/new");

  await save("Add account");
  expect(screen.getByRole("alert")).toHaveTextContent(
    "Give the account a name."
  );

  fireEvent.change(screen.getByLabelText("Name"), { target: { value: "Pot" } });
  await save("Add account");
  expect(screen.getByRole("alert")).toHaveTextContent(
    "Choose the type of account."
  );
  expect(requests).toEqual([]);
});

test("a failed save keeps everything typed and shows the reason", async () => {
  mockFetch({ saveStatus: 400, saveMessage: "A sort code has 6 digits" });
  await renderForm("/accounts/new");

  fireEvent.change(screen.getByLabelText("Name"), {
    target: { value: "Joint" },
  });
  fireEvent.click(screen.getByLabelText("Current account"));
  fireEvent.click(screen.getByRole("button", { name: /Add a sort code/ }));
  fireEvent.change(screen.getByLabelText("Sort code (optional)"), {
    target: { value: "11-22" },
  });
  await save("Add account");

  expect(screen.getByRole("alert")).toHaveTextContent(
    "A sort code has 6 digits"
  );
  expect(screen.getByLabelText("Name")).toHaveValue("Joint");
  expect(screen.getByLabelText("Current account")).toBeChecked();
  expect(screen.getByLabelText("Sort code (optional)")).toHaveValue("11-22");
  expect(screen.getByRole("button", { name: "Add account" })).toBeEnabled();
});

test("editing fills in the account and renaming saves only the details", async () => {
  mockFetch();
  await renderForm("/accounts/1/edit");

  expect(screen.getByLabelText("Name")).toHaveValue("Everyday account");
  expect(screen.getByLabelText("Sort code (optional)")).toHaveValue("11-22-33");
  expect(screen.getByLabelText("This is my main account")).toBeChecked();
  fireEvent.change(screen.getByLabelText("Name"), {
    target: { value: "Household" },
  });
  await save("Save changes");

  expect(requests).toEqual([
    {
      method: "PATCH",
      path: "/accounts/account/1",
      body: {
        name: "Household",
        bankName: "BARCLAYS",
        accountType: "CURRENT",
        sortCode: "11-22-33",
        accountNumber: "12345678",
        mainAccount: true,
      },
    },
  ]);
  expect(screen.getByText("Account page")).toBeInTheDocument();
});

test("changing the balance when editing saves it too", async () => {
  mockFetch();
  await renderForm("/accounts/1/edit");

  fireEvent.change(screen.getByLabelText("Balance (£)"), {
    target: { value: "1500.25" },
  });
  fireEvent.change(screen.getByLabelText("Date"), {
    target: { value: "2026-12-01" },
  });
  await save("Save changes");

  expect(requests[1]).toEqual({
    method: "PATCH",
    path: "/accounts/account/1/balance",
    body: { currentBalance: 1500.25, currentBalanceDate: "2026-12-01" },
  });
});

test("deleting an account asks first", async () => {
  mockFetch();
  await renderForm("/accounts/1/edit");

  fireEvent.click(screen.getByRole("button", { name: "Delete account" }));
  const dialog = screen.getByRole("dialog");
  expect(
    within(dialog).getByText(/transactions and past imports are deleted too/)
  ).toBeInTheDocument();
  await act(async () => {
    fireEvent.click(
      within(dialog).getByRole("button", { name: "Delete account" })
    );
  });

  expect(requests).toEqual([
    { method: "DELETE", path: "/accounts/account/1", body: undefined },
  ]);
  expect(screen.getByText("Accounts page")).toBeInTheDocument();
});
