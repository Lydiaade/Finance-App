import { BACKEND_URL } from "../config";
import { readErrorMessage } from "./api";

// Deletes an import and the transactions it added.
export async function undoImport(uploadId) {
  const response = await fetch(`${BACKEND_URL}/uploads/upload/${uploadId}`, {
    method: "DELETE",
  });
  if (!response.ok) {
    throw new Error(
      await readErrorMessage(
        response,
        "Couldn't undo this import. Please try again."
      )
    );
  }
}
