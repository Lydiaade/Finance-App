import { render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import NavigationBar from "./Navbar";

function renderAt(path) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <NavigationBar />
    </MemoryRouter>
  );
  return screen.getByRole("navigation", { name: "Main" });
}

function activeItem(nav) {
  return within(nav).getAllByRole("link").filter((link) => link.getAttribute("aria-current") === "page");
}

test("shows the sections and the app name", () => {
  const nav = renderAt("/month");

  expect(within(nav).getByRole("link", { name: "Finance Manager" })).toHaveAttribute("href", "/");
  expect(within(nav).getByRole("link", { name: "Overview" })).toHaveAttribute("href", "/");
  expect(within(nav).getByRole("link", { name: "Transactions" })).toHaveAttribute("href", "/transactions");
  expect(within(nav).getByRole("link", { name: "Accounts" })).toHaveAttribute("href", "/accounts");
  expect(within(nav).getByRole("link", { name: "Settings" })).toHaveAttribute("href", "/segments");
  expect(within(nav).getByRole("link", { name: "Help" })).toHaveAttribute("href", "/help");
});

test.each([
  ["/month", "Overview"],
  ["/", "Overview"],
  ["/budgets", "Overview"],
  ["/year", "Overview"],
  ["/transactions", "Transactions"],
  ["/import", "Transactions"],
  ["/uploadHistory", "Transactions"],
  ["/uploadHistory/4", "Transactions"],
  ["/uploadTransactions", "Transactions"],
  ["/addTransaction", "Transactions"],
  ["/accounts", "Accounts"],
  ["/accounts/new", "Accounts"],
  ["/accounts/3", "Accounts"],
  ["/accounts/3/edit", "Accounts"],
  ["/account", "Accounts"],
  ["/12/transactions", "Accounts"],
  ["/12/edit", "Accounts"],
  ["/segments", "Settings"],
  ["/segments/3/merge", "Settings"],
  ["/payee-rules", "Settings"],
  ["/help", "Help"],
])("on %s, %s is the current section", (path, section) => {
  const nav = renderAt(path);

  const active = activeItem(nav);
  expect(active).toHaveLength(1);
  expect(active[0]).toHaveTextContent(section);
  expect(active[0]).toHaveClass("active");
});

test("no section is marked current on an unknown page", () => {
  const nav = renderAt("/nowhere");

  expect(activeItem(nav)).toHaveLength(0);
});
