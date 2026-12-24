import { useState } from "react";
import { Button, Table } from "react-bootstrap";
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
        },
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
      return <span className="text-success">Imported</span>;
    }
    return (
      <>
        <Button
          size="sm"
          variant="outline-primary"
          disabled={status === "saving"}
          onClick={() => importAnyway(row)}
        >
          {status === "saving" ? "Importing…" : "Import anyway"}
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
    <div>
      {duplicates.length > 0 && (
        <section aria-labelledby="duplicates-heading" className="mb-4">
          <h5 id="duplicates-heading">Likely duplicates</h5>
          <p>
            These match transactions already saved for this account, so they
            weren't imported. If one is a real separate purchase, import it
            anyway.
          </p>
          <Table striped bordered size="sm" responsive>
            <thead>
              <tr>
                <th>Row</th>
                <th>Date</th>
                <th>Payee</th>
                <th>Memo</th>
                <th>Amount</th>
                <th>Action</th>
              </tr>
            </thead>
            <tbody>
              {duplicates.map((row) => (
                <tr key={row.rowNumber}>
                  <td>{row.rowNumber}</td>
                  <td>{formatIsoDateForDisplay(row.date)}</td>
                  <td>{row.paid_to}</td>
                  <td>{row.memo}</td>
                  <td>{formatMoney(row.amount)}</td>
                  <td>{renderAction(row)}</td>
                </tr>
              ))}
            </tbody>
          </Table>
        </section>
      )}
      {skippedRows.length > 0 && (
        <section aria-labelledby="skipped-heading" className="mb-4">
          <h5 id="skipped-heading">Skipped rows</h5>
          <p>These rows couldn't be read, so they weren't imported.</p>
          <Table striped bordered size="sm" responsive>
            <thead>
              <tr>
                <th>Row</th>
                <th>Reason</th>
              </tr>
            </thead>
            <tbody>
              {skippedRows.map((row) => (
                <tr key={row.rowNumber}>
                  <td>{row.rowNumber}</td>
                  <td>{row.reason}</td>
                </tr>
              ))}
            </tbody>
          </Table>
        </section>
      )}
    </div>
  );
}

export default UploadResult;
