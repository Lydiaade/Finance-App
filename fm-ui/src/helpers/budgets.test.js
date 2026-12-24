import { currentBudget, formatMonth, monthlyFromYearly } from "./budgets";

const budgets = [
  { segmentId: 1, segmentName: "Car", monthlyAmount: 100, startMonth: "2026-01" },
  { segmentId: 1, segmentName: "Car", monthlyAmount: 120, startMonth: "2026-06" },
  { segmentId: 1, segmentName: "Car", monthlyAmount: 150, startMonth: "2027-01" },
  { segmentId: 2, segmentName: "Food", monthlyAmount: 300, startMonth: "2026-01" },
];

test("the current budget is the latest change that has started, with the next one upcoming", () => {
  const { current, next } = currentBudget(budgets, 1, "2026-12");

  expect(current.monthlyAmount).toBe(120);
  expect(next.monthlyAmount).toBe(150);
});

test("a budget that only starts later is upcoming, not current", () => {
  const { current, next } = currentBudget(budgets, 1, "2025-12");

  expect(current).toBeNull();
  expect(next.startMonth).toBe("2026-01");
});

test("a segment with no budget has neither", () => {
  expect(currentBudget(budgets, 3, "2026-12")).toEqual({ current: null, next: null });
});

test("a yearly amount becomes a monthly amount rounded to pence", () => {
  expect(monthlyFromYearly("1200")).toBe(100);
  expect(monthlyFromYearly("1000")).toBe(83.33);
});

test("months are shown as short month and year", () => {
  expect(formatMonth("2026-04")).toBe("Apr 2026");
});
