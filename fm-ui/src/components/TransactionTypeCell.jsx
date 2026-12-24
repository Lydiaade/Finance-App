import { useState } from "react";
import { Alert, Button, Form, Modal, Spinner } from "react-bootstrap";
import {
  TRANSACTION_TYPES,
  fetchTypePreviewCount,
  updateTransactionType,
} from "../helpers/transactionTypes";

function labelFor(type) {
  return (
    TRANSACTION_TYPES.find((option) => option.value === type)?.label ?? type
  );
}

function TransactionTypeCell({ transaction, onTypeUpdated }) {
  const { id, type, paid_to } = transaction;
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [pending, setPending] = useState(null); // null | { type, count }

  const persist = async (newType, applyToExisting) => {
    setBusy(true);
    setError("");
    try {
      const response = await updateTransactionType(
        id,
        newType,
        applyToExisting,
      );
      setPending(null);
      onTypeUpdated(id, response.transaction.type, paid_to, applyToExisting);
    } catch (err) {
      setPending(null);
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleChange = async (event) => {
    const newType = event.target.value;
    if (newType === type) return;
    setBusy(true);
    setError("");
    try {
      const count = await fetchTypePreviewCount(id);
      if (count > 0) {
        setBusy(false);
        setPending({ type: newType, count });
      } else {
        await persist(newType, false);
      }
    } catch (err) {
      setBusy(false);
      setError(err.message);
    }
  };

  return (
    <>
      <div className="d-flex align-items-center">
        <Form.Select
          size="sm"
          aria-label={`Type for transaction ${id}`}
          value={type}
          onChange={handleChange}
          disabled={busy || pending !== null}
        >
          {TRANSACTION_TYPES.map((option) => (
            <option value={option.value} key={option.value}>
              {option.label}
            </option>
          ))}
        </Form.Select>
        {busy && (
          <Spinner
            animation="border"
            size="sm"
            className="ms-2"
            role="status"
            aria-label="Saving type change"
          />
        )}
      </div>
      {error && (
        <Alert variant="danger" className="py-1 px-2 mt-1 mb-0">
          {error}
        </Alert>
      )}
      {pending && (
        <Modal
          show
          onHide={() => persist(pending.type, false)}
          aria-labelledby={`type-update-modal-title-${id}`}
        >
          <Modal.Header closeButton>
            <Modal.Title id={`type-update-modal-title-${id}`}>
              Update other transactions?
            </Modal.Title>
          </Modal.Header>
          <Modal.Body>
            {pending.count} other transaction{pending.count === 1 ? "" : "s"}{" "}
            from {paid_to} can also be marked as {labelFor(pending.type)}.
            Future transactions from {paid_to} will be {labelFor(pending.type)}{" "}
            either way.
          </Modal.Body>
          <Modal.Footer>
            <Button
              variant="secondary"
              onClick={() => persist(pending.type, false)}
            >
              Only this one
            </Button>
            <Button
              variant="primary"
              onClick={() => persist(pending.type, true)}
            >
              Update all
            </Button>
          </Modal.Footer>
        </Modal>
      )}
    </>
  );
}

export default TransactionTypeCell;
