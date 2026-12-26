import { BACKEND_URL } from "../config";

const KIND_KEY = "fm-year-kind";
const MONTHS_SHORT = [
  "Jan",
  "Feb",
  "Mar",
  "Apr",
  "May",
  "Jun",
  "Jul",
  "Aug",
  "Sep",
  "Oct",
  "Nov",
  "Dec",
];

// Lines for the accounts chart, in this order by account, so an account keeps its colour.
export const ACCOUNT_COLOURS = [
  "#2F9E80",
  "#5468B8",
  "#D07A35",
  "#7D4FB0",
  "#B58900",
  "#C2577A",
  "#1F87B8",
  "#7A8B2E",
];

export async function fetchYear(start) {
  const response = await fetch(`${BACKEND_URL}/dashboard/year?start=${start}`);
  if (!response.ok) {
    throw new Error("Couldn't load this year. Please try again.");
  }
  return response.json();
}

// Tax year (April to March) or calendar year, remembered on this browser.
export function savedYearKind() {
  try {
    return window.localStorage.getItem(KIND_KEY) === "calendar"
      ? "calendar"
      : "tax";
  } catch {
    return "tax";
  }
}

export function saveYearKind(kind) {
  try {
    window.localStorage.setItem(KIND_KEY, kind);
  } catch {
    // Not remembered, which is fine.
  }
}

// The first month (yyyy-MM) of the year that includes the date.
export function yearStartFor(kind, date = new Date()) {
  const year = date.getFullYear();
  if (kind === "calendar") return `${year}-01`;
  return date.getMonth() >= 3 ? `${year}-04` : `${year - 1}-04`;
}

export function shiftYear(start, years) {
  const [year, month] = start.split("-").map(Number);
  return `${year + years}-${String(month).padStart(2, "0")}`;
}

// 2026/27 for a tax year, 2026 for a calendar year.
export function yearLabel(start) {
  const [year, month] = start.split("-").map(Number);
  if (month === 1) return String(year);
  return `${year}/${String((year + 1) % 100).padStart(2, "0")}`;
}

export function shortMonth(yearMonth) {
  return MONTHS_SHORT[Number(yearMonth.slice(5, 7)) - 1];
}

// "1 April" for the start of the year.
export function startLabel(start) {
  return new Date(`${start}-01T00:00:00`).toLocaleDateString("en-GB", {
    day: "numeric",
    month: "long",
  });
}

// "Now" for the year that's under way, or the last day of a finished year ("31 March").
export function endLabel(year) {
  if (year.monthsSoFar < year.months.length) return "Now";
  const [lastYear, lastMonth] = year.months[year.months.length - 1]
    .split("-")
    .map(Number);
  return new Date(lastYear, lastMonth, 0).toLocaleDateString("en-GB", {
    day: "numeric",
    month: "long",
  });
}

// The accounts drawn on the chart: not money owed, with a balance to draw. At most one line per
// colour, keeping the largest; the rest are in the table only.
export function chartAccounts(accounts) {
  const drawable = accounts.filter(
    (account) =>
      !account.owed && account.balances.some((balance) => balance !== null)
  );
  const largest = [...drawable]
    .sort(
      (a, b) =>
        Math.abs(Number(b.endBalance ?? 0)) -
        Math.abs(Number(a.endBalance ?? 0))
    )
    .slice(0, ACCOUNT_COLOURS.length)
    .map((account) => account.id);
  return drawable
    .filter((account) => largest.includes(account.id))
    .map((account, index) => ({ ...account, colour: ACCOUNT_COLOURS[index] }));
}

// One row per point on the chart: the start of the year, then the end of each month.
export function chartRows(year, accounts) {
  const rows = [{ label: "Start" }];
  year.months.forEach((month) => rows.push({ label: shortMonth(month) }));
  accounts.forEach((account) => {
    rows[0][account.id] =
      account.startBalance === null ? null : Number(account.startBalance);
    account.balances.forEach((balance, index) => {
      rows[index + 1][account.id] = balance === null ? null : Number(balance);
    });
  });
  return rows;
}

// How dark a cell of the spending table is, from 0 (none) to 1 (the year's largest month).
export function shade(amount, largest) {
  if (amount === null || largest <= 0) return 0;
  return Math.max(0, Number(amount)) / largest;
}

export function wholePounds(amount) {
  return Math.round(Number(amount)).toLocaleString("en-GB");
}
