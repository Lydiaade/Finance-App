import { render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import App from "./App";

beforeEach(() => {
  global.fetch = jest.fn(() =>
    Promise.resolve({
      ok: true,
      status: 200,
      text: () => Promise.resolve("Finance Manager is running"),
      json: () => Promise.resolve([]),
    })
  );
});

test("renders the home page inside a router", async () => {
  render(
    <MemoryRouter initialEntries={["/"]}>
      <App />
    </MemoryRouter>
  );
  expect(
    screen.getByRole("heading", { name: /Finance Manager/i, level: 1 })
  ).toBeInTheDocument();
  expect(await screen.findByText("Finance Manager is running")).toBeInTheDocument();
  await waitFor(() => expect(global.fetch).toHaveBeenCalledTimes(3));
});
