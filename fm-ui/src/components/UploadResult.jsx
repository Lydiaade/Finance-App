import { useState } from "react";
import { Button } from "react-bootstrap";
import { BACKEND_URL } from "../config";
import { formatIsoDateForDisplay, formatMoney } from "../helpers/utils";

function UploadResult({ uploadId, duplicates, skippedRows, onImported }) {
  const [rowStatus, setRowStatus] = useState({});

  const setStatus = (rowNumber, status) =>
    setRowStatus((previous) => ({ ...previous, [rowNumber]: status }));

  const importAnyway = async (row) => {
    setStatus(row.rowNumber, "saving");
    try {
      const response = await fetch(
        `${BACKEND_URL}/uploads/upload/${uploadId}/transactions`,
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            date: row.date,
            amount: row.amount,
            category: row.category,
            paid_to: row.paid_to,
            memo: row.memo,
          }),
        }
      );
      if (!response.ok) {
        throw new Error("Import failed");
      }
      const upload = await response.json();
      setStatus(row.rowNumber, "imported");
      onImported(upload);
    } catch (error) {
      setStatus(row.rowNumber, "error");
    }
  };

  const renderAction = (row) => {
    const status = rowStatus[row.rowNumber];
    if (status === "imported") {
      return <span className="text-success">Added</span>;
    }
    return (
      <>
        <Button
          size="sm"
          variant="outline-primary"
          disabled={status === "saving"}
          onClick={() => importAnyway(row)}
        >
          {status === "saving" ? "Adding…" : "Add anyway"}
        </Button>
        {status === "error" && (
          <div className="text-danger small" role="alert">
            Couldn't import this row. Try again.
          </div>
        )}
      </>
    );
  };

  return (
    <div className="import-results">
      {duplicates.length > 0 && (
        <section aria-labelledby="duplicates-heading" className="mb-4">
          <h2 id="duplicates-heading" className="h5">
            Already in your account
          </h2>
          <p className="text-muted">
            These match transactions you already have, so they weren&apos;t
            added. If one is a separate purchase, add it anyway.
          </p>
          <ul className="import-list">
            {duplicates.map((row) => (
              <li key={row.rowNumber}>
                <div>
                  <div className="fw-semibold">{row.paid_to}</div>
                  <div className="text-muted small">
                    {formatIsoDateForDisplay(row.date)},{" "}
                    {formatMoney(row.amount)}
                  </div>
                  {row.reason && (
                    <div className="text-muted small">{row.reason}.</div>
                  )}
                </div>
                <div>{renderAction(row)}</div>
              </li>
            ))}
          </ul>
        </section>
      )}
      {skippedRows.length > 0 && (
        <section aria-labelledby="skipped-heading" className="mb-4">
          <h2 id="skipped-heading" className="h5">
            Skipped rows
          </h2>
          <ul className="import-list">
            {skippedRows.map((row) => (
              <li key={row.rowNumber}>
                <div>
                  <div className="fw-semibold">
                    Row {row.rowNumber} was skipped
                  </div>
                  <div className="text-muted small">
                    {row.reason}. Add it by hand if you need it.
                  </div>
                </div>
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  );
}

export default UploadResult;
