import { act, fireEvent, render, screen } from "@testing-library/react";
import ColumnMatcher from "./ColumnMatcher";

const cardLayout = {
  columns: ["Date", "Description", "Card Member", "Amount"],
  examples: {
    Date: "18/12/2026",
    Description: "PRET A MANGER",
    "Card Member": "L SMITH",
    Amount: "6.45",
  },
  suggestedMatch: {
    dateColumn: "Date",
    payeeColumn: "Description",
    amountColumn: "Amount",
    dateFormat: "DAY_MONTH_YEAR",
    purchasesPositive: true,
  },
  savedMatchFits: false,
};

function renderMatcher(
  layout = cardLayout,
  onSave = jest.fn(() => Promise.resolve())
) {
  const onCancel = jest.fn();
  render(<ColumnMatcher layout={layout} onSave={onSave} onCancel={onCancel} />);
  return { onSave, onCancel };
}

async function saveAndImport() {
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Save and import" }));
  });
}

test("each column shows an example and starts from the suggested match", () => {
  renderMatcher();

  expect(screen.getByText("PRET A MANGER")).toBeInTheDocument();
  expect(screen.getByLabelText("Use Date as")).toHaveValue("dateColumn");
  expect(screen.getByLabelText("Use Description as")).toHaveValue(
    "payeeColumn"
  );
  expect(screen.getByLabelText("Use Card Member as")).toHaveValue("");
  expect(
    screen.getByLabelText("In this file, purchases are shown as")
  ).toHaveValue("positive");
  expect(
    screen.getByRole("option", { name: "Positive amounts (6.45)" })
  ).toBeInTheDocument();
});

test("saving sends the chosen columns, date format and how purchases are shown", async () => {
  const { onSave } = renderMatcher();

  fireEvent.change(screen.getByLabelText("Use Card Member as"), {
    target: { value: "noteColumn" },
  });
  fireEvent.change(screen.getByLabelText("Dates are written as"), {
    target: { value: "MONTH_DAY_YEAR" },
  });
  await saveAndImport();

  expect(onSave).toHaveBeenCalledWith({
    dateColumn: "Date",
    payeeColumn: "Description",
    amountColumn: "Amount",
    moneyInColumn: null,
    moneyOutColumn: null,
    noteColumn: "Card Member",
    accountColumn: null,
    categoryColumn: null,
    dateFormat: "MONTH_DAY_YEAR",
    purchasesPositive: true,
  });
});

test("choosing a use for a second column moves it from the first", () => {
  renderMatcher();

  fireEvent.change(screen.getByLabelText("Use Card Member as"), {
    target: { value: "payeeColumn" },
  });

  expect(screen.getByLabelText("Use Card Member as")).toHaveValue(
    "payeeColumn"
  );
  expect(screen.getByLabelText("Use Description as")).toHaveValue("");
});

test("money in and money out columns replace the amount and its sign choice", async () => {
  const layout = {
    columns: [
      "Transaction Date",
      "Transaction Description",
      "Debit Amount",
      "Credit Amount",
    ],
    examples: {},
    suggestedMatch: {
      dateColumn: "Transaction Date",
      payeeColumn: "Transaction Description",
      moneyInColumn: "Credit Amount",
      moneyOutColumn: "Debit Amount",
      dateFormat: "DAY_MONTH_YEAR",
    },
  };
  const { onSave } = renderMatcher(layout);

  expect(
    screen.queryByLabelText("In this file, purchases are shown as")
  ).not.toBeInTheDocument();
  await saveAndImport();
  expect(onSave.mock.calls[0][0]).toMatchObject({
    moneyInColumn: "Credit Amount",
    moneyOutColumn: "Debit Amount",
    amountColumn: null,
    purchasesPositive: false,
  });
});

test("a date, payee and one kind of amount are needed", async () => {
  const { onSave } = renderMatcher();

  fireEvent.change(screen.getByLabelText("Use Amount as"), {
    target: { value: "" },
  });
  await saveAndImport();
  expect(
    screen.getByText(
      "Choose the amount column, or the money in and money out columns."
    )
  ).toBeInTheDocument();

  fireEvent.change(screen.getByLabelText("Use Date as"), {
    target: { value: "" },
  });
  await saveAndImport();
  expect(
    screen.getByText("Choose which column is the date.")
  ).toBeInTheDocument();
  expect(onSave).not.toHaveBeenCalled();
});

test("a Barclays file left as it is keeps the Barclays layout", async () => {
  const layout = {
    columns: ["Number", "Date", "Account", "Amount", "Subcategory", "Memo"],
    examples: {},
    suggestedMatch: {
      dateColumn: "Date",
      payeeColumn: "Memo",
      amountColumn: "Amount",
      accountColumn: "Account",
      categoryColumn: "Subcategory",
      dateFormat: "DAY_MONTH_YEAR",
      preset: "BARCLAYS",
    },
  };
  const { onSave } = renderMatcher(layout);

  expect(screen.getByText(/This is a Barclays file/)).toBeInTheDocument();
  await saveAndImport();
  expect(onSave).toHaveBeenCalledWith({ preset: "BARCLAYS" });
});

test("a failed save stays on the screen with the reason, and Cancel goes back", async () => {
  const { onCancel } = renderMatcher(
    cardLayout,
    jest.fn(() => Promise.reject(new Error("Choose how dates are written")))
  );

  await saveAndImport();
  expect(screen.getByText("Choose how dates are written")).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Save and import" })).toBeEnabled();

  fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
  expect(onCancel).toHaveBeenCalled();
});
