import { useState } from "react";
import { Alert, Button, Form, Modal } from "react-bootstrap";
import {
  currentBudget,
  formatMonth,
  monthlyFromYearly,
  removeBudgets,
  saveBudget,
  thisMonthIso,
} from "../helpers/budgets";
import { formatMoney } from "../helpers/utils";

function SegmentBudgetCell({ segment, budgets, onBudgetsChanged }) {
  const thisMonth = thisMonthIso();
  const { current, next } = currentBudget(budgets, segment.id, thisMonth);
  const hasBudget = current !== null || next !== null;

  const [open, setOpen] = useState(false);
  const [amount, setAmount] = useState("");
  const [period, setPeriod] = useState("month");
  const [startMonth, setStartMonth] = useState(thisMonth);
  const [confirmingRemove, setConfirmingRemove] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const openEditor = () => {
    setAmount(current ? String(current.monthlyAmount) : "");
    setPeriod("month");
    setStartMonth(thisMonth);
    setError("");
    setConfirmingRemove(false);
    setOpen(true);
  };

  const close = () => {
    if (!busy) setOpen(false);
  };

  const monthlyAmount =
    amount === "" || Number.isNaN(Number(amount))
      ? null
      : period === "year"
      ? monthlyFromYearly(amount)
      : Number(amount);

  const handleSave = async () => {
    if (monthlyAmount === null || monthlyAmount < 0 || !startMonth) {
      setError("Enter an amount of £0 or more and a start month.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      await saveBudget(segment.id, monthlyAmount, startMonth);
      setOpen(false);
      onBudgetsChanged();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleRemove = async () => {
    setBusy(true);
    setError("");
    try {
      await removeBudgets(segment.id);
      setOpen(false);
      onBudgetsChanged();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="d-flex align-items-center gap-2 flex-wrap">
      <span>
        {current ? `${formatMoney(current.monthlyAmount)} a month` : "No budget"}
        {next && (
          <span className="text-muted small">
            {" "}
            ({formatMoney(next.monthlyAmount)} from {formatMonth(next.startMonth)})
          </span>
        )}
      </span>
      <Button
        size="sm"
        variant="outline-secondary"
        aria-label={`${hasBudget ? "Change" : "Set"} budget for ${segment.name}`}
        onClick={openEditor}
      >
        {hasBudget ? "Change" : "Set budget"}
      </Button>

      {open && (
        <Modal show onHide={close} aria-labelledby={`budget-modal-title-${segment.id}`}>
          <Modal.Header closeButton>
            <Modal.Title id={`budget-modal-title-${segment.id}`}>
              Budget for {segment.name}
            </Modal.Title>
          </Modal.Header>
          <Modal.Body>
            <Form.Group className="mb-3" controlId={`budget-amount-${segment.id}`}>
              <Form.Label>Amount (£)</Form.Label>
              <Form.Control
                type="number"
                step="0.01"
                min="0"
                value={amount}
                onChange={(event) => setAmount(event.target.value)}
                disabled={busy}
              />
            </Form.Group>
            <Form.Group className="mb-3" controlId={`budget-period-${segment.id}`}>
              <Form.Label>Per</Form.Label>
              <Form.Select
                value={period}
                onChange={(event) => setPeriod(event.target.value)}
                disabled={busy}
              >
                <option value="month">Month</option>
                <option value="year">Year (for irregular costs, such as the car)</option>
              </Form.Select>
              {period === "year" && monthlyAmount !== null && (
                <Form.Text>
                  That&apos;s {formatMoney(monthlyAmount)} a month. Unspent money carries over until
                  you need it.
                </Form.Text>
              )}
            </Form.Group>
            <Form.Group controlId={`budget-start-${segment.id}`}>
              <Form.Label>Starting from</Form.Label>
              <Form.Control
                type="month"
                value={startMonth}
                onChange={(event) => setStartMonth(event.target.value)}
                disabled={busy}
              />
              <Form.Text>Earlier months keep their old budget.</Form.Text>
            </Form.Group>
            {hasBudget && (
              <p className="small text-muted mt-3 mb-0">
                To stop budgeting from a month, set £0 from that month. Remove budget deletes it
                for every month, including past ones.
              </p>
            )}
            {error && (
              <Alert variant="danger" className="mt-3 mb-0">
                {error}
              </Alert>
            )}
          </Modal.Body>
          <Modal.Footer>
            {hasBudget &&
              (confirmingRemove ? (
                <Button variant="danger" className="me-auto" onClick={handleRemove} disabled={busy}>
                  Delete all budget history
                </Button>
              ) : (
                <Button
                  variant="outline-danger"
                  className="me-auto"
                  onClick={() => setConfirmingRemove(true)}
                  disabled={busy}
                >
                  Remove budget
                </Button>
              ))}
            <Button variant="secondary" onClick={close} disabled={busy}>
              Cancel
            </Button>
            <Button variant="primary" onClick={handleSave} disabled={busy}>
              Save budget
            </Button>
          </Modal.Footer>
        </Modal>
      )}
    </div>
  );
}

export default SegmentBudgetCell;
