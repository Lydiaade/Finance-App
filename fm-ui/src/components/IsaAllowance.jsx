import { useCallback, useEffect, useState } from "react";
import { Alert, Button, Form, ProgressBar } from "react-bootstrap";
import { Link } from "react-router-dom";
import { isaKindLabel } from "../helpers/accounts";
import { fetchIsaAllowance, saveIsaAllowance } from "../helpers/isa";
import { formatMoney } from "../helpers/utils";

function isMoney(text) {
  return text !== "" && !Number.isNaN(Number(text)) && Number(text) >= 0;
}

// This tax year's ISA allowance: how much new money has gone in, how much is left, what went into
// each ISA and, with a Lifetime ISA, how much of its limit (part of the allowance) is used.
function IsaAllowance() {
  const [year, setYear] = useState(null);
  const [editing, setEditing] = useState(false);
  const [amount, setAmount] = useState("");
  const [lifetimeLimit, setLifetimeLimit] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const load = useCallback(() => {
    fetchIsaAllowance()
      .then((loaded) => {
        setYear(loaded);
        setEditing(loaded.allowance === null);
        setAmount(String(loaded.allowance ?? loaded.suggestedAllowance ?? ""));
        setLifetimeLimit(
          String(loaded.lifetimeLimit ?? loaded.suggestedLifetimeLimit ?? "")
        );
      })
      .catch((err) => setError(err.message));
  }, []);

  useEffect(load, [load]);

  const save = async (event) => {
    event.preventDefault();
    if (!isMoney(amount)) {
      setError("Enter the allowance in pounds.");
      return;
    }
    if (hasLifetimeIsa && !isMoney(lifetimeLimit)) {
      setError("Enter the Lifetime ISA limit in pounds.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      const saved = await saveIsaAllowance(
        year.startYear,
        Number(amount),
        hasLifetimeIsa ? Number(lifetimeLimit) : undefined
      );
      setYear(saved);
      setEditing(false);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const isaAccounts = year?.isaAccounts ?? [];
  const hasLifetimeIsa = isaAccounts.some((isa) => isa.isaKind === "LIFETIME");

  if (year === null) {
    return error ? <Alert variant="warning">{error}</Alert> : null;
  }

  const allowance = year.allowance === null ? null : Number(year.allowance);
  const paidIn = Number(year.paidIn);
  const left = year.left === null ? null : Number(year.left);
  const percent = allowance > 0 ? Math.min(100, (paidIn / allowance) * 100) : 0;

  return (
    <section className="isa-allowance" aria-label="ISA allowance">
      <div className="d-flex justify-content-between align-items-baseline gap-2">
        <span className="fw-semibold">ISA allowance</span>
        {left !== null && !editing && (
          <span className={left < 0 ? "text-danger fw-semibold" : ""}>
            {left < 0
              ? `${formatMoney(-left)} over`
              : `${formatMoney(left)} left`}
          </span>
        )}
      </div>

      {editing ? (
        <Form onSubmit={save} className="mt-2">
          <Form.Group controlId="isa-allowance-amount">
            <Form.Label className="small">
              Allowance for {year.label} (£)
            </Form.Label>
            <div className="d-flex gap-2">
              <Form.Control
                type="number"
                step="0.01"
                min="0"
                value={amount}
                onChange={(event) => setAmount(event.target.value)}
                disabled={busy}
              />
              <Button type="submit" disabled={busy}>
                Save
              </Button>
              {year.allowance !== null && (
                <Button
                  variant="outline-secondary"
                  onClick={() => setEditing(false)}
                  disabled={busy}
                >
                  Cancel
                </Button>
              )}
            </div>
            <Form.Text>
              The allowance can change each tax year, so check the current one.
            </Form.Text>
          </Form.Group>
          {hasLifetimeIsa && (
            <Form.Group controlId="isa-lifetime-limit" className="mt-2">
              <Form.Label className="small">
                Lifetime ISA limit for {year.label} (£)
              </Form.Label>
              <Form.Control
                type="number"
                step="0.01"
                min="0"
                value={lifetimeLimit}
                onChange={(event) => setLifetimeLimit(event.target.value)}
                disabled={busy}
              />
              <Form.Text>Part of the allowance, not extra to it.</Form.Text>
            </Form.Group>
          )}
        </Form>
      ) : (
        <>
          <ProgressBar
            now={percent}
            variant={left < 0 ? "danger" : "success"}
            className="isa-bar mt-2"
            aria-label={`${Math.round(percent)}% of the ISA allowance used`}
          />
          <div className="text-muted small mt-1">
            {formatMoney(paidIn)} paid in of {formatMoney(allowance)} this tax
            year ({year.label}).{" "}
            <Button
              variant="link"
              className="p-0 align-baseline small"
              onClick={() => setEditing(true)}
            >
              Change
            </Button>
          </div>
        </>
      )}

      {!editing && isaAccounts.length > 0 && (
        <ul className="isa-paid-in list-unstyled small mt-2 mb-0">
          {isaAccounts.map((isa) => (
            <li key={isa.accountId}>
              <span>
                {isa.name}
                <span className="text-muted">
                  {" "}
                  · {isaKindLabel(isa.isaKind)}
                </span>
              </span>
              <span>{formatMoney(isa.paidIn)}</span>
            </li>
          ))}
          {Number(year.paidInWithoutAccount) > 0 && (
            <li>
              <span className="text-muted">
                Counted by segment, ISA not known
              </span>
              <span>{formatMoney(year.paidInWithoutAccount)}</span>
            </li>
          )}
        </ul>
      )}
      {!editing && hasLifetimeIsa && (
        <div className="text-muted small mt-1">
          Lifetime ISA: {formatMoney(year.lifetimePaidIn)} paid in
          {year.lifetimeLimit === null
            ? ". "
            : ` of its ${formatMoney(year.lifetimeLimit)} limit. `}
          {year.lifetimeLimit === null && (
            <Button
              variant="link"
              className="p-0 align-baseline small"
              onClick={() => setEditing(true)}
            >
              Enter its limit
            </Button>
          )}
        </div>
      )}

      {year.countingSegments.length === 0 && (
        <div className="text-muted small mt-1">
          No segments count towards it yet. In{" "}
          <Link to="/segments">Settings</Link>, choose “Count towards ISA
          allowance” for the segment you use for ISA payments.
        </div>
      )}
      {error && (
        <Alert variant="danger" className="mt-2 mb-0">
          {error}
        </Alert>
      )}
    </section>
  );
}

export default IsaAllowance;
