import { act, fireEvent, render, screen, waitFor } from "@testing-library/react";
import PayeeRules from "./PayeeRules";

const segments = [
  { id: 1, name: "Supermarket" },
  { id: 2, name: "Car" },
];

function jsonResponse(status, body) {
  return Promise.resolve({
    status,
    ok: status >= 200 && status < 300,
    json: () => Promise.resolve(body),
    text: () => Promise.resolve(typeof body === "string" ? body : ""),
  });
}

function setupFetchMock({ rules = [], matches = 0, create, remove } = {}) {
  const posts = [];
  global.fetch = jest.fn((url, options = {}) => {
    if (url.includes("/payee-rules/preview")) {
      return jsonResponse(200, { matchingUncategorisedCount: matches });
    }
    if (options.method === "POST") {
      const body = JSON.parse(options.body);
      posts.push(body);
      return create
        ? create(body)
        : jsonResponse(201, { rule: { id: 50, pattern: body.pattern, segment: body.segment }, updatedTransactionCount: body.applyToUncategorised ? matches : 0 });
    }
    if (options.method === "DELETE") {
      return remove ? remove(url) : jsonResponse(204, null);
    }
    return jsonResponse(200, rules);
  });
  return posts;
}

async function renderRules() {
  await act(async () => {
    render(<PayeeRules segments={segments} />);
  });
}

async function fillRule(pattern, segment) {
  await act(async () => {
    fireEvent.change(screen.getByLabelText("Payee contains"), { target: { value: pattern } });
    fireEvent.change(screen.getByLabelText("Segment"), { target: { value: segment } });
  });
}

async function addRule() {
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Add rule" }));
  });
}

test("lists existing rules", async () => {
  setupFetchMock({ rules: [{ id: 5, pattern: "ASDA", segment: "Supermarket" }] });

  await renderRules();

  expect(screen.getByRole("cell", { name: "ASDA" })).toBeInTheDocument();
  expect(screen.getByRole("cell", { name: "Supermarket" })).toBeInTheDocument();
});

test("offers to categorise matching uncategorised transactions and does so by default", async () => {
  const posts = setupFetchMock({ matches: 4 });
  await renderRules();

  await fillRule("ASDA", "Supermarket");
  expect(await screen.findByLabelText(/Also give this segment to 4 uncategorised transactions/)).toBeChecked();
  await addRule();

  expect(posts).toEqual([{ pattern: "ASDA", segment: "Supermarket", applyToUncategorised: true }]);
  expect(screen.getByText("Rule saved. 4 uncategorised transactions moved to Supermarket.")).toBeInTheDocument();
  expect(screen.getByRole("cell", { name: "ASDA" })).toBeInTheDocument();
});

test("unticking the box saves the rule without touching existing transactions", async () => {
  const posts = setupFetchMock({ matches: 2 });
  await renderRules();

  await fillRule("ASDA", "Supermarket");
  fireEvent.click(await screen.findByLabelText(/Also give this segment/));
  await addRule();

  expect(posts[0].applyToUncategorised).toBe(false);
  expect(screen.getByText("Rule saved.")).toBeInTheDocument();
});

test("does not check matches until at least 3 characters are typed", async () => {
  setupFetchMock({ matches: 2 });
  await renderRules();

  await fillRule("AS", "Supermarket");
  await new Promise((resolve) => setTimeout(resolve, 400));

  expect(global.fetch).not.toHaveBeenCalledWith(expect.stringContaining("/preview"));
});

test("asks for a pattern and segment before saving", async () => {
  const posts = setupFetchMock();
  await renderRules();

  await fillRule("AS", "");
  await addRule();

  expect(screen.getByText("Enter at least 3 characters and choose a segment.")).toBeInTheDocument();
  expect(posts).toHaveLength(0);
});

test("shows the server's reason when saving fails", async () => {
  setupFetchMock({ create: () => jsonResponse(400, "Choose an existing segment") });
  await renderRules();

  await fillRule("ASDA", "Car");
  await addRule();

  expect(screen.getByText("Choose an existing segment")).toBeInTheDocument();
});

test("reloads the rules when a segment is renamed, since the rename changes them too", async () => {
  let rules = [{ id: 5, pattern: "ASDA", segment: "Supermarket" }];
  global.fetch = jest.fn(() => jsonResponse(200, rules));
  let rerender;
  await act(async () => {
    ({ rerender } = render(<PayeeRules segments={segments} />));
  });
  expect(screen.getByRole("cell", { name: "Supermarket" })).toBeInTheDocument();

  rules = [{ id: 5, pattern: "ASDA", segment: "Groceries" }];
  await act(async () => {
    rerender(<PayeeRules segments={[{ id: 1, name: "Groceries" }, segments[1]]} />);
  });

  expect(screen.getByRole("cell", { name: "Groceries" })).toBeInTheDocument();
});

test("the apply box is ticked again for the next rule", async () => {
  setupFetchMock({ matches: 2 });
  await renderRules();

  await fillRule("ASDA", "Supermarket");
  fireEvent.click(await screen.findByLabelText(/Also give this segment/));
  await addRule();
  await fillRule("TESCO", "Supermarket");

  expect(await screen.findByLabelText(/Also give this segment/)).toBeChecked();
});

test("a rule can be deleted", async () => {
  setupFetchMock({ rules: [{ id: 5, pattern: "ASDA", segment: "Supermarket" }] });
  await renderRules();

  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Delete rule for ASDA" }));
  });

  await waitFor(() => expect(screen.queryByRole("cell", { name: "ASDA" })).not.toBeInTheDocument());
  expect(global.fetch).toHaveBeenCalledWith("http://localhost:8080/payee-rules/5", { method: "DELETE" });
});
