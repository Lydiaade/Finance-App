import { render, screen } from "@testing-library/react";
import AccountsPage from "./Accounts";

function response(body) {
  return Promise.resolve({
    ok: true,
    status: 200,
    json: () => Promise.resolve(body),
  });
}

test("shows a loading message, then one card per account with its calculated balance", async () => {
  global.fetch = jest.fn((url) =>
    url.endsWith("/accounts")
      ? response([{ id: 3, name: "Main", accountType: "CURRENT" }])
      : response({
          openingBalance: 10,
          openingBalanceDate: "2026-02-01",
          currentBalance: 25,
        })
  );

  render(<AccountsPage />);

  expect(screen.getByText("Loading accounts…")).toBeInTheDocument();
  expect(
    await screen.findByText("Current Balance: £25.00")
  ).toBeInTheDocument();
  expect(global.fetch).toHaveBeenCalledWith(
    "http://localhost:8080/accounts/account/3/balance"
  );
  expect(global.fetch).not.toHaveBeenCalledWith(
    expect.stringContaining("undefined")
  );
});

test("shows the empty message when there are no accounts", async () => {
  global.fetch = jest.fn(() => response([]));

  render(<AccountsPage />);

  expect(
    await screen.findByText("You currently have no existing accounts")
  ).toBeInTheDocument();
});
