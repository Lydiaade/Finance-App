import {
  ACCOUNT_COLOURS,
  chartAccounts,
  chartRows,
  endLabel,
  shade,
  shiftYear,
  startLabel,
  yearLabel,
  yearStartFor,
} from "./year";

const twelve = (value) => Array.from({ length: 12 }, () => value);

test("a tax year starts in April and a calendar year in January", () => {
  expect(yearStartFor("tax", new Date(2026, 11, 20))).toBe("2026-04");
  expect(yearStartFor("tax", new Date(2027, 2, 31))).toBe("2026-04");
  expect(yearStartFor("tax", new Date(2027, 3, 1))).toBe("2027-04");
  expect(yearStartFor("calendar", new Date(2026, 11, 20))).toBe("2026-01");
});

test("years are labelled and moved between like the designs", () => {
  expect(yearLabel("2026-04")).toBe("2026/27");
  expect(yearLabel("2099-04")).toBe("2099/00");
  expect(yearLabel("2026-01")).toBe("2026");
  expect(shiftYear("2026-04", -1)).toBe("2025-04");
  expect(startLabel("2026-04")).toBe("1 April");
});

test("the end column is Now for the year under way and the last day of a finished one", () => {
  const months = [
    "2025-04",
    "2025-05",
    "2025-06",
    "2025-07",
    "2025-08",
    "2025-09",
    "2025-10",
    "2025-11",
    "2025-12",
    "2026-01",
    "2026-02",
    "2026-03",
  ];
  expect(endLabel({ months, monthsSoFar: 9 })).toBe("Now");
  expect(endLabel({ months, monthsSoFar: 12 })).toBe("31 March");
});

test("money owed and accounts with no balances aren't drawn, and colours follow the account", () => {
  const accounts = [
    {
      id: 1,
      name: "Everyday",
      owed: false,
      balances: twelve(10),
      endBalance: 10,
    },
    { id: 2, name: "Card", owed: true, balances: twelve(-5), endBalance: -5 },
    {
      id: 3,
      name: "Empty",
      owed: false,
      balances: twelve(null),
      endBalance: null,
    },
    {
      id: 4,
      name: "Pension",
      owed: false,
      balances: twelve(900),
      endBalance: 900,
    },
  ];

  expect(
    chartAccounts(accounts).map((account) => [account.name, account.colour])
  ).toEqual([
    ["Everyday", ACCOUNT_COLOURS[0]],
    ["Pension", ACCOUNT_COLOURS[1]],
  ]);
});

test("only as many accounts as there are colours are drawn, keeping the largest", () => {
  const accounts = Array.from({ length: 10 }, (_, index) => ({
    id: index + 1,
    owed: false,
    balances: twelve(index),
    endBalance: index,
  }));

  const drawn = chartAccounts(accounts);
  expect(drawn).toHaveLength(ACCOUNT_COLOURS.length);
  expect(drawn.map((account) => account.id)).not.toContain(1);
  expect(drawn.map((account) => account.id)).not.toContain(2);
});

test("the chart starts at the start of the year and leaves gaps where there's no balance", () => {
  const months = ["2026-04", "2026-05"];
  const rows = chartRows({ months }, [
    { id: 7, startBalance: null, balances: [null, "120.50"] },
  ]);

  expect(rows).toEqual([
    { label: "Start", 7: null },
    { label: "Apr", 7: null },
    { label: "May", 7: 120.5 },
  ]);
});

test("cells are shaded against the year's largest month", () => {
  expect(shade(null, 200)).toBe(0);
  expect(shade("50", 200)).toBe(0.25);
  expect(shade("-10", 200)).toBe(0);
});
