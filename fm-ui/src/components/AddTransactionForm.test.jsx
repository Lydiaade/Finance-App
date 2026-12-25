import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import AddTransactionForm from "./AddTransactionForm";

const mockNavigate = jest.fn();
jest.mock("react-router-dom", () => ({
  ...jest.requireActual("react-router-dom"),
  useNavigate: () => mockNavigate,
}));

const accounts = [
  { id: 1, name: "Current Account" },
  { id: 2, name: "Savings Account" },
];

const segments = [
  { id: 10, name: "Groceries" },
  { id: 11, name: "Bills" },
];

function textFor(body) {
  if (typeof body === "string") return body;
  if (body && typeof body === "object" && Object.keys(body).length > 0) {
    return JSON.stringify(body);
  }
  return "";
}

function jsonResponse(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
    text: () => Promise.resolve(textFor(body)),
  });
}

// Routes fetch calls by URL/method so tests don't depend on call order.
function setupFetchMock({ onSubmit, onCreateSegment } = {}) {
  global.fetch = jest.fn((url, options) => {
    if (url.endsWith("/segments") && !options) {
      return jsonResponse(200, segments);
    }
    if (url.endsWith("/segments/segment") && options?.method === "POST") {
      return onCreateSegment ? onCreateSegment(options) : jsonResponse(201, {});
    }
    if (
      url.endsWith("/transactions/transaction") &&
      options?.method === "POST"
    ) {
      return onSubmit ? onSubmit(options) : jsonResponse(201, {});
    }
    return jsonResponse(200, []);
  });
}

async function fillValidForm({ direction = "in", amount = "25.50" } = {}) {
  await userEvent.type(screen.getByLabelText("Amount"), amount);
  await userEvent.click(
    screen.getByLabelText(direction === "in" ? "Money in" : "Money out")
  );
  await userEvent.selectOptions(screen.getByLabelText("Account"), "1");
  await userEvent.type(screen.getByLabelText("Paid to"), "Tesco");
  await userEvent.type(screen.getByLabelText("Date"), "2020-01-15");
}

beforeEach(() => {
  mockNavigate.mockClear();
});

test("populates account dropdown from props and segment dropdown from GET /segments with a no-segment option", async () => {
  setupFetchMock();
  render(<AddTransactionForm accounts={accounts} />);

  expect(
    screen.getByRole("option", { name: "Current Account" })
  ).toBeInTheDocument();
  expect(
    screen.getByRole("option", { name: "Savings Account" })
  ).toBeInTheDocument();

  await waitFor(() =>
    expect(
      screen.getByRole("option", { name: "Groceries" })
    ).toBeInTheDocument()
  );
  expect(screen.getByRole("option", { name: "Bills" })).toBeInTheDocument();
  expect(
    screen.getByRole("option", { name: "No segment" })
  ).toBeInTheDocument();
});

test("a failed GET /segments surfaces a visible warning, distinct from a genuine empty-segments state", async () => {
  global.fetch = jest.fn((url, options) => {
    if (url.endsWith("/segments") && !options) {
      return Promise.reject(new Error("network down"));
    }
    return jsonResponse(200, []);
  });
  render(<AddTransactionForm accounts={accounts} />);

  await waitFor(() =>
    expect(screen.getByText(/Couldn't load segments/)).toBeInTheDocument()
  );
  // The dropdown itself is still usable - "No segment" and "+ Add new
  // segment" are still present even though no real segments loaded.
  expect(
    screen.getByRole("option", { name: "No segment" })
  ).toBeInTheDocument();
  expect(
    screen.getByRole("option", { name: "+ Add new segment" })
  ).toBeInTheDocument();
});

test("submitting with each required field missing shows inline validation only for that field, no error view", async () => {
  setupFetchMock();
  render(<AddTransactionForm accounts={accounts} />);
  await waitFor(() => screen.getByRole("option", { name: "Groceries" }));

  await userEvent.click(
    screen.getByRole("button", { name: "Add transaction" })
  );

  expect(screen.getByText("Enter an amount.")).toBeInTheDocument();
  expect(screen.getByText("Choose what happened.")).toBeInTheDocument();
  expect(screen.getByText("Select an account.")).toBeInTheDocument();
  expect(
    screen.getByText("Enter who was paid or who paid you.")
  ).toBeInTheDocument();
  expect(screen.getByText("Enter a date.")).toBeInTheDocument();

  // Must not have swapped to the dedicated error view.
  expect(
    screen.queryByText("Couldn't save transaction")
  ).not.toBeInTheDocument();
  expect(global.fetch).not.toHaveBeenCalledWith(
    expect.stringContaining("/transactions/transaction"),
    expect.anything()
  );

  // Fixing one field clears only that field's error.
  await userEvent.type(screen.getByLabelText("Amount"), "10");
  expect(screen.queryByText("Enter an amount.")).not.toBeInTheDocument();
  expect(screen.getByText("Select an account.")).toBeInTheDocument();
});

test("zero or negative amount is blocked with inline validation before submit", async () => {
  setupFetchMock();
  render(<AddTransactionForm accounts={accounts} />);
  await waitFor(() => screen.getByRole("option", { name: "Groceries" }));

  await userEvent.type(screen.getByLabelText("Amount"), "0");
  await userEvent.click(
    screen.getByRole("button", { name: "Add transaction" })
  );
  expect(
    screen.getByText("Enter an amount greater than 0.")
  ).toBeInTheDocument();

  await userEvent.clear(screen.getByLabelText("Amount"));
  await userEvent.type(screen.getByLabelText("Amount"), "-5");
  await userEvent.click(
    screen.getByRole("button", { name: "Add transaction" })
  );
  expect(
    screen.getByText("Enter an amount greater than 0.")
  ).toBeInTheDocument();

  expect(global.fetch).not.toHaveBeenCalledWith(
    expect.stringContaining("/transactions/transaction"),
    expect.anything()
  );
});

test("future date is blocked with inline validation before submit", async () => {
  setupFetchMock();
  render(<AddTransactionForm accounts={accounts} />);
  await waitFor(() => screen.getByRole("option", { name: "Groceries" }));

  const futureYear = new Date().getFullYear() + 1;
  await userEvent.type(screen.getByLabelText("Date"), `${futureYear}-01-01`);
  await userEvent.click(
    screen.getByRole("button", { name: "Add transaction" })
  );

  expect(screen.getByText("Date cannot be in the future.")).toBeInTheDocument();
  expect(global.fetch).not.toHaveBeenCalledWith(
    expect.stringContaining("/transactions/transaction"),
    expect.anything()
  );
});

test("selecting money out sends a negative amount; money in sends a positive amount", async () => {
  let lastBody = null;
  setupFetchMock({
    onSubmit: (options) => {
      lastBody = JSON.parse(options.body);
      return jsonResponse(201, {
        id: 1,
        date: "2020-01-15",
        account: { id: 1, name: "Current Account" },
        amount: lastBody.amount,
        segment: null,
        paid_to: "Tesco",
        memo: null,
      });
    },
  });
  render(<AddTransactionForm accounts={accounts} />);
  await waitFor(() => screen.getByRole("option", { name: "Groceries" }));

  await fillValidForm({ direction: "out", amount: "25.50" });
  await userEvent.click(
    screen.getByRole("button", { name: "Add transaction" })
  );

  await waitFor(() => expect(lastBody).not.toBeNull());
  expect(lastBody.amount).toBe(-25.5);
});

test("successful submit shows the success view with correct details and both actions wired", async () => {
  let lastBody = null;
  setupFetchMock({
    onSubmit: (options) => {
      lastBody = JSON.parse(options.body);
      return jsonResponse(201, {
        id: 42,
        date: "2020-01-15",
        account: { id: 1, name: "Current Account" },
        amount: 25.5,
        segment: "Groceries",
        paid_to: "Tesco",
        memo: "Weekly shop",
      });
    },
  });
  render(<AddTransactionForm accounts={accounts} />);
  await waitFor(() => screen.getByRole("option", { name: "Groceries" }));

  await fillValidForm({ direction: "in", amount: "25.50" });
  await userEvent.selectOptions(screen.getByLabelText("Segment"), "Groceries");
  await userEvent.type(screen.getByLabelText("Memo"), "Weekly shop");
  await userEvent.click(
    screen.getByRole("button", { name: "Add transaction" })
  );

  await waitFor(() =>
    expect(screen.getByText("Transaction added")).toBeInTheDocument()
  );
  expect(lastBody).not.toBeNull();
  expect(lastBody.amount).toBe(25.5);
  expect(screen.getByText(/Amount: \+£25.50/)).toBeInTheDocument();
  expect(screen.getByText(/Account: Current Account/)).toBeInTheDocument();
  expect(screen.getByText(/Paid to: Tesco/)).toBeInTheDocument();
  expect(screen.getByText(/Segment: Groceries/)).toBeInTheDocument();
  expect(screen.getByText(/Date: 15\/01\/2020/)).toBeInTheDocument();
  expect(screen.getByText(/Memo: Weekly shop/)).toBeInTheDocument();

  // "Return to dashboard" navigates home.
  await userEvent.click(
    screen.getByRole("button", { name: "Return to dashboard" })
  );
  expect(mockNavigate).toHaveBeenCalledWith("/");
});

test("'Add another transaction' resets to a blank form on the same page", async () => {
  setupFetchMock({
    onSubmit: () =>
      jsonResponse(201, {
        id: 1,
        date: "2020-01-15",
        account: { id: 1, name: "Current Account" },
        amount: 25.5,
        segment: null,
        paid_to: "Tesco",
        memo: null,
      }),
  });
  render(<AddTransactionForm accounts={accounts} />);
  await waitFor(() => screen.getByRole("option", { name: "Groceries" }));

  await fillValidForm();
  await userEvent.click(
    screen.getByRole("button", { name: "Add transaction" })
  );
  await waitFor(() =>
    expect(screen.getByText("Transaction added")).toBeInTheDocument()
  );

  await userEvent.click(
    screen.getByRole("button", { name: "Add another transaction" })
  );

  expect(screen.getByLabelText("Amount")).toHaveValue(null);
  expect(screen.getByLabelText("Paid to")).toHaveValue("");
  expect(screen.queryByText("Transaction added")).not.toBeInTheDocument();
});

test("backend 400 shows the dedicated error view, distinct from inline field validation", async () => {
  setupFetchMock({ onSubmit: () => jsonResponse(400, {}) });
  render(<AddTransactionForm accounts={accounts} />);
  await waitFor(() => screen.getByRole("option", { name: "Groceries" }));

  await fillValidForm();
  await userEvent.click(
    screen.getByRole("button", { name: "Add transaction" })
  );

  await waitFor(() =>
    expect(screen.getByText("Couldn't save transaction")).toBeInTheDocument()
  );
  expect(
    screen.getByRole("button", { name: "Back to form" })
  ).toBeInTheDocument();
});

test("backend 400 with a specific reason surfaces that reason instead of the generic message", async () => {
  setupFetchMock({
    onSubmit: () =>
      Promise.resolve({
        status: 400,
        ok: false,
        json: () => Promise.resolve({}),
        text: () => Promise.resolve("Amount cannot be zero"),
      }),
  });
  render(<AddTransactionForm accounts={accounts} />);
  await waitFor(() => screen.getByRole("option", { name: "Groceries" }));

  await fillValidForm();
  await userEvent.click(
    screen.getByRole("button", { name: "Add transaction" })
  );

  await waitFor(() =>
    expect(screen.getByText("Couldn't save transaction")).toBeInTheDocument()
  );
  expect(screen.getByText("Amount cannot be zero")).toBeInTheDocument();
});

test("network failure on submit shows the dedicated error view", async () => {
  setupFetchMock({ onSubmit: () => Promise.reject(new Error("network down")) });
  render(<AddTransactionForm accounts={accounts} />);
  await waitFor(() => screen.getByRole("option", { name: "Groceries" }));

  await fillValidForm();
  await userEvent.click(
    screen.getByRole("button", { name: "Add transaction" })
  );

  await waitFor(() =>
    expect(screen.getByText("Couldn't save transaction")).toBeInTheDocument()
  );
});

test("duplicate transaction (same amount/payee/date submitted twice) succeeds both times", async () => {
  setupFetchMock({
    onSubmit: () =>
      jsonResponse(201, {
        id: 1,
        date: "2020-01-15",
        account: { id: 1, name: "Current Account" },
        amount: 25.5,
        segment: null,
        paid_to: "Tesco",
        memo: null,
      }),
  });
  render(<AddTransactionForm accounts={accounts} />);
  await waitFor(() => screen.getByRole("option", { name: "Groceries" }));

  await fillValidForm();
  await userEvent.click(
    screen.getByRole("button", { name: "Add transaction" })
  );
  await waitFor(() =>
    expect(screen.getByText("Transaction added")).toBeInTheDocument()
  );

  await userEvent.click(
    screen.getByRole("button", { name: "Add another transaction" })
  );
  await fillValidForm();
  await userEvent.click(
    screen.getByRole("button", { name: "Add transaction" })
  );

  await waitFor(() =>
    expect(screen.getByText("Transaction added")).toBeInTheDocument()
  );

  const submitCalls = global.fetch.mock.calls.filter(
    ([url, options]) =>
      url.endsWith("/transactions/transaction") && options?.method === "POST"
  );
  expect(submitCalls).toHaveLength(2);
});

// FM-19: AC-20/AC-21 - "+ Add new segment" option on the existing segment
// dropdown, without breaking the FM-23 happy path covered above.
//
// Segment creation/dedup (AC-11/AC-12) happens server-side inside
// addManualTransaction (SegmentService.getOrCreateSegment) - the form
// submits the typed name as-is and never calls POST /segments/segment
// itself, trusting the response's segment field as the canonical value.
test("'+ Add new segment' submits the typed name directly, without a separate segment-creation call", async () => {
  let createCalled = false;
  let submitBody = null;
  setupFetchMock({
    onCreateSegment: () => {
      createCalled = true;
      return jsonResponse(201, {});
    },
    onSubmit: (options) => {
      submitBody = JSON.parse(options.body);
      return jsonResponse(201, {
        id: 99,
        date: "2020-01-15",
        account: { id: 1, name: "Current Account" },
        amount: 25.5,
        segment: "Entertainment",
        paid_to: "Tesco",
        memo: null,
      });
    },
  });
  render(<AddTransactionForm accounts={accounts} />);
  await waitFor(() => screen.getByRole("option", { name: "Groceries" }));

  await fillValidForm();
  await userEvent.selectOptions(
    screen.getByLabelText("Segment"),
    "+ Add new segment"
  );
  await userEvent.type(
    screen.getByLabelText("New segment name"),
    "Entertainment"
  );
  await userEvent.click(
    screen.getByRole("button", { name: "Add transaction" })
  );

  await waitFor(() =>
    expect(screen.getByText("Transaction added")).toBeInTheDocument()
  );
  expect(createCalled).toBe(false);
  expect(submitBody.segment).toBe("Entertainment");
  expect(screen.getByText(/Segment: Entertainment/)).toBeInTheDocument();
});

test("submitting an existing segment name in a different case trusts the backend's canonical response instead of the raw typed value", async () => {
  let createCalled = false;
  let submitBody = null;
  setupFetchMock({
    onCreateSegment: () => {
      createCalled = true;
      return jsonResponse(201, {});
    },
    onSubmit: (options) => {
      submitBody = JSON.parse(options.body);
      // Simulates SegmentService.getOrCreateSegment reusing the existing
      // "Groceries" row's stored casing rather than the raw "groceries" sent.
      return jsonResponse(201, {
        id: 99,
        date: "2020-01-15",
        account: { id: 1, name: "Current Account" },
        amount: 25.5,
        segment: "Groceries",
        paid_to: "Tesco",
        memo: null,
      });
    },
  });
  render(<AddTransactionForm accounts={accounts} />);
  await waitFor(() => screen.getByRole("option", { name: "Groceries" }));

  await fillValidForm();
  await userEvent.selectOptions(
    screen.getByLabelText("Segment"),
    "+ Add new segment"
  );
  await userEvent.type(screen.getByLabelText("New segment name"), "groceries");
  await userEvent.click(
    screen.getByRole("button", { name: "Add transaction" })
  );

  await waitFor(() =>
    expect(screen.getByText(/Segment: Groceries/)).toBeInTheDocument()
  );
  expect(createCalled).toBe(false);
  expect(submitBody.segment).toBe("groceries");
});

test("choosing '+ Add new segment' then leaving the name blank is blocked with inline validation, no submit", async () => {
  setupFetchMock();
  render(<AddTransactionForm accounts={accounts} />);
  await waitFor(() => screen.getByRole("option", { name: "Groceries" }));

  await fillValidForm();
  await userEvent.selectOptions(
    screen.getByLabelText("Segment"),
    "+ Add new segment"
  );
  await userEvent.click(
    screen.getByRole("button", { name: "Add transaction" })
  );

  expect(
    screen.getByText(
      "Enter a name for the new segment, or choose an existing one from the list."
    )
  ).toBeInTheDocument();
  expect(global.fetch).not.toHaveBeenCalledWith(
    expect.stringContaining("/transactions/transaction"),
    expect.anything()
  );
});

// AC-11 (QA gap fill): the ticket requires a segment created inline to be
// "immediately usable... in the same interaction (no page reload required)".
// The existing "+ Add new segment" tests only assert the create/submit
// behaviour up to the success view - none of them ever reopen the segment
// dropdown afterwards to confirm the newly created name is actually listed.
// This is the one path (unlike Transaction/TransactionTable's cross-row
// propagation test) where that "usable in the same session" claim for
// AddTransactionForm specifically went unverified.
test("a segment created via '+ Add new segment' is listed as a selectable option after 'Add another transaction' (AC-11, same session, no reload)", async () => {
  setupFetchMock({
    onSubmit: () =>
      jsonResponse(201, {
        id: 99,
        date: "2020-01-15",
        account: { id: 1, name: "Current Account" },
        amount: 25.5,
        segment: "Entertainment",
        paid_to: "Tesco",
        memo: null,
      }),
  });
  render(<AddTransactionForm accounts={accounts} />);
  await waitFor(() => screen.getByRole("option", { name: "Groceries" }));

  await fillValidForm();
  await userEvent.selectOptions(
    screen.getByLabelText("Segment"),
    "+ Add new segment"
  );
  await userEvent.type(
    screen.getByLabelText("New segment name"),
    "Entertainment"
  );
  await userEvent.click(
    screen.getByRole("button", { name: "Add transaction" })
  );
  await waitFor(() =>
    expect(screen.getByText("Transaction added")).toBeInTheDocument()
  );

  await userEvent.click(
    screen.getByRole("button", { name: "Add another transaction" })
  );

  // The reset form's segment dropdown must list "Entertainment" without any
  // further GET /segments call being needed - proving it came from local
  // state merged in onSubmit, not a page/component reload.
  expect(
    screen.getByRole("option", { name: "Entertainment" })
  ).toBeInTheDocument();
});

test("money in or out sends no type, so the payee rule or amount decides", async () => {
  let lastBody = null;
  setupFetchMock({
    onSubmit: (options) => {
      lastBody = JSON.parse(options.body);
      return jsonResponse(201, {
        id: 1,
        date: "2020-01-15",
        account: { id: 1, name: "Current Account" },
        amount: 25.5,
        segment: null,
        paid_to: "Tesco",
        memo: null,
        type: "INCOME",
      });
    },
  });
  render(<AddTransactionForm accounts={accounts} />);
  await waitFor(() => screen.getByRole("option", { name: "Groceries" }));

  await fillValidForm();
  await userEvent.click(
    screen.getByRole("button", { name: "Add transaction" })
  );

  await waitFor(() => expect(lastBody).not.toBeNull());
  expect(lastBody.type).toBeNull();
  expect(await screen.findByText(/Type:\s*Income/)).toBeInTheDocument();
});

function moveResponse(status, body) {
  return jsonResponse(status, body);
}

async function fillMove({ from = "1", to = "2", amount = "500" } = {}) {
  await userEvent.click(screen.getByLabelText("Moved between my accounts"));
  await userEvent.type(screen.getByLabelText("Amount"), amount);
  await userEvent.selectOptions(screen.getByLabelText("From"), from);
  await userEvent.selectOptions(screen.getByLabelText("To"), to);
  await userEvent.type(screen.getByLabelText("Date"), "2020-01-15");
}

const typedAccounts = [
  { id: 1, name: "Current Account", accountType: "CURRENT" },
  { id: 2, name: "Savings Account", accountType: "SAVINGS" },
  { id: 3, name: "Credit card", accountType: "CREDIT_CARD" },
];

test("moving money asks for From and To instead of a payee and segment, and says how it counts", async () => {
  setupFetchMock();
  render(<AddTransactionForm accounts={typedAccounts} />);

  await fillMove();

  expect(screen.queryByLabelText("Paid to")).not.toBeInTheDocument();
  expect(screen.queryByLabelText("Segment")).not.toBeInTheDocument();
  const summary = screen.getByRole("region", { name: "What this does" });
  expect(summary).toHaveTextContent("Current Account-£500.00");
  expect(summary).toHaveTextContent("Savings Account+£500.00");
  expect(summary).toHaveTextContent("Counts asSaved");

  await userEvent.selectOptions(screen.getByLabelText("To"), "3");
  expect(summary).toHaveTextContent("Counts asPaying off what you owe");
});

test("a move is saved as both sides through the move endpoint", async () => {
  let body = null;
  global.fetch = jest.fn((url, options) => {
    if (url.endsWith("/transactions/move")) {
      body = JSON.parse(options.body);
      return moveResponse(201, {
        id: 7,
        date: "2020-01-15",
        amount: -500,
        accountName: "Current Account",
        transferAccountName: "Savings Account",
      });
    }
    return jsonResponse(200, url.endsWith("/segments") ? segments : []);
  });
  render(<AddTransactionForm accounts={typedAccounts} />);

  await fillMove();
  await userEvent.click(
    screen.getByRole("button", { name: "Add transaction" })
  );

  expect(body).toEqual({
    fromAccountId: 1,
    toAccountId: 2,
    amount: 500,
    date: "2020-01-15",
  });
  expect(await screen.findByText("Move added")).toBeInTheDocument();
  expect(
    screen.getByText("£500.00 from Current Account to Savings Account")
  ).toBeInTheDocument();
});

test("a move needs two different accounts", async () => {
  setupFetchMock();
  render(<AddTransactionForm accounts={typedAccounts} />);

  await fillMove({ to: "1" });
  await userEvent.click(
    screen.getByRole("button", { name: "Add transaction" })
  );

  expect(
    screen.getByText("Choose a different account from the one it left.")
  ).toBeInTheDocument();
  expect(global.fetch).not.toHaveBeenCalledWith(
    expect.stringMatching(/\/transactions\/move$/),
    expect.anything()
  );
});

test("a move that matched a payment already imported says so", async () => {
  global.fetch = jest.fn((url) => {
    if (url.endsWith("/transactions/move")) {
      return jsonResponse(201, {
        id: 7,
        date: "2020-01-13",
        amount: -500,
        paid_to: "A J SAVER",
        accountName: "Current Account",
        transferAccountName: "Savings Account",
      });
    }
    return jsonResponse(200, url.endsWith("/segments") ? segments : []);
  });
  render(<AddTransactionForm accounts={typedAccounts} />);

  await fillMove();
  await userEvent.click(
    screen.getByRole("button", { name: "Add transaction" })
  );

  expect(
    await screen.findByText(
      /Matched with “A J SAVER”, already in Current Account on 13\/01\/2020/
    )
  ).toBeInTheDocument();
});
