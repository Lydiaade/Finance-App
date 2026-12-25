import { useEffect, useState } from "react";
import { Alert, Button, Spinner } from "react-bootstrap";
import { fetchDifferences, fetchPayees } from "../helpers/dashboard";
import { formatMoney } from "../helpers/utils";

const PAYEES_SHOWN = 2;

function ordinal(day) {
  const suffix =
    day % 10 === 1 && day !== 11
      ? "st"
      : day % 10 === 2 && day !== 12
      ? "nd"
      : day % 10 === 3 && day !== 13
      ? "rd"
      : "th";
  return `${day}${suffix}`;
}

function Payees({ month, segment }) {
  const [payees, setPayees] = useState(null);
  const [error, setError] = useState("");

  useEffect(() => {
    fetchPayees(month, segment)
      .then(setPayees)
      .catch((err) => setError(err.message));
  }, [month, segment]);

  if (error)
    return (
      <Alert variant="warning" className="mb-0">
        {error}
      </Alert>
    );
  if (payees === null)
    return (
      <Spinner
        animation="border"
        size="sm"
        role="status"
        aria-label="Loading payees"
      />
    );
  const shown = payees.slice(0, PAYEES_SHOWN);
  const others = payees
    .slice(PAYEES_SHOWN)
    .reduce((sum, payee) => sum + Number(payee.amount), 0);
  return (
    <div className="where-it-went">
      <div className="text-muted small mb-1">Where it went</div>
      <dl className="mb-0">
        {shown.map((payee) => (
          <div
            key={payee.payee}
            className="d-flex justify-content-between py-1"
          >
            <dt className="fw-normal">{payee.payee}</dt>
            <dd className="mb-0">{formatMoney(payee.amount)}</dd>
          </div>
        ))}
        {payees.length > PAYEES_SHOWN && (
          <div className="d-flex justify-content-between py-1">
            <dt className="fw-normal">Other payees</dt>
            <dd className="mb-0">{formatMoney(others)}</dd>
          </div>
        )}
      </dl>
    </div>
  );
}

// "What's different": each segment against its usual spending by the same day, biggest change
// first. Choosing one shows who was paid.
function MonthDifferences({ month }) {
  const [differences, setDifferences] = useState(null);
  const [open, setOpen] = useState(null);
  const [error, setError] = useState("");

  useEffect(() => {
    setDifferences(null);
    setOpen(null);
    fetchDifferences(month)
      .then(setDifferences)
      .catch((err) => setError(err.message));
  }, [month]);

  if (error) return <Alert variant="warning">{error}</Alert>;
  if (
    !differences ||
    !Array.isArray(differences.segments) ||
    differences.throughDay === 0
  ) {
    return null;
  }

  const changed = differences.segments.filter(
    (line) => Math.abs(Number(line.difference)) >= 0.5
  );
  const same = differences.segments.filter(
    (line) => Math.abs(Number(line.difference)) < 0.5 && Number(line.actual) > 0
  );
  const largest = Math.max(
    1,
    ...changed.map((line) => Math.abs(Number(line.difference)))
  );

  return (
    <section
      className="month-card month-differences"
      aria-labelledby="differences-heading"
    >
      <h2 id="differences-heading" className="h5 mb-0">
        {differences.wholeMonth
          ? "What was different"
          : "What’s different this month"}
      </h2>
      <p className="text-muted">
        {differences.wholeMonth
          ? "Compared with your usual month, over the 3 months before"
          : `Compared with your usual spending by the ${ordinal(
              differences.throughDay
            )}, over the last 3 months`}
      </p>
      {differences.segments.length === 0 ? (
        <p className="mb-0 text-muted">No spending to compare yet.</p>
      ) : changed.length === 0 ? (
        <p className="mb-0 text-muted">Your spending is the same as usual.</p>
      ) : (
        <ul className="difference-list">
          {changed.map((line) => {
            const difference = Number(line.difference);
            const width = `${(Math.abs(difference) / largest) * 50}%`;
            const isOpen = open === line.segmentName;
            return (
              <li key={line.segmentName}>
                <Button
                  variant="link"
                  className="difference-row"
                  aria-expanded={isOpen}
                  onClick={() => setOpen(isOpen ? null : line.segmentName)}
                >
                  <span className="difference-name">
                    <span className="fw-semibold">{line.segmentName}</span>
                    <span className="text-muted small">
                      {formatMoney(line.actual)}, usually{" "}
                      {formatMoney(line.usual)}
                    </span>
                  </span>
                  <span className="difference-track" aria-hidden="true">
                    <span
                      className={`difference-bar ${
                        difference > 0 ? "more" : "less"
                      }`}
                      style={{ width }}
                    />
                  </span>
                  <span className="difference-amount fw-semibold">
                    {formatMoney(Math.abs(difference))}{" "}
                    {difference > 0 ? "more" : "less"}
                  </span>
                </Button>
                {isOpen && <Payees month={month} segment={line.segmentName} />}
              </li>
            );
          })}
        </ul>
      )}
      {differences.segments.length > 0 && (
        <p className="text-muted small mb-0">
          {same.length > 0 &&
            `${same.map((line) => line.segmentName).join(", ")} ${
              same.length === 1 ? "is" : "are"
            } the same as usual. `}
          Choose a segment to see who you paid.
        </p>
      )}
    </section>
  );
}

export default MonthDifferences;
