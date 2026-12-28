import { BACKEND_URL } from "../config";
import { readErrorMessage } from "./api";

// This tax year unless one is given (the year it starts in, e.g. 2026 for 2026/27).
export async function fetchIsaAllowance(taxYear) {
  const query = taxYear ? `?taxYear=${taxYear}` : "";
  const response = await fetch(`${BACKEND_URL}/isa/allowance${query}`);
  if (!response.ok) {
    throw new Error("Couldn't load the ISA allowance.");
  }
  return response.json();
}

// lifetimeLimit left out keeps the Lifetime ISA limit already saved for the year.
export async function saveIsaAllowance(taxYear, amount, lifetimeLimit) {
  const response = await fetch(`${BACKEND_URL}/isa/allowance/${taxYear}`, {
    method: "PUT",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ amount, lifetimeLimit }),
  });
  if (!response.ok) {
    throw new Error(
      await readErrorMessage(
        response,
        "Couldn't save the allowance. Please try again."
      )
    );
  }
  return response.json();
}

// Set aside (bills, holidays) or spread through the month (food).
export async function setSetAside(segmentId, setAside) {
  const response = await fetch(
    `${BACKEND_URL}/segments/segment/${segmentId}/set-aside`,
    {
      method: "PATCH",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ setAside }),
    }
  );
  if (!response.ok) {
    throw new Error(
      await readErrorMessage(
        response,
        "Couldn't change this segment. Please try again."
      )
    );
  }
  return response.json();
}

export async function setCountsTowardsIsa(segmentId, countsTowardsIsa) {
  const response = await fetch(
    `${BACKEND_URL}/segments/segment/${segmentId}/isa`,
    {
      method: "PATCH",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ countsTowardsIsa }),
    }
  );
  if (!response.ok) {
    throw new Error(
      await readErrorMessage(
        response,
        "Couldn't change this segment. Please try again."
      )
    );
  }
  return response.json();
}
