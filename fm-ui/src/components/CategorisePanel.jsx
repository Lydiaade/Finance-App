import { useEffect, useState } from "react";
import { Button, Form } from "react-bootstrap";
import { BACKEND_URL } from "../config";
import { activeSegments } from "../helpers/segments";
import { updateTransactionSegment } from "../helpers/transactionSegments";
import { updateTransactionType } from "../helpers/transactionTypes";
import { formatIsoDateForDisplay, formatMoney } from "../helpers/utils";

function shortDate(isoDate) {
  const [year, month, day] = isoDate.split("-").map(Number);
  return new Date(year, month - 1, day).toLocaleDateString("en-GB", {
    day: "numeric",
    month: "short",
  });
}

function segmentGroups(segments) {
  const groups = new Map();
  for (const segment of segments) {
    const name = segment.group?.name ?? "Other segments";
    const position = segment.group?.position ?? Number.MAX_SAFE_INTEGER;
    if (!groups.has(name)) groups.set(name, { name, position, segments: [] });
    groups.get(name).segments.push(segment);
  }
  return [...groups.values()]
    .sort((a, b) => a.position - b.position)
    .map((group) => ({
      ...group,
      segments: group.segments.sort((a, b) => a.name.localeCompare(b.name)),
    }));
}

function Payment({ transaction, children }) {
  return (
    <li className="categorise-item">
      <div className="d-flex justify-content-between gap-2 fw-semibold">
        <span>{transaction.paid_to}</span>
        <span>{formatMoney(Math.abs(Number(transaction.amount)))}</span>
      </div>
      <div
        className="categorise-meta"
        title={formatIsoDateForDisplay(transaction.date)}
      >
        {shortDate(transaction.date)}, {transaction.accountName}
        {Number(transaction.amount) > 0 && ", money in"}
      </div>
      {children}
    </li>
  );
}

const SHOWN_AT_FIRST = 5;

function ShowAll({ total, shown, onShowAll, label }) {
  if (total <= shown) return null;
  return (
    <button
      type="button"
      className="btn btn-link categorise-show-all"
      onClick={onShowAll}
    >
      Show all {total} {label}
    </button>
  );
}

// Payments to categorise and transfers to check, both updating the month as you go.
function CategorisePanel({ uncategorised, typeChecks, onChanged }) {
  const [segments, setSegments] = useState([]);
  const [busyId, setBusyId] = useState(null);
  const [error, setError] = useState("");
  const [open, setOpen] = useState(false);
  const [showAllPayments, setShowAllPayments] = useState(false);
  const [showAllTransfers, setShowAllTransfers] = useState(false);

  useEffect(() => {
    fetch(`${BACKEND_URL}/segments`)
      .then((response) => response.json())
      .then((data) =>
        setSegments(Array.isArray(data) ? activeSegments(data) : [])
      )
      .catch(() => setError("Couldn't load segments."));
  }, []);

  const save = async (transactionId, action) => {
    setBusyId(transactionId);
    setError("");
    try {
      await action();
      onChanged();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusyId(null);
    }
  };

  const total = uncategorised.length + typeChecks.length;
  if (total === 0) {
    return (
      <section
        className="month-card month-attention month-attention-done"
        aria-label="Payments to categorise"
      >
        <p className="mb-0">Every payment this month is categorised.</p>
      </section>
    );
  }

  return (
    <section
      className="month-card month-attention"
      aria-labelledby="categorise-heading"
    >
      <button
        type="button"
        className="categorise-toggle d-md-none"
        aria-expanded={open}
        aria-controls="categorise-body"
        onClick={() => setOpen(!open)}
      >
        {total} payment{total === 1 ? "" : "s"} to check
        <span aria-hidden="true">{open ? "⌃" : "›"}</span>
      </button>
      <div
        id="categorise-body"
        className={open ? "d-block" : "d-none d-md-block"}
      >
        {uncategorised.length > 0 && (
          <>
            <h2 id="categorise-heading" className="h5 mb-1">
              {uncategorised.length} to categorise
            </h2>
            <p className="categorise-meta">Totals update as you choose.</p>
            <ul className="categorise-list">
              {(showAllPayments
                ? uncategorised
                : uncategorised.slice(0, SHOWN_AT_FIRST)
              ).map((transaction) => (
                <Payment key={transaction.id} transaction={transaction}>
                  <Form.Select
                    aria-label={`Segment for ${
                      transaction.paid_to
                    } on ${formatIsoDateForDisplay(transaction.date)}`}
                    value=""
                    disabled={busyId === transaction.id}
                    onChange={(event) =>
                      save(transaction.id, () =>
                        updateTransactionSegment(
                          transaction.id,
                          event.target.value,
                          false
                        )
                      )
                    }
                  >
                    <option value="">Choose a segment</option>
                    {segmentGroups(segments).map((group) => (
                      <optgroup key={group.name} label={group.name}>
                        {group.segments.map((segment) => (
                          <option key={segment.id} value={segment.name}>
                            {segment.name}
                          </option>
                        ))}
                      </optgroup>
                    ))}
                  </Form.Select>
                </Payment>
              ))}
            </ul>
            {!showAllPayments && (
              <ShowAll
                total={uncategorised.length}
                shown={SHOWN_AT_FIRST}
                label="to categorise"
                onShowAll={() => setShowAllPayments(true)}
              />
            )}
          </>
        )}
        {typeChecks.length > 0 && (
          <>
            <h2
              id={uncategorised.length > 0 ? undefined : "categorise-heading"}
              className="h5 mb-1"
            >
              Check these are transfers
            </h2>
            <p className="categorise-meta">
              Savings moves and card payments only count correctly as transfers.
            </p>
            <ul className="categorise-list">
              {(showAllTransfers
                ? typeChecks
                : typeChecks.slice(0, SHOWN_AT_FIRST)
              ).map((transaction) => (
                <Payment key={transaction.id} transaction={transaction}>
                  <div className="categorise-meta">{transaction.segment}</div>
                  <Button
                    variant="outline-primary"
                    size="sm"
                    disabled={busyId === transaction.id}
                    onClick={() =>
                      save(transaction.id, () =>
                        updateTransactionType(transaction.id, "TRANSFER", false)
                      )
                    }
                  >
                    Mark as transfer
                  </Button>
                </Payment>
              ))}
            </ul>
            {!showAllTransfers && (
              <ShowAll
                total={typeChecks.length}
                shown={SHOWN_AT_FIRST}
                label="to check"
                onShowAll={() => setShowAllTransfers(true)}
              />
            )}
          </>
        )}
        {error && (
          <p className="text-danger mb-0" role="alert">
            {error}
          </p>
        )}
      </div>
    </section>
  );
}

export default CategorisePanel;
