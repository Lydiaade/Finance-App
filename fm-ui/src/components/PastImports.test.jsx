import { act, fireEvent, render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import PastImports from "./PastImports";

const older = {
  id: 1,
  fileName: "november.csv",
  uploadedAt: "2026-11-30T09:00:00",
  successfulTransactions: 1,
  bankAccount: { id: 4, name: "Everyday account" },
};
const newer = {
  id: 2,
  fileName: "december.csv",
  uploadedAt: "2026-12-24T09:00:00",
  successfulTransactions: 38,
  bankAccount: { id: 4, name: "Everyday account" },
};

function response(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
    text: () => Promise.resolve(typeof body === "string" ? body : ""),
  });
}

function mockFetch({ uploads, deleteStatus = 200 }) {
  let current = uploads;
  global.fetch = jest.fn((url, options = {}) => {
    if (url.endsWith("/uploads")) return response(200, current);
    if (options.method === "DELETE") {
      if (deleteStatus === 200) {
        const id = Number(url.split("/").pop());
        current = current.filter((upload) => upload.id !== id);
      }
      return response(deleteStatus, "");
    }
    throw new Error(`Unexpected request ${url}`);
  });
}

function renderPastImports() {
  return render(
    <MemoryRouter>
      <PastImports refreshKey={0} />
    </MemoryRouter>
  );
}

test("lists past imports newest first with a link to each", async () => {
  mockFetch({ uploads: [older, newer] });
  renderPastImports();

  const links = await screen.findAllByRole("link");
  expect(links.map((link) => link.textContent)).toEqual([
    "december.csv",
    "november.csv",
  ]);
  expect(links[0]).toHaveAttribute("href", "/uploadHistory/2");
  expect(screen.getByText("24 Dec 2026")).toBeInTheDocument();
  expect(screen.getByText("38")).toBeInTheDocument();
});

test("says so when nothing has been imported", async () => {
  mockFetch({ uploads: [] });
  renderPastImports();

  expect(await screen.findByText("Nothing imported yet.")).toBeInTheDocument();
});

test("Undo asks first, and Cancel deletes nothing", async () => {
  mockFetch({ uploads: [newer] });
  renderPastImports();

  fireEvent.click(
    await screen.findByRole("button", { name: "Undo december.csv" })
  );
  const dialog = screen.getByRole("dialog");
  expect(
    within(dialog).getByText(/Its 38 transactions will be deleted/)
  ).toBeInTheDocument();
  fireEvent.click(within(dialog).getByRole("button", { name: "Cancel" }));

  expect(global.fetch).not.toHaveBeenCalledWith(
    expect.anything(),
    expect.objectContaining({ method: "DELETE" })
  );
  expect(screen.getByText("december.csv")).toBeInTheDocument();
});

test("confirming Undo deletes the import and refreshes the list", async () => {
  mockFetch({ uploads: [older, newer] });
  renderPastImports();

  fireEvent.click(
    await screen.findByRole("button", { name: "Undo november.csv" })
  );
  expect(
    screen.getByText(/Its 1 transaction will be deleted/)
  ).toBeInTheDocument();
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Undo import" }));
  });

  expect(global.fetch).toHaveBeenCalledWith(
    expect.stringMatching(/\/uploads\/upload\/1$/),
    { method: "DELETE" }
  );
  expect(await screen.findByText("december.csv")).toBeInTheDocument();
  expect(screen.queryByText("november.csv")).not.toBeInTheDocument();
});

test("a failed Undo keeps the import and shows why", async () => {
  mockFetch({ uploads: [newer], deleteStatus: 500 });
  renderPastImports();

  fireEvent.click(
    await screen.findByRole("button", { name: "Undo december.csv" })
  );
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Undo import" }));
  });

  expect(
    await screen.findByText("Couldn't undo this import. Please try again.")
  ).toBeInTheDocument();
  expect(screen.getByText("december.csv")).toBeInTheDocument();
});

test("an import without a date still lists, after the dated ones", async () => {
  mockFetch({ uploads: [{ ...older, uploadedAt: null }, newer] });
  renderPastImports();

  const links = await screen.findAllByRole("link");
  expect(links.map((link) => link.textContent)).toEqual([
    "december.csv",
    "november.csv",
  ]);
});
