import { act, fireEvent, render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import Import from "./Import";

function response(body) {
  return Promise.resolve({
    ok: true,
    status: 200,
    json: () => Promise.resolve(body),
  });
}

beforeEach(() => {
  global.fetch = jest.fn((url) =>
    response(
      url.endsWith("/accounts")
        ? [
            { id: 1, name: "Everyday" },
            { id: 2, name: "Card" },
          ]
        : []
    )
  );
});

async function renderPage(path) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <Import />
    </MemoryRouter>
  );
  await act(async () => {});
}

test("opened from an account, that account is already chosen", async () => {
  await renderPage("/import?account=2");

  expect(screen.getByLabelText("Account")).toHaveValue("2");
});

test("opened on its own, no account is chosen", async () => {
  await renderPage("/import");

  expect(screen.getByLabelText("Account")).toHaveValue("");
  expect(screen.getByText("Nothing imported yet.")).toBeInTheDocument();
});

describe("fixing a past import", () => {
  const upload = {
    id: 9,
    fileName: "amex.csv",
    uploadedAt: "2026-12-24T09:00:00",
    successfulTransactions: 38,
    failedTransactions: 0,
    bankAccount: { id: 2, name: "Card" },
  };
  const layout = {
    columns: ["Date", "Description", "Amount"],
    examples: { Date: "18/12/2026", Description: "BOOTS", Amount: "6.45" },
    suggestedMatch: {
      dateColumn: "Date",
      payeeColumn: "Description",
      amountColumn: "Amount",
      dateFormat: "DAY_MONTH_YEAR",
      purchasesPositive: false,
    },
  };
  let writes;
  let importForm;

  function reply(status, body) {
    return Promise.resolve({
      status,
      ok: status < 300,
      json: () => Promise.resolve(body),
      text: () => Promise.resolve(typeof body === "string" ? body : ""),
    });
  }

  function mockImports({ importStatus = 202 } = {}) {
    writes = [];
    importForm = null;
    global.fetch = jest.fn((url, options = {}) => {
      if (options.method && !url.endsWith("/layout")) {
        writes.push(`${options.method} ${url.replace(/^https?:..[^/]+/, "")}`);
      }
      if (url.endsWith("/accounts"))
        return reply(200, [{ id: 2, name: "Card" }]);
      if (url.endsWith("/uploads")) return reply(200, [upload]);
      if (url.endsWith("/uploads/layout")) return reply(200, layout);
      if (options.method === "PUT") return reply(200, {});
      if (url.endsWith("/uploads/upload")) {
        importForm = options.body;
        return importStatus === 202
          ? reply(202, { upload, duplicates: [], skippedRows: [] })
          : reply(importStatus, "Row 2 is for a different account.");
      }
      return reply(200, {});
    });
  }

  async function chooseFileAndSave(name = "amex.csv") {
    await renderPage("/import");
    fireEvent.click(
      screen.getByRole("button", { name: "Fix columns for amex.csv" })
    );
    expect(screen.getByLabelText("Account")).toHaveValue("2");
    expect(screen.getByLabelText("Account")).toBeDisabled();
    fireEvent.change(screen.getByLabelText("Bank file (.csv)"), {
      target: { files: [new File(["x"], name)] },
    });
  }

  async function press(name) {
    await act(async () => {
      fireEvent.click(screen.getByRole("button", { name }));
    });
  }

  test("saves the new columns, then imports the file in place of the old import", async () => {
    mockImports();
    await chooseFileAndSave();
    await press("Check columns");
    expect(
      screen.getByText(/Saving replaces the 38 transactions from amex.csv/)
    ).toBeInTheDocument();
    expect(writes).toEqual([]);

    await press("Save and replace");

    expect(writes).toEqual([
      "PUT /accounts/account/2/column-match",
      "POST /uploads/upload",
    ]);
    expect(importForm.get("replaces")).toBe("9");
    const summary = screen.getByRole("region", { name: "Imported amex.csv" });
    expect(within(summary).getByText("38")).toBeInTheDocument();
    expect(screen.queryByText("Fix amex.csv")).not.toBeInTheDocument();
  });

  test("if importing again fails, it says the earlier import is still there", async () => {
    mockImports({ importStatus: 422 });
    await chooseFileAndSave();
    await press("Check columns");
    await press("Save and replace");

    expect(writes.some((write) => write.startsWith("DELETE"))).toBe(false);
    expect(
      screen.getByText(/the earlier import of amex.csv is still there/)
    ).toBeInTheDocument();
    expect(screen.getByText("Fix amex.csv")).toBeInTheDocument();
  });

  test("a file with another name is pointed out, and Cancel changes nothing", async () => {
    mockImports();
    await chooseFileAndSave("barclaycard.csv");
    expect(screen.getByText(/Check it's the right one/)).toBeInTheDocument();

    await press("Cancel");

    expect(
      screen.getByRole("button", { name: "Import file" })
    ).toBeInTheDocument();
    expect(writes).toEqual([]);
  });
});
