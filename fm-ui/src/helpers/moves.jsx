import { BACKEND_URL } from "../config";
import { readErrorMessage } from "./api";

const HOLDS_SAVINGS = ["SAVINGS", "ISA", "INVESTMENTS", "PENSION"];
const OWED = ["CREDIT_CARD", "LOAN"];

// How a move between two of your accounts counts, as worked out by the backend's MoveRules.
export function moveCountsAs(fromType, toType) {
  const fromSavings = HOLDS_SAVINGS.includes(fromType);
  const toSavings = HOLDS_SAVINGS.includes(toType);
  if (!fromSavings && toSavings) return "Saved";
  if (fromSavings && !toSavings) return "Taken out of savings";
  if (OWED.includes(toType)) return "Paying off what you owe";
  return "Neither spending nor saving";
}

// "Moved to Rainy day savings" for money out, "Moved from ..." for money in.
export function moveLabel(transaction) {
  if (!transaction.transferAccountName) return null;
  return Number(transaction.amount) < 0
    ? `Moved to ${transaction.transferAccountName}`
    : `Moved from ${transaction.transferAccountName}`;
}

async function send(url, method, body, message) {
  const response = await fetch(url, {
    method,
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    throw new Error(await readErrorMessage(response, message));
  }
  return response.status === 204 ? null : response.json();
}

export function createMove(fromAccountId, toAccountId, amount, date) {
  return send(
    `${BACKEND_URL}/transactions/move`,
    "POST",
    { fromAccountId, toAccountId, amount, date },
    "Couldn't add the move. Please try again."
  );
}

// accountId null makes it an ordinary transaction again.
export function setTransferAccount(transactionId, accountId, rememberForPayee) {
  return send(
    `${BACKEND_URL}/transactions/transaction/${transactionId}/move`,
    "PUT",
    { accountId, rememberForPayee },
    "Couldn't save this move. Please try again."
  );
}

export async function fetchMoveSuggestions() {
  const response = await fetch(`${BACKEND_URL}/transactions/moves/suggestions`);
  if (!response.ok) {
    throw new Error("Couldn't check for moves between your accounts.");
  }
  return response.json();
}

export function linkMove(outTransactionId, inTransactionId) {
  return send(
    `${BACKEND_URL}/transactions/moves/link`,
    "POST",
    { outTransactionId, inTransactionId },
    "Couldn't link these. Please try again."
  );
}

// Links every pair that's clearly the same move, in all accounts. Returns how many.
export async function linkClearMoves() {
  const { linked } = await send(
    `${BACKEND_URL}/transactions/moves/link-clear`,
    "POST",
    {},
    "Couldn't match moves. Please try again."
  );
  return linked;
}

export function dismissMove(outTransactionId, inTransactionId) {
  return send(
    `${BACKEND_URL}/transactions/moves/dismiss`,
    "POST",
    { outTransactionId, inTransactionId },
    "Couldn't save that. Please try again."
  );
}
