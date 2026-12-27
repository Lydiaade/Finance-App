import { useEffect, useState } from "react";
import { Alert, Button, Modal } from "react-bootstrap";
import { Link } from "react-router-dom";
import { BACKEND_URL } from "../config";
import { undoImport } from "../helpers/uploads";

function importedOn(dateTime) {
  if (!dateTime) return "";
  return new Date(dateTime).toLocaleDateString("en-GB", {
    day: "numeric",
    month: "short",
    year: "numeric",
  });
}

// Past imports, newest first. Undoing one deletes the transactions it added, after a confirmation.
function PastImports({ refreshKey, onFix }) {
  const [uploads, setUploads] = useState(null);
  const [error, setError] = useState("");
  const [confirming, setConfirming] = useState(null);
  const [busy, setBusy] = useState(false);
  const [reloadCount, setReloadCount] = useState(0);

  useEffect(() => {
    let ignore = false;
    fetch(`${BACKEND_URL}/uploads`)
      .then((response) => {
        if (!response.ok) throw new Error("Couldn't load past imports.");
        return response.json();
      })
      .then((data) => {
        if (!ignore)
          setUploads(
            [...data].sort((a, b) =>
              (b.uploadedAt ?? "").localeCompare(a.uploadedAt ?? "")
            )
          );
      })
      .catch((err) => {
        if (!ignore) setError(err.message);
      });
    return () => {
      ignore = true;
    };
  }, [refreshKey, reloadCount]);

  const undo = async () => {
    setBusy(true);
    setError("");
    try {
      await undoImport(confirming.id);
      setConfirming(null);
      setReloadCount((count) => count + 1);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <section className="past-imports" aria-labelledby="past-imports-heading">
      <h2 id="past-imports-heading" className="h5">
        Past imports
      </h2>
      {error && <Alert variant="danger">{error}</Alert>}
      {uploads !== null && uploads.length === 0 && (
        <p className="text-muted mb-0">Nothing imported yet.</p>
      )}
      {uploads !== null && uploads.length > 0 && (
        <div className="table-responsive">
          <table className="table past-imports-table">
            <thead>
              <tr>
                <th scope="col">File</th>
                <th scope="col">Account</th>
                <th scope="col">Imported</th>
                <th scope="col" className="text-end">
                  Added
                </th>
                <th scope="col">
                  <span className="visually-hidden">Actions</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {uploads.map((upload) => (
                <tr key={upload.id}>
                  <th scope="row" className="fw-normal">
                    <Link to={`/uploadHistory/${upload.id}`}>
                      {upload.fileName}
                    </Link>
                  </th>
                  <td>{upload.bankAccount?.name}</td>
                  <td>{importedOn(upload.uploadedAt)}</td>
                  <td className="text-end">{upload.successfulTransactions}</td>
                  <td className="text-end text-nowrap">
                    {onFix && (
                      <Button
                        size="sm"
                        variant="outline-primary"
                        className="me-2"
                        aria-label={`Fix columns for ${upload.fileName}`}
                        onClick={() => onFix(upload)}
                      >
                        Fix columns
                      </Button>
                    )}
                    <Button
                      size="sm"
                      variant="outline-danger"
                      aria-label={`Undo ${upload.fileName}`}
                      onClick={() => setConfirming(upload)}
                    >
                      Undo
                    </Button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {confirming && (
        <Modal
          show
          onHide={() => !busy && setConfirming(null)}
          aria-labelledby="undo-import-title"
        >
          <Modal.Header closeButton>
            <Modal.Title id="undo-import-title">
              Undo {confirming.fileName}?
            </Modal.Title>
          </Modal.Header>
          <Modal.Body>
            Its {confirming.successfulTransactions} transaction
            {confirming.successfulTransactions === 1 ? "" : "s"} will be
            deleted, including any segments you&apos;ve given them. This
            can&apos;t be undone, but you can import the file again.
          </Modal.Body>
          <Modal.Footer>
            <Button
              variant="secondary"
              onClick={() => setConfirming(null)}
              disabled={busy}
            >
              Cancel
            </Button>
            <Button variant="danger" onClick={undo} disabled={busy}>
              Undo import
            </Button>
          </Modal.Footer>
        </Modal>
      )}
    </section>
  );
}

export default PastImports;
