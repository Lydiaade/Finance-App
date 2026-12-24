import { BACKEND_URL } from "../config";
import { readErrorMessage } from "./api";

export const TRANSACTION_TYPES = [
  { value: "INCOME", label: "Income" },
  { value: "SPENDING", label: "Spending" },
  { value: "TRANSFER", label: "Transfer" },
];

export async function fetchTypePreviewCount(transactionId) {
  const response = await fetch(
    `${BACKEND_URL}/transactions/transaction/${transactionId}/type-preview`,
  );
  if (!response.ok) {
    throw new Error(
      await readErrorMessage(
        response,
        "Couldn't check how many other transactions would be affected. Please try again.",
      ),
    );
  }
  const data = await response.json();
  return data.matchingTransactionCount;
}

export async function updateTransactionType(
  transactionId,
  type,
  applyToExisting,
) {
  const response = await fetch(
    `${BACKEND_URL}/transactions/transaction/${transactionId}/type`,
    {
      method: "PATCH",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ type, applyToExisting }),
    },
  );
  if (!response.ok) {
    throw new Error(
      await readErrorMessage(
        response,
        "Couldn't save the type change. Please try again.",
      ),
    );
  }
  return response.json();
}
