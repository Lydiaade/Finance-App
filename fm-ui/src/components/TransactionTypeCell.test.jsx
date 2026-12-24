import { act, fireEvent, render, screen, within } from "@testing-library/react";
import TransactionTypeCell from "./TransactionTypeCell";
import TransactionTable from "./TransactionTable";

const transaction = { id: 7, type: "SPENDING", paid_to: "BARCLAYCARD" };

function jsonResponse(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
    text: () => Promise.resolve(typeof body === "string" ? body : ""),
  });
}

function setupFetchMock({ matches = 0, preview, update } = {}) {
  const patches = [];
  global.fetch = jest.fn((url, options = {}) => {
    if (url.includes("/type-preview")) {
      return preview
        ? preview()
        : jsonResponse(200, { matchingTransactionCount: matches });
    }
    if (options.method === "PATCH") {
      const body = JSON.parse(options.body);
      patches.push({ url, body });
      return update
        ? update(body)
        : jsonResponse(200, {
            transaction: { type: body.type },
            updatedTransactionCount: 0,
          });
    }
    if (url.endsWith("/segments")) return jsonResponse(200, []);
    return jsonResponse(200, []);
  });
  return patches;
}

async function chooseType(label, value) {
  await act(async () => {
    fireEvent.change(screen.getByRole("combobox", { name: label }), {
      target: { value },
    });
  });
}

test("shows the transaction's current type", () => {
  setupFetchMock();
  render(
    <TransactionTypeCell transaction={transaction} onTypeUpdated={jest.fn()} />,
  );

  expect(
    screen.getByRole("combobox", { name: "Type for transaction 7" }),
  ).toHaveValue("SPENDING");
});

test("with no other transactions from the payee, saves straight away", async () => {
  const patches = setupFetchMock({ matches: 0 });
  const onTypeUpdated = jest.fn();
  render(
    <TransactionTypeCell
      transaction={transaction}
      onTypeUpdated={onTypeUpdated}
    />,
  );

  await chooseType("Type for transaction 7", "TRANSFER");

  expect(patches).toEqual([
    {
      url: "http://localhost:8080/transactions/transaction/7/type",
      body: { type: "TRANSFER", applyToExisting: false },
    },
  ]);
  expect(onTypeUpdated).toHaveBeenCalledWith(
    7,
    "TRANSFER",
    "BARCLAYCARD",
    false,
  );
  expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
});

test("offers to update the payee's other transactions and applies to all when asked", async () => {
  const patches = setupFetchMock({ matches: 4 });
  const onTypeUpdated = jest.fn();
  render(
    <TransactionTypeCell
      transaction={transaction}
      onTypeUpdated={onTypeUpdated}
    />,
  );

  await chooseType("Type for transaction 7", "TRANSFER");

  const dialog = screen.getByRole("dialog");
  expect(
    within(dialog).getByText(
      /4 other transactions from BARCLAYCARD can also be marked as Transfer/,
    ),
  ).toBeInTheDocument();
  expect(patches).toHaveLength(0);

  await act(async () => {
    fireEvent.click(within(dialog).getByRole("button", { name: "Update all" }));
  });

  expect(patches[0].body).toEqual({ type: "TRANSFER", applyToExisting: true });
  expect(onTypeUpdated).toHaveBeenCalledWith(
    7,
    "TRANSFER",
    "BARCLAYCARD",
    true,
  );
});

test("Only this one saves just this transaction", async () => {
  const patches = setupFetchMock({ matches: 1 });
  render(
    <TransactionTypeCell transaction={transaction} onTypeUpdated={jest.fn()} />,
  );

  await chooseType("Type for transaction 7", "INCOME");
  expect(
    screen.getByText(/1 other transaction from BARCLAYCARD/),
  ).toBeInTheDocument();
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Only this one" }));
  });

  expect(patches[0].body).toEqual({ type: "INCOME", applyToExisting: false });
});

test("closing the popup saves just this transaction, like the segment popup", async () => {
  const patches = setupFetchMock({ matches: 2 });
  render(<TransactionTypeCell transaction={transaction} onTypeUpdated={jest.fn()} />);

  await chooseType("Type for transaction 7", "TRANSFER");
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Close" }));
  });

  expect(patches).toHaveLength(1);
  expect(patches[0].body).toEqual({ type: "TRANSFER", applyToExisting: false });
});

test("shows an error and saves nothing when the preview fails", async () => {
  const patches = setupFetchMock({
    preview: () => jsonResponse(404, "This transaction does not exist"),
  });
  const onTypeUpdated = jest.fn();
  render(
    <TransactionTypeCell
      transaction={transaction}
      onTypeUpdated={onTypeUpdated}
    />,
  );

  await chooseType("Type for transaction 7", "TRANSFER");

  expect(
    screen.getByText("This transaction does not exist"),
  ).toBeInTheDocument();
  expect(patches).toHaveLength(0);
  expect(onTypeUpdated).not.toHaveBeenCalled();
  expect(
    screen.getByRole("combobox", { name: "Type for transaction 7" }),
  ).toBeEnabled();
});

test("shows an error when saving fails", async () => {
  setupFetchMock({ update: () => jsonResponse(500, "") });
  const onTypeUpdated = jest.fn();
  render(
    <TransactionTypeCell
      transaction={transaction}
      onTypeUpdated={onTypeUpdated}
    />,
  );

  await chooseType("Type for transaction 7", "TRANSFER");

  expect(
    screen.getByText("Couldn't save the type change. Please try again."),
  ).toBeInTheDocument();
  expect(onTypeUpdated).not.toHaveBeenCalled();
});

test("in the table, updating all changes every row from the same payee", async () => {
  setupFetchMock({ matches: 1 });
  const items = [
    {
      id: 1,
      date: "2022-04-01",
      amount: -250,
      paid_to: "BARCLAYCARD",
      memo: "",
      segment: "Undefined",
      type: "SPENDING",
    },
    {
      id: 2,
      date: "2022-05-01",
      amount: -100,
      paid_to: "BARCLAYCARD",
      memo: "",
      segment: "Undefined",
      type: "SPENDING",
    },
    {
      id: 3,
      date: "2022-05-02",
      amount: -5,
      paid_to: "SHOP",
      memo: "",
      segment: "Undefined",
      type: "SPENDING",
    },
  ];
  await act(async () => {
    render(<TransactionTable items={items} />);
  });

  await chooseType("Type for transaction 1", "TRANSFER");
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Update all" }));
  });

  expect(
    screen.getByRole("combobox", { name: "Type for transaction 1" }),
  ).toHaveValue("TRANSFER");
  expect(
    screen.getByRole("combobox", { name: "Type for transaction 2" }),
  ).toHaveValue("TRANSFER");
  expect(
    screen.getByRole("combobox", { name: "Type for transaction 3" }),
  ).toHaveValue("SPENDING");
});
