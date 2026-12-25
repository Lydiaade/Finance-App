import { useCallback, useEffect, useState } from "react";
import { Alert, Button, Form, ProgressBar } from "react-bootstrap";
import { Link } from "react-router-dom";
import { fetchIsaAllowance, saveIsaAllowance } from "../helpers/isa";
import { formatMoney } from "../helpers/utils";

// This tax year's ISA allowance: how much new money has gone in and how much is left.
function IsaAllowance() {
  const [year, setYear] = useState(null);
  const [editing, setEditing] = useState(false);
  const [amount, setAmount] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const load = useCallback(() => {
    fetchIsaAllowance()
      .then((loaded) => {
        setYear(loaded);
        setEditing(loaded.allowance === null);
        setAmount(String(loaded.allowance ?? loaded.suggestedAllowance ?? ""));
      })
      .catch((err) => setError(err.message));
  }, []);

  useEffect(load, [load]);

  const save = async (event) => {
    event.preventDefault();
    if (amount === "" || Number.isNaN(Number(amount)) || Number(amount) < 0) {
      setError("Enter the allowance in pounds.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      const saved = await saveIsaAllowance(year.startYear, Number(amount));
      setYear(saved);
      setEditing(false);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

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
