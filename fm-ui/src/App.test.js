import { act, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import App from "./App";
import { thisMonthIso } from "./helpers/budgets";

const emptyMonth = {
  month: thisMonthIso(),
  summary: {
    takeHomePay: 0,
    otherIncome: 0,
    tithe: 0,
    availableIncome: 0,
    spending: 0,
    saved: 0,
    leftOver: 0,
    savingsRate: null,
  },
  groups: [],
  uncategorised: [],
  typeChecks: [],
};

beforeEach(() => {
  global.fetch = jest.fn((url) =>
    Promise.resolve({
      ok: true,
      status: 200,
      json: () => Promise.resolve(url.includes("/dashboard") ? emptyMonth : []),
    })
  );
});

test("the home page is the month screen, with the main menu", async () => {
  await act(async () => {
    render(
      <MemoryRouter initialEntries={["/"]}>
        <App />
      </MemoryRouter>
    );
  });

  expect(screen.getByRole("navigation", { name: "Main" })).toBeInTheDocument();
  expect(screen.getByRole("link", { name: "Overview" })).toHaveAttribute(
    "aria-current",
    "page"
  );
  expect(screen.getByText("Left over this month")).toBeInTheDocument();
  expect(global.fetch).toHaveBeenCalledWith(
    `http://localhost:8080/dashboard?month=${thisMonthIso()}`
  );
});
