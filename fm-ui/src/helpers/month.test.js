import {
  availableBudget,
  barParts,
  budgetTotal,
  hasBudgets,
  leftOf,
  moneyIn,
  sortLines,
  spendingLines,
  leftToSpend,
  onCourseOver,
} from "./month";

const summary = {
  takeHomePay: 2500,
  otherIncome: 40,
  tithe: 250,
  availableIncome: 2290,
  spending: 576.6,
  saved: 500,
  leftOver: 1213.4,
  savingsRate: 0.2,
};

test("money in is take-home pay plus other income", () => {
  expect(moneyIn(summary)).toBe(2540);
});

test("the four amounts add up to the money that came in, and the bar shares out all of it", () => {
  const parts = barParts(summary);

  expect(parts.map((part) => part.key)).toEqual([
    "tithe",
    "spent",
    "saved",
    "leftOver",
  ]);
  expect(parts.reduce((sum, part) => sum + part.amount, 0)).toBeCloseTo(
    moneyIn(summary),
    6
  );
  expect(parts.reduce((sum, part) => sum + part.percent, 0)).toBeCloseTo(
    100,
    6
  );
  expect(parts[0].percent).toBeCloseTo((250 / 2540) * 100, 6);
});

test("when more went out than came in, the bar shows only what went out, scaled to it", () => {
  const overspent = { ...summary, spending: 2000, saved: 500, leftOver: -210 };

  const parts = barParts(overspent);

  expect(parts.map((part) => part.key)).toEqual(["tithe", "spent", "saved"]);
  expect(parts.reduce((sum, part) => sum + part.percent, 0)).toBeCloseTo(
    100,
    6
  );
  expect(parts[1].percent).toBeCloseTo((2000 / 2750) * 100, 6);
});

test("negative amounts, such as refunds bigger than spending, take no room in the bar", () => {
  const parts = barParts({ ...summary, spending: -20, leftOver: 1810 });

  expect(parts.find((part) => part.key === "spent").percent).toBe(0);
  expect(parts.reduce((sum, part) => sum + part.percent, 0)).toBeCloseTo(
    100,
    6
  );
});

test("a month with nothing in or out has an empty bar", () => {
  const empty = {
    takeHomePay: 0,
    otherIncome: 0,
    tithe: 0,
    spending: 0,
    saved: 0,
    leftOver: 0,
    savingsRate: null,
  };

  expect(barParts(empty).every((part) => part.percent === 0)).toBe(true);
});

const groups = [
  {
    groupName: "Giving",
    segments: [
      {
        segmentId: 1,
        segmentName: "Tithe",
        role: "GIVING",
        actual: 250,
        budget: 250,
        carriedOver: 0,
      },
    ],
  },
  {
    groupName: "Essentials",
    segments: [
      {
        segmentId: 2,
        segmentName: "Supermarket",
        role: "SPENDING",
        actual: 186.4,
        budget: 220,
        carriedOver: 0,
      },
      {
        segmentId: 3,
        segmentName: "Transport",
        role: "SPENDING",
        actual: 142.1,
        budget: 100,
        carriedOver: 60,
      },
    ],
  },
  {
    groupName: "Other",
    segments: [
      {
        segmentId: 4,
        segmentName: "Repayments from others",
        role: "REPAYMENT",
        actual: -50,
        budget: null,
        carriedOver: 0,
      },
    ],
  },
  {
    groupName: "Savings",
    segments: [
      {
        segmentId: 5,
        segmentName: "Savings",
        role: "SAVINGS",
        actual: 500,
        budget: 500,
        carriedOver: 0,
      },
    ],
  },
  {
    groupName: "Ungrouped",
    segments: [
      {
        segmentId: null,
        segmentName: "Other income",
        role: null,
        actual: -12,
        budget: null,
        carriedOver: 0,
      },
      {
        segmentId: null,
        segmentName: "Uncategorised",
        role: null,
        actual: 26.6,
        budget: null,
        carriedOver: 0,
      },
    ],
  },
];

test("spending lines leave out tithe and savings, and add up to total spending", () => {
  const lines = spendingLines(groups);

  expect(lines.map((line) => line.segmentName)).toEqual([
    "Supermarket",
    "Transport",
    "Repayments from others",
    "Other income",
    "Uncategorised",
  ]);
  expect(lines.reduce((sum, line) => sum + line.actual, 0)).toBeCloseTo(
    186.4 + 142.1 - 50 - 12 + 26.6,
    6
  );
});

test("the budget available includes carry-over", () => {
  const transport = groups[1].segments[1];

  expect(availableBudget(transport)).toBe(160);
  expect(leftOf(transport)).toBeCloseTo(17.9, 6);
  expect(availableBudget(groups[2].segments[0])).toBeNull();
});

test("overspent lines come first, then by how much is used, then unbudgeted, with Uncategorised last", () => {
  const lines = [
    {
      segmentId: 1,
      segmentName: "Holidays",
      actual: 0,
      budget: 100,
      carriedOver: 0,
    },
    {
      segmentId: null,
      segmentName: "Uncategorised",
      actual: 26.6,
      budget: null,
      carriedOver: 0,
    },
    {
      segmentId: 2,
      segmentName: "Bills",
      actual: 44,
      budget: 50,
      carriedOver: 0,
    },
    {
      segmentId: 3,
      segmentName: "Shopping",
      actual: 118.5,
      budget: 100,
      carriedOver: 0,
    },
    {
      segmentId: 4,
      segmentName: "Dog",
      actual: 30,
      budget: null,
      carriedOver: 0,
    },
    {
      segmentId: 5,
      segmentName: "Eating out",
      actual: 200,
      budget: 100,
      carriedOver: 0,
    },
  ];

  expect(sortLines(lines).map((line) => line.segmentName)).toEqual([
    "Eating out",
    "Shopping",
    "Bills",
    "Holidays",
    "Dog",
    "Uncategorised",
  ]);
});

test("the budget total counts each budgeted line once, with carry-over", () => {
  const lines = spendingLines(groups);

  expect(budgetTotal(lines)).toBe(220 + 160);
  expect(hasBudgets(lines)).toBe(true);
  expect(hasBudgets([groups[2].segments[0]])).toBe(false);
});

// The month screen design: Left column £190.00, £26.60 spent without a budget, and Holidays (£100)
// and Bills (£6) set aside, leaving £57.40 to spend.
const designLines = [
  {
    segmentName: "Shopping and leisure",
    actual: 118.5,
    budget: 100,
    carriedOver: 0,
    setAside: false,
  },
  {
    segmentName: "Transport",
    actual: 142.1,
    budget: 160,
    carriedOver: 0,
    setAside: false,
  },
  {
    segmentName: "Bills",
    actual: 44,
    budget: 50,
    carriedOver: 0,
    setAside: true,
  },
  {
    segmentName: "Food",
    actual: 186.4,
    budget: 220,
    carriedOver: 0,
    setAside: false,
  },
  {
    segmentName: "Personal care",
    actual: 35,
    budget: 60,
    carriedOver: 0,
    setAside: false,
  },
  {
    segmentName: "Home and learning",
    actual: 24,
    budget: 50,
    carriedOver: 0,
    setAside: false,
  },
  {
    segmentName: "Holidays",
    actual: 0,
    budget: 100,
    carriedOver: 0,
    setAside: true,
  },
  {
    segmentName: "Uncategorised",
    segmentId: null,
    actual: 26.6,
    budget: null,
    carriedOver: 0,
    setAside: false,
  },
];

test("left to spend is the Left column without set aside budgets, minus spending with no budget", () => {
  const left = leftToSpend(designLines, "2026-12", "2026-12-20");

  expect(left.total).toBe(57.4);
  expect(left.inBudgets).toBe(163.4);
  expect(left.setAside).toEqual([
    { name: "Bills", left: 6 },
    { name: "Holidays", left: 100 },
  ]);
  expect(left.daysLeft).toBe(11);
  expect(left.perDay).toBeCloseTo(5.22, 2);
});

test("left to spend counts money carried over, and the whole month if nothing's imported yet", () => {
  const lines = [
    {
      segmentName: "Food",
      actual: 50,
      budget: 200,
      carriedOver: 25,
      setAside: false,
    },
  ];

  const left = leftToSpend(lines, "2026-12", "2026-11-28");

  expect(left.total).toBe(175);
  expect(left.daysLeft).toBe(31);
});

test("a spread budget is on course to go over from spending so far by today", () => {
  const transport = designLines[1];

  expect(Math.round(onCourseOver(transport, 20, 31))).toBe(60);
  expect(onCourseOver(designLines[4], 20, 31)).toBeNull();
  expect(onCourseOver(designLines[2], 20, 31)).toBeNull();
  expect(onCourseOver(designLines[0], 20, 31)).toBeNull();
});
