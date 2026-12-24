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
    throw new Error(`Unexpected request ${url}`);
  });
}

async function clickAndSettle(element) {
  await act(async () => {
    userEvent.click(element);
  });
}

async function submitFile() {
  render(<UploadFile />);
  await screen.findByRole("option", { name: account.name });
  fireEvent.change(screen.getByRole("combobox"), {
    target: { value: String(account.id) },
  });
  const file = new File(["Date,Account,Amount,Memo\n"], "statement.csv", {
    type: "text/csv",
  });
  fireEvent.change(screen.getByLabelText("Upload transactions csv file"), {
    target: { files: [file] },
  });
  await clickAndSettle(screen.getByRole("button", { name: "Submit" }));
}

test("shows imported, duplicate and skipped counts with a list of each", async () => {
  mockFetch({ upload: () => response(202, uploadResult) });

  await submitFile();

  expect(
    await screen.findByText("Upload Partially Successful"),
  ).toBeInTheDocument();
  expect(screen.getByText(/Imported: 3/)).toBeInTheDocument();
  expect(
    screen.getByText(/Likely duplicates not imported: 1/),
  ).toBeInTheDocument();
  expect(screen.getByText(/Skipped rows: 1/)).toBeInTheDocument();

  const duplicates = screen.getByRole("region", { name: "Likely duplicates" });
  expect(within(duplicates).getByText("COFFEE SHOP")).toBeInTheDocument();
  expect(within(duplicates).getByText("01/04/2022")).toBeInTheDocument();

  const skipped = screen.getByRole("region", { name: "Skipped rows" });
  expect(within(skipped).getByText("5")).toBeInTheDocument();
  expect(within(skipped).getByText("Invalid amount 'abc'")).toBeInTheDocument();
});

test("a clean upload shows success and no lists", async () => {
  mockFetch({
    upload: () =>
      response(202, {
        upload: { ...uploadResult.upload, failedTransactions: 0 },
        duplicates: [],
        skippedRows: [],
      }),
  });

  await submitFile();

  expect(
    await screen.findByText("Successfully Uploaded File!"),
  ).toBeInTheDocument();
  expect(
    screen.queryByRole("region", { name: "Likely duplicates" }),
  ).not.toBeInTheDocument();
  expect(
    screen.queryByRole("region", { name: "Skipped rows" }),
  ).not.toBeInTheDocument();
});

test("Import anyway sends the duplicate row and updates the row and summary", async () => {
  const importAnyway = jest.fn(() =>
    response(201, {
      ...uploadResult.upload,
      successfulTransactions: 4,
      failedTransactions: 1,
    }),
  );
  mockFetch({ upload: () => response(202, uploadResult), importAnyway });

  await submitFile();
  await clickAndSettle(
    await screen.findByRole("button", { name: "Import anyway" }),
  );

  expect(await screen.findByText("Imported")).toBeInTheDocument();
  expect(importAnyway).toHaveBeenCalledWith({
    date: "2022-04-01",
    amount: -3.2,
    category: "Debit",
    paid_to: "COFFEE SHOP",
    memo: "ON 01 APR",
  });
  expect(screen.getByText(/Imported: 4/)).toBeInTheDocument();
  expect(
    screen.getByText(/Likely duplicates not imported: 0/),
  ).toBeInTheDocument();
  expect(
    screen.queryByRole("button", { name: "Import anyway" }),
  ).not.toBeInTheDocument();
});

test("a failed Import anyway keeps the button and shows an error", async () => {
  mockFetch({
    upload: () => response(202, uploadResult),
    importAnyway: () => response(400, "Date, amount and payee are required"),
  });

  await submitFile();
  await clickAndSettle(
    await screen.findByRole("button", { name: "Import anyway" }),
  );

  expect(
    await screen.findByText("Couldn't import this row. Try again."),
  ).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Import anyway" })).toBeEnabled();
});

test("shows the server's message when the file is for another account", async () => {
  mockFetch({
    upload: () =>
      response(422, "Row 3 is for a different account than the one selected."),
  });

  await submitFile();

  expect(await screen.findByText("Failed to Upload File")).toBeInTheDocument();
  expect(
    screen.getByText("Row 3 is for a different account than the one selected."),
  ).toBeInTheDocument();
});

test("falls back to a generic message when the server sends none", async () => {
  mockFetch({ upload: () => response(400, "") });

  await submitFile();

  await waitFor(() =>
    expect(
      screen.getByText("Ensure all transactions match the required format."),
    ).toBeInTheDocument(),
  );
});
