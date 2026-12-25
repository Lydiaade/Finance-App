import { act, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import Import from "./Import";

function response(body) {
  return Promise.resolve({
    ok: true,
    status: 200,
    json: () => Promise.resolve(body),
  });
}

beforeEach(() => {
  global.fetch = jest.fn((url) =>
    response(
      url.endsWith("/accounts")
        ? [
            { id: 1, name: "Everyday" },
            { id: 2, name: "Card" },
          ]
        : []
    )
  );
});

async function renderPage(path) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <Import />
    </MemoryRouter>
  );
  await act(async () => {});
}

test("opened from an account, that account is already chosen", async () => {
  await renderPage("/import?account=2");

  expect(screen.getByLabelText("Account")).toHaveValue("2");
});

test("opened on its own, no account is chosen", async () => {
  await renderPage("/import");

  expect(screen.getByLabelText("Account")).toHaveValue("");
  expect(screen.getByText("Nothing imported yet.")).toBeInTheDocument();
});
