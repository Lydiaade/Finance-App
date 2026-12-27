import { BACKEND_URL } from "../config";
import { readErrorMessage } from "./api";

export const COLUMN_ROLES = [
  { value: "", label: "Ignore" },
  { value: "dateColumn", label: "Date" },
  { value: "payeeColumn", label: "Paid to" },
  { value: "amountColumn", label: "Amount" },
  { value: "moneyInColumn", label: "Money in" },
  { value: "moneyOutColumn", label: "Money out" },
  { value: "noteColumn", label: "Note" },
  { value: "accountColumn", label: "Account number" },
  { value: "categoryColumn", label: "Kind of payment" },
];

export const DATE_FORMATS = [
  { value: "DAY_MONTH_YEAR", label: "Day, month, year (18/12/2026)" },
  { value: "MONTH_DAY_YEAR", label: "Month, day, year (12/18/2026)" },
  {
    value: "YEAR_MONTH_DAY",
    label: "Year, month, day (2026-12-18, with or without a time)",
  },
  {
    value: "DAY_MONTH_NAME_YEAR",
    label: "Day, month name, year (18 Dec 2026 or 18 December 2026)",
  },
];

// null when the account has no match yet.
export async function fetchColumnMatch(accountId) {
  const response = await fetch(
    `${BACKEND_URL}/accounts/account/${accountId}/column-match`
  );
  if (response.status === 204) return null;
  if (!response.ok) {
    throw new Error("Couldn't check this account's columns.");
  }
  return response.json();
}

export async function saveColumnMatch(accountId, match) {
  const response = await fetch(
    `${BACKEND_URL}/accounts/account/${accountId}/column-match`,
    {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(match),
    }
  );
  if (!response.ok) {
    throw new Error(
      await readErrorMessage(
        response,
        "Couldn't save the columns. Please try again."
      )
    );
  }
  return response.json();
}

export async function describeFile(file, accountId) {
  const formData = new FormData();
  formData.append("file", file);
  formData.append("bankAccount", accountId);
  const response = await fetch(`${BACKEND_URL}/uploads/layout`, {
    method: "POST",
    body: formData,
  });
  if (!response.ok) {
    throw new Error(
      await readErrorMessage(response, "Couldn't read this file's columns.")
    );
  }
  return response.json();
}
