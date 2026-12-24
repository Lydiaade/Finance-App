// Our endpoints write a readable plain-text reason only for 400 and 404. Any other status falls
// back to the generic message rather than showing an unknown error body.
export async function readErrorMessage(response, genericMessage) {
  if (response.status !== 400 && response.status !== 404) {
    return genericMessage;
  }
  try {
    const reason = (await response.text()).trim();
    return reason || genericMessage;
  } catch (readError) {
    return genericMessage;
  }
}
