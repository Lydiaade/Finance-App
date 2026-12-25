import { BACKEND_URL } from "../config";

export async function fetchDashboard(month) {
  const response = await fetch(`${BACKEND_URL}/dashboard?month=${month}`);
  if (!response.ok) {
    throw new Error("Couldn't load this month. Please try again.");
  }
  return response.json();
}

export function shiftMonth(isoMonth, months) {
  const [year, month] = isoMonth.split("-").map(Number);
  const date = new Date(year, month - 1 + months, 1);
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(
    2,
    "0"
  )}`;
}

export async function fetchDifferences(month) {
  const response = await fetch(
    `${BACKEND_URL}/dashboard/differences?month=${month}`
  );
  if (!response.ok) {
    throw new Error("Couldn't work out what's different this month.");
  }
  return response.json();
}

export async function fetchPayees(month, segment) {
  const response = await fetch(
    `${BACKEND_URL}/dashboard/payees?month=${month}&segment=${encodeURIComponent(
      segment
    )}`
  );
  if (!response.ok) {
    throw new Error("Couldn't load who you paid.");
  }
  return response.json();
}
