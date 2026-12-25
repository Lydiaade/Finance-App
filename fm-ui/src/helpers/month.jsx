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
