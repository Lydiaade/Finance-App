import { formatMonth } from "./budgets";

test("months are shown as short month and year", () => {
  expect(formatMonth("2026-04")).toBe("Apr 2026");
});
