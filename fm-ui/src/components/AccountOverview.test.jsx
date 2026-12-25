import { render, screen } from "@testing-library/react";
import AccountOverview from "./AccountOverview";

const account = { id: 7, name: "Current Account", accountType: "CURRENT" };

function response(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
  });
}

test("shows the calculated balance and the opening balance it started from", async () => {
  global.fetch = jest.fn(() =>
    response(200, {
      openingBalance: 3000,
      openingBalanceDate: "2026-01-01",
      currentBalance: 6000,
    })
  );

  render(<AccountOverview account={account} />);

  expect(screen.getByText("Current Balance: loading…")).toBeInTheDocument();
  expect(await screen.findByText("Current Balance: £6,000.00")).toBeInTheDocument();
  expect(screen.getByText("Opening balance: £3,000.00 on 01/01/2026")).toBeInTheDocument();
  expect(global.fetch).toHaveBeenCalledWith("http://localhost:8080/accounts/account/7/balance");
});

test("shows the balance as unavailable when the request fails", async () => {
  global.fetch = jest.fn(() => response(404, "This account does not exist"));

  render(<AccountOverview account={account} />);

  expect(await screen.findByText("Current Balance: unavailable")).toBeInTheDocument();
});

test("shows the balance as unavailable when the backend is unreachable", async () => {
  global.fetch = jest.fn(() => Promise.reject(new Error("network down")));

  render(<AccountOverview account={account} />);

  expect(await screen.findByText("Current Balance: unavailable")).toBeInTheDocument();
});
