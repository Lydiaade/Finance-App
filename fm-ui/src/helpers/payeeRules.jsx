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

export async function createPayeeRule(pattern, segment, applyToUncategorised) {
  const response = await fetch(`${BACKEND_URL}/payee-rules`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ pattern, segment, applyToUncategorised }),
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

export async function updatePayeeRule(id, pattern, segment) {
  const response = await fetch(`${BACKEND_URL}/payee-rules/${id}`, {
    method: "PATCH",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ pattern, segment }),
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
