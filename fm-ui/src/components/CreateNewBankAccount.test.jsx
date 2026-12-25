import { act, fireEvent, render, screen } from "@testing-library/react";
import CreateNewBankAccount from "./CreateNewBankAccount";

function response(body) {
  return Promise.resolve({
    ok: true,
    status: 201,
    json: () => Promise.resolve(body),
  });
}

beforeEach(() => {
  global.fetch = jest.fn((url, options = {}) =>
    options.method === "POST" ? response(null) : response([])
  );
});

async function renderForm() {
  const view = render(<CreateNewBankAccount />);
  await act(async () => {});
  return view;
}

function balanceInput(container) {
  return container.querySelector('input[name="Current Balance"]');
}

async function submit() {
  await act(async () => {
    fireEvent.submit(
      screen.getByRole("button", { name: "Save" }).closest("form")
    );
  });
}

function postedPayload() {
  const call = global.fetch.mock.calls.find(
    ([, options]) => options?.method === "POST"
  );
  return JSON.parse(call[1].body);
}

test("the balance input accepts pence", async () => {
  const { container } = await renderForm();

  expect(balanceInput(container)).toHaveAttribute("step", "0.01");
});

test("sends the opening balance with its pence", async () => {
  const { container } = await renderForm();

  fireEvent.change(balanceInput(container), { target: { value: "1234.56" } });
  await submit();

  expect(postedPayload().currentBalance).toBe(1234.56);
});

test("sends a negative balance with its pence", async () => {
  const { container } = await renderForm();

  fireEvent.change(balanceInput(container), { target: { value: "-50.05" } });
  await submit();

  expect(postedPayload().currentBalance).toBe(-50.05);
});

test("sends no balance when the field is left empty", async () => {
  await renderForm();

  await submit();

  expect(postedPayload().currentBalance).toBeNull();
});

test("a new account is only the main account when ticked", async () => {
  await renderForm();

  expect(screen.getByLabelText("Main account")).not.toBeChecked();
  await submit();
  expect(postedPayload().isMainAccount).toBe(false);

  global.fetch.mockClear();
  fireEvent.click(screen.getByLabelText("Main account"));
  await submit();
  expect(postedPayload().isMainAccount).toBe(true);
});

test("the chosen bank is sent", async () => {
  global.fetch = jest.fn((url, options = {}) => {
    if (options.method === "POST") return response(null);
    return response(url.endsWith("/banks") ? ["Barclays", "Monzo"] : []);
  });
  const { container } = await renderForm();

  const bank = [...container.querySelectorAll("select")].find((select) =>
    [...select.options].some((option) => option.value === "Monzo")
  );
  fireEvent.change(bank, { target: { value: "Monzo" } });
  expect(bank).toHaveValue("Monzo");
  await submit();

  expect(postedPayload().accountBank).toBe("Monzo");
});
