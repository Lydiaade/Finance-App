import { BACKEND_URL } from "../config";
import { readErrorMessage } from "./api";

export async function fetchBudgetPlan(month) {
  const response = await fetch(`${BACKEND_URL}/budgets/plan?month=${month}`);
  if (!response.ok) {
    throw new Error("Couldn't load budgets. Please try again.");
  }
  return response.json();
}

// Saves several budgets from one month, and the carry-over choice, together. carryOverBudgets
// is left as it is on the server when null.
export async function saveBudgetPlan(startMonth, carryOverBudgets, budgets) {
  const response = await fetch(`${BACKEND_URL}/budgets`, {
    method: "PUT",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ startMonth, carryOverBudgets, budgets }),
  });
  if (!response.ok) {
    throw new Error(
      await readErrorMessage(
        response,
        "Couldn't save the budgets. Please try again."
      )
    );
  }
}

export function thisMonthIso() {
  const now = new Date();
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, "0")}`;
}

export function formatMonth(isoMonth) {
  const [year, month] = isoMonth.split("-").map(Number);
  return new Date(year, month - 1, 1).toLocaleString("en-GB", {
    month: "short",
    year: "numeric",
  });
}
