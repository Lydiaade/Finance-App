import { shiftMonth } from "./dashboard";
import { formatMoney } from "./utils";

test("moves between months across year ends", () => {
  expect(shiftMonth("2026-01", -1)).toBe("2025-12");
  expect(shiftMonth("2026-12", 1)).toBe("2027-01");
  expect(shiftMonth("2026-04", 0)).toBe("2026-04");
});

test("formats money to pence with thousands separators", () => {
  expect(formatMoney(1234.5)).toBe("£1,234.50");
  expect(formatMoney("-20")).toBe("-£20.00");
  expect(formatMoney(0)).toBe("£0.00");
});
