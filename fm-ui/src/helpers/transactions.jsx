import { BACKEND_URL } from "../config";

// One page of transactions across all accounts, newest first. Empty filters are left out.
export async function searchTransactions({ page = 0, size = 25, ...filters }) {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  for (const [key, value] of Object.entries(filters)) {
    if (value !== undefined && value !== null && value !== "") {
      params.set(key, String(value));
    }
  }
  const response = await fetch(`${BACKEND_URL}/transactions/search?${params}`);
  if (!response.ok) {
    throw new Error("Couldn't load transactions. Please try again.");
  }
  return response.json();
}
