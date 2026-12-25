import { BACKEND_URL } from "../config";
import { readErrorMessage } from "./api";

export async function fetchPayeeRules() {
  const response = await fetch(`${BACKEND_URL}/payee-rules`);
  if (!response.ok) {
    throw new Error("Couldn't load payee rules.");
  }
  return response.json();
}

export async function previewPayeeRule(pattern) {
  const response = await fetch(
    `${BACKEND_URL}/payee-rules/preview?pattern=${encodeURIComponent(pattern)}`
  );
  if (!response.ok) {
    throw new Error(
      await readErrorMessage(response, "Couldn't check matching transactions.")
    );
  }
  const data = await response.json();
  return data.matchingUncategorisedCount;
}

// A choice starting "move:" is one of your accounts, so the payee's payments become moves to it.
function target(choice) {
  return choice.startsWith("move:")
    ? { segment: null, transferAccountId: Number(choice.slice(5)) }
    : { segment: choice, transferAccountId: null };
}

export async function createPayeeRule(pattern, choice, applyToUncategorised) {
  const response = await fetch(`${BACKEND_URL}/payee-rules`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ pattern, ...target(choice), applyToUncategorised }),
  });
  if (!response.ok) {
    throw new Error(
      await readErrorMessage(
        response,
        "Couldn't save the rule. Please try again."
      )
    );
  }
  return response.json();
}

export async function deletePayeeRule(id) {
  const response = await fetch(`${BACKEND_URL}/payee-rules/${id}`, {
    method: "DELETE",
  });
  if (!response.ok) {
    throw new Error(
      await readErrorMessage(
        response,
        "Couldn't delete the rule. Please try again."
      )
    );
  }
}

export async function updatePayeeRule(id, pattern, choice) {
  const response = await fetch(`${BACKEND_URL}/payee-rules/${id}`, {
    method: "PATCH",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ pattern, ...target(choice) }),
  });
  if (!response.ok) {
    throw new Error(
      await readErrorMessage(
        response,
        "Couldn't save the rule. Please try again."
      )
    );
  }
  return response.json();
}
