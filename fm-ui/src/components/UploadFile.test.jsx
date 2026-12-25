import {
  act,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import UploadFile from "./UploadFile";

const account = { id: 4, name: "Current Account" };

const uploadResult = {
  upload: {
    id: 12,
    fileName: "statement.csv",
    successfulTransactions: 3,
    failedTransactions: 2,
    uploadedAt: "2026-12-24T10:00:00",
    bankAccount: account,
  },
  duplicates: [
    {
      rowNumber: 2,
      date: "2022-04-01",
      amount: -3.2,
      category: "Debit",
      paid_to: "COFFEE SHOP",
      memo: "ON 01 APR",
    },
  ],
  skippedRows: [{ rowNumber: 5, reason: "Invalid amount 'abc'" }],
};

function response(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
    text: () => Promise.resolve(typeof body === "string" ? body : ""),
  });
}

function mockFetch(handlers) {
  global.fetch = jest.fn((url, options = {}) => {
    if (url.endsWith("/accounts")) return response(200, [account]);
    if (url.endsWith("/uploads/upload")) return handlers.upload();
    if (url.endsWith("/uploads/upload/12/transactions")) {
      return handlers.importAnyway(JSON.parse(options.body));
    }
    if (url.endsWith("/column-match") && options.method === "PUT") {
      return handlers.saveMatch(JSON.parse(options.body));
    }
    if (url.endsWith("/column-match")) {
      return handlers.columnMatch ? handlers.columnMatch() : response(204, "");
    }
    throw new Error(`Unexpected request ${url}`);
  });
}

async function clickAndSettle(element) {
  await act(async () => {
    userEvent.click(element);
  });
}

function count(label) {
  const summary = screen.getByRole("region", {
    name: "Imported statement.csv",
  });
  return within(summary).getByText(label).previousSibling.textContent;
}

async function submitFile(props = {}) {
  render(<UploadFile {...props} />);
  await screen.findByRole("option", { name: account.name });
  fireEvent.change(screen.getByLabelText("Account"), {
    target: { value: String(account.id) },
  });
  const file = new File(["Date,Account,Amount,Memo\n"], "statement.csv", {
    type: "text/csv",
  });
  fireEvent.change(screen.getByLabelText("Bank file (.csv)"), {
    target: { files: [file] },
  });
  await clickAndSettle(screen.getByRole("button", { name: "Import file" }));
}

test("shows added, already there and skipped counts with a list of each", async () => {
  const onUploaded = jest.fn();
  mockFetch({ upload: () => response(202, uploadResult) });

  await submitFile({ onUploaded });

  await screen.findByRole("region", { name: "Imported statement.csv" });
  expect(count("added")).toBe("3");
  expect(count("already in your account")).toBe("1");
  expect(count("skipped")).toBe("1");
  expect(onUploaded).toHaveBeenCalledTimes(1);

  const duplicates = screen.getByRole("region", {
    name: "Already in your account",
  });
  expect(within(duplicates).getByText("COFFEE SHOP")).toBeInTheDocument();
  expect(
    within(duplicates).getByText("01/04/2022, -£3.20")
  ).toBeInTheDocument();

  const skipped = screen.getByRole("region", { name: "Skipped rows" });
  expect(within(skipped).getByText("Row 5 was skipped")).toBeInTheDocument();
  expect(
    within(skipped).getByText(
      "Invalid amount 'abc'. Add it by hand if you need it."
    )
  ).toBeInTheDocument();
});

test("a clean upload shows the counts and no lists", async () => {
  mockFetch({
    upload: () =>
      response(202, {
        upload: { ...uploadResult.upload, failedTransactions: 0 },
        duplicates: [],
        skippedRows: [],
      }),
  });

  await submitFile();

  await screen.findByRole("region", { name: "Imported statement.csv" });
  expect(count("added")).toBe("3");
  expect(count("already in your account")).toBe("0");
  expect(
    screen.queryByRole("region", { name: "Already in your account" })
  ).not.toBeInTheDocument();
  expect(
    screen.queryByRole("region", { name: "Skipped rows" })
  ).not.toBeInTheDocument();
});

test("Add anyway sends the duplicate row and updates the row and counts", async () => {
  const onUploaded = jest.fn();
  const importAnyway = jest.fn(() =>
    response(201, {
      ...uploadResult.upload,
      successfulTransactions: 4,
      failedTransactions: 1,
    })
  );
  mockFetch({ upload: () => response(202, uploadResult), importAnyway });

  await submitFile({ onUploaded });
  await clickAndSettle(
    await screen.findByRole("button", { name: "Add anyway" })
  );

  expect(await screen.findByText("Added")).toBeInTheDocument();
  expect(importAnyway).toHaveBeenCalledWith({
    date: "2022-04-01",
    amount: -3.2,
    category: "Debit",
    paid_to: "COFFEE SHOP",
    memo: "ON 01 APR",
  });
  expect(count("added")).toBe("4");
  expect(count("already in your account")).toBe("0");
  expect(onUploaded).toHaveBeenCalledTimes(2);
  expect(
    screen.queryByRole("button", { name: "Add anyway" })
  ).not.toBeInTheDocument();
});

test("a failed Add anyway keeps the button and shows an error", async () => {
  mockFetch({
    upload: () => response(202, uploadResult),
    importAnyway: () => response(400, "Date, amount and payee are required"),
  });

  await submitFile();
  await clickAndSettle(
    await screen.findByRole("button", { name: "Add anyway" })
  );

  expect(
    await screen.findByText("Couldn't import this row. Try again.")
  ).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Add anyway" })).toBeEnabled();
});

test("shows the server's message when the file is for another account", async () => {
  mockFetch({
    upload: () =>
      response(422, "Row 3 is for a different account than the one selected."),
  });

  await submitFile();

  expect(
    await screen.findByText("Couldn't import this file")
  ).toBeInTheDocument();
  expect(
    screen.getByText("Row 3 is for a different account than the one selected.")
  ).toBeInTheDocument();
});

test("falls back to a generic message when the server sends none", async () => {
  mockFetch({ upload: () => response(400, "") });

  await submitFile();

  await waitFor(() =>
    expect(
      screen.getByText("Ensure all transactions match the required format.")
    ).toBeInTheDocument()
  );
});

const cardLayout = {
  columns: ["Date", "Description", "Amount"],
  examples: { Date: "18/12/2026", Description: "PRET", Amount: "6.45" },
  suggestedMatch: {
    dateColumn: "Date",
    payeeColumn: "Description",
    amountColumn: "Amount",
    dateFormat: "DAY_MONTH_YEAR",
    purchasesPositive: true,
  },
  savedMatchFits: false,
};

test("a new layout opens the matching screen, and saving imports the same file", async () => {
  let uploads = 0;
  const saveMatch = jest.fn(() => response(200, {}));
  mockFetch({
    upload: () =>
      ++uploads === 1 ? response(409, cardLayout) : response(202, uploadResult),
    saveMatch,
  });

  await submitFile();
  expect(
    await screen.findByRole("heading", { name: "Match the columns" })
  ).toBeInTheDocument();

  await clickAndSettle(screen.getByRole("button", { name: "Save and import" }));

  expect(saveMatch).toHaveBeenCalledWith(
    expect.objectContaining({ amountColumn: "Amount", purchasesPositive: true })
  );
  expect(uploads).toBe(2);
  expect(
    await screen.findByRole("region", { name: "Imported statement.csv" })
  ).toBeInTheDocument();
});

test("says whether the account's columns are already matched", async () => {
  mockFetch({ columnMatch: () => response(200, { dateColumn: "Date" }) });
  render(<UploadFile />);
  await screen.findByRole("option", { name: account.name });

  fireEvent.change(screen.getByLabelText("Account"), {
    target: { value: String(account.id) },
  });

  expect(
    await screen.findByText(/Columns already matched/)
  ).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Change" })).toBeInTheDocument();
});

test("an account with no match says the first file will ask", async () => {
  mockFetch({});
  render(<UploadFile />);
  await screen.findByRole("option", { name: account.name });

  fireEvent.change(screen.getByLabelText("Account"), {
    target: { value: String(account.id) },
  });

  expect(
    await screen.findByText(/first file you import for this account will ask/)
  ).toBeInTheDocument();
});
