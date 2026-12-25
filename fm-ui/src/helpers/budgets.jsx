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

export async function fetchBudgets() {
  const response = await fetch(`${BACKEND_URL}/budgets`);
  if (!response.ok) {
    throw new Error("Couldn't load budgets.");
  }
  return response.json();
}

export async function saveBudget(segmentId, monthlyAmount, startMonth) {
  const response = await fetch(`${BACKEND_URL}/budgets/segment/${segmentId}`, {
    method: "PUT",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ monthlyAmount, startMonth }),
  });
  if (!response.ok) {
    throw new Error(
      await readErrorMessage(
        response,
        "Couldn't save the budget. Please try again."
      )
    );
  }
  return response.json();
}

export async function removeBudgets(segmentId) {
  const response = await fetch(`${BACKEND_URL}/budgets/segment/${segmentId}`, {
    method: "DELETE",
  });
  if (!response.ok) {
    throw new Error("Couldn't remove the budget. Please try again.");
  }
}

// The budget in force now: the latest change that has started. A change dated later is upcoming.
export function currentBudget(budgets, segmentId, thisMonth) {
  const forSegment = budgets
    .filter((budget) => budget.segmentId === segmentId)
    .sort((a, b) => a.startMonth.localeCompare(b.startMonth));
  const started = forSegment.filter((budget) => budget.startMonth <= thisMonth);
  const upcoming = forSegment.filter((budget) => budget.startMonth > thisMonth);
  return {
    current: started.length > 0 ? started[started.length - 1] : null,
    next: upcoming.length > 0 ? upcoming[0] : null,
  };
}

export function monthlyFromYearly(yearlyAmount) {
  return Math.round((Number(yearlyAmount) * 100) / 12) / 100;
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
