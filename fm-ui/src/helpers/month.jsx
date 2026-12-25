// Calculations for the month screen, from the /dashboard response.

export function moneyIn(summary) {
  return Number(summary.takeHomePay) + Number(summary.otherIncome);
}

// The four parts of the money bar. They add up to the money that came in; when more went out
// than came in, "left over" is negative, so the bar shows only what went out, scaled to that.
export function barParts(summary) {
  const outgoings = [
    { key: "tithe", label: "Tithe", amount: Number(summary.tithe) },
    { key: "spent", label: "Spent", amount: Number(summary.spending) },
    { key: "saved", label: "Saved", amount: Number(summary.saved) },
  ];
  const leftOver = Number(summary.leftOver);
  const parts =
    leftOver >= 0
      ? [
          ...outgoings,
          { key: "leftOver", label: "Left over", amount: leftOver },
        ]
      : outgoings;
  const total = parts.reduce((sum, part) => sum + Math.max(0, part.amount), 0);
  return parts.map((part) => ({
    ...part,
    percent: total > 0 ? (Math.max(0, part.amount) / total) * 100 : 0,
  }));
}

// Lines that make up spending: spending and repayment segments, uncategorised spending, and other
// activity (role null). Tithe and saved have their own amounts, so they're left out.
const NOT_SPENDING = [
  "GIVING",
  "SAVINGS",
  "TRANSFER_ONLY",
  "TAKE_HOME_PAY",
  "OTHER_INCOME",
];

export function spendingLines(groups) {
  return groups
    .flatMap((group) => group.segments)
    .filter((line) => !NOT_SPENDING.includes(line.role));
}

// This month's budget plus anything carried over, or null without a budget.
export function availableBudget(line) {
  return line.budget === null
    ? null
    : Number(line.budget) + Number(line.carriedOver);
}

export function leftOf(line) {
  const available = availableBudget(line);
  return available === null ? null : available - Number(line.actual);
}

// Overspent first (most over at the top), then budgeted lines by how much is used, then lines
// without a budget, largest first, with Uncategorised last.
export function sortLines(lines) {
  const rank = (line) => {
    const left = leftOf(line);
    if (left !== null && left < 0) return 0;
    if (left !== null) return 1;
    return line.segmentId === null && line.segmentName === "Uncategorised"
      ? 3
      : 2;
  };
  const used = (line) => {
    const available = availableBudget(line);
    return available > 0 ? Number(line.actual) / available : 0;
  };
  return [...lines].sort((a, b) => {
    const byRank = rank(a) - rank(b);
    if (byRank !== 0) return byRank;
    if (rank(a) === 0) return leftOf(a) - leftOf(b);
    if (rank(a) === 1) return used(b) - used(a);
    return Number(b.actual) - Number(a.actual);
  });
}

export function budgetTotal(lines) {
  return lines.reduce((sum, line) => sum + (availableBudget(line) ?? 0), 0);
}

export function hasBudgets(lines) {
  return lines.some((line) => line.budget !== null);
}

// Left to spend: the Left column added up without the set aside budgets, minus spending that has no
// budget. Spread over the days left after the latest import (or the whole month if nothing's been
// imported this month).
export function leftToSpend(lines, month, latestImportDate) {
  const budgeted = lines.filter((line) => line.budget !== null);
  const unbudgetedSpending = lines
    .filter((line) => line.budget === null)
    .reduce((sum, line) => sum + Math.round(Number(line.actual) * 100), 0);
  const spreadLeft = budgeted
    .filter((line) => !line.setAside)
    .reduce((sum, line) => sum + Math.round(leftOf(line) * 100), 0);
  const setAside = budgeted
    .filter((line) => line.setAside && leftOf(line) !== 0)
    .map((line) => ({ name: line.segmentName, left: leftOf(line) }));
  const total = (spreadLeft - unbudgetedSpending) / 100;
  const inBudgets =
    total +
    setAside.reduce((sum, line) => sum + Math.round(line.left * 100), 0) / 100;

  const [year, monthNumber] = month.split("-").map(Number);
  const daysInMonth = new Date(year, monthNumber, 0).getDate();
  const importedThisMonth =
    latestImportDate && latestImportDate.startsWith(month);
  const fromDay = importedThisMonth ? Number(latestImportDate.slice(8, 10)) : 0;
  const daysLeft = daysInMonth - fromDay;
  return {
    total,
    inBudgets,
    setAside,
    daysLeft,
    perDay: daysLeft > 0 ? total / daysLeft : null,
  };
}

// For a budget spread through the month: how much it's on course to go over by, from spending so
// far ÷ days gone × days in the month. Null when it isn't, or for set aside budgets.
export function onCourseOver(line, dayOfMonth, daysInMonth) {
  const available = availableBudget(line);
  if (available === null || line.setAside || !dayOfMonth || leftOf(line) < 0)
    return null;
  const projected = (Number(line.actual) / dayOfMonth) * daysInMonth;
  const over = projected - available;
  return over >= 1 ? over : null;
}
