import { BACKEND_URL } from "../config";
import { readErrorMessage } from "./api";

export const ACCOUNT_TYPES = [
  { value: "CURRENT", label: "Current account", group: "Everyday" },
  { value: "CREDIT_CARD", label: "Credit card", group: "Everyday" },
  { value: "SAVINGS", label: "Savings", group: "Savings" },
  {
    value: "INVESTMENTS",
    label: "Investments",
    group: "Investments and pensions",
  },
  { value: "PENSION", label: "Pension", group: "Investments and pensions" },
  { value: "LOAN", label: "Loan", group: "Borrowing" },
];

// An ISA is a Savings or Investments account with a kind of ISA. NOT_SET is for accounts that were
// the old ISA type, until their kind is chosen.
export const ISA_KINDS = [
  { value: "CASH", label: "Cash ISA", types: ["SAVINGS"] },
  { value: "HELP_TO_BUY", label: "Help to Buy ISA", types: ["SAVINGS"] },
  {
    value: "STOCKS_AND_SHARES",
    label: "Stocks and shares ISA",
    types: ["INVESTMENTS"],
  },
  {
    value: "LIFETIME",
    label: "Lifetime ISA",
    types: ["SAVINGS", "INVESTMENTS"],
  },
];

export function canBeIsa(type) {
  return type === "SAVINGS" || type === "INVESTMENTS";
}

export function isaKindsFor(type) {
  return ISA_KINDS.filter((kind) => kind.types.includes(type));
}

export function isaKindLabel(kind) {
  return ISA_KINDS.find((option) => option.value === kind)?.label ?? "ISA";
}

// Card and loan balances are entered as the amount owed and saved as negative.
export function isOwedType(type) {
  return type === "CREDIT_CARD" || type === "LOAN";
}

export function toStoredBalance(type, entered) {
  return isOwedType(type) ? -Number(entered) : Number(entered);
}

export const ACCOUNT_GROUPS = [
  "Everyday",
  "Savings",
  "Investments and pensions",
  "Borrowing",
];

export function accountGroup(type) {
  return (
    ACCOUNT_TYPES.find((option) => option.value === type)?.group ?? "Everyday"
  );
}

async function getJson(url, message) {
  const response = await fetch(url);
  if (!response.ok) {
    throw new Error(await readErrorMessage(response, message));
  }
  return response.json();
}

async function sendJson(url, method, body, message) {
  const response = await fetch(url, {
    method,
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    throw new Error(await readErrorMessage(response, message));
  }
  return response.json();
}

export function fetchAccountSummaries() {
  return getJson(
    `${BACKEND_URL}/accounts/summary`,
    "Couldn't load your accounts."
  );
}

export function fetchAccount(id) {
  return getJson(
    `${BACKEND_URL}/accounts/account/${id}`,
    "Couldn't load this account."
  );
}

export function fetchAccountMonth(id, month) {
  return getJson(
    `${BACKEND_URL}/accounts/account/${id}/month?month=${month}`,
    "Couldn't load this month."
  );
}

export function fetchBankSuggestions() {
  return getJson(`${BACKEND_URL}/accounts/banks`, "Couldn't load bank names.");
}

export function createAccount(details) {
  return sendJson(
    `${BACKEND_URL}/accounts/account`,
    "POST",
    details,
    "Couldn't add the account. Please try again."
  );
}

export function updateAccount(id, details) {
  return sendJson(
    `${BACKEND_URL}/accounts/account/${id}`,
    "PATCH",
    details,
    "Couldn't save the account. Please try again."
  );
}

export function updateAccountBalance(id, currentBalance, currentBalanceDate) {
  return sendJson(
    `${BACKEND_URL}/accounts/account/${id}/balance`,
    "PATCH",
    { currentBalance, currentBalanceDate },
    "Couldn't save the balance. Please try again."
  );
}

export async function deleteAccount(id) {
  const response = await fetch(`${BACKEND_URL}/accounts/account/${id}`, {
    method: "DELETE",
  });
  if (!response.ok) {
    throw new Error(
      await readErrorMessage(
        response,
        "Couldn't delete this account. Please try again."
      )
    );
  }
}

export function fetchNetWorth() {
  return getJson(
    `${BACKEND_URL}/accounts/net-worth`,
    "Couldn't work out your net worth."
  );
}

export function fetchBalanceHistory(id) {
  return getJson(
    `${BACKEND_URL}/accounts/account/${id}/balances`,
    "Couldn't load the balance history."
  );
}

export function recordBalance(id, balance, balanceDate) {
  return sendJson(
    `${BACKEND_URL}/accounts/account/${id}/balances`,
    "POST",
    { balance, balanceDate },
    "Couldn't save the balance. Please try again."
  );
}

export async function deleteBalance(id, balanceId) {
  const response = await fetch(
    `${BACKEND_URL}/accounts/account/${id}/balances/${balanceId}`,
    {
      method: "DELETE",
    }
  );
  if (!response.ok) {
    throw new Error(
      await readErrorMessage(
        response,
        "Couldn't delete this balance. Please try again."
      )
    );
  }
}
