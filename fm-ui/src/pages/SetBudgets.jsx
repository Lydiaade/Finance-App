import { useCallback, useEffect, useRef, useState } from "react";
import { Alert, Button, Form, InputGroup, Spinner } from "react-bootstrap";
import { Link, useNavigate } from "react-router-dom";
import {
  fetchBudgetPlan,
  formatMonth,
  saveBudgetPlan,
  thisMonthIso,
} from "../helpers/budgets";
import { shiftMonth } from "../helpers/dashboard";
import { formatMoney } from "../helpers/utils";
import "./SetBudgets.css";

const MONTHS_AHEAD = 12;

function longMonth(isoMonth) {
  const [year, month] = isoMonth.split("-").map(Number);
  return new Date(year, month - 1, 1).toLocaleString("en-GB", {
    month: "long",
    year: "numeric",
  });
}

// What's typed for each segment: the amount as entered, and whether it's per month or per year.
function draftFor(line) {
  return {
    amount:
      line.enteredAmount === null ? "" : String(Number(line.enteredAmount)),
    period: line.period ?? "MONTH",
  };
}

function monthlyOf(draft) {
  const amount = Number(draft.amount);
  if (draft.amount === "" || Number.isNaN(amount)) return 0;
  return draft.period === "YEAR"
    ? Math.round((amount * 100) / 12) / 100
    : amount;
}

function changed(line, draft) {
  const original = draftFor(line);
  if (draft.amount === "" && original.amount === "") return false;
  return (
    Number(draft.amount) !== Number(original.amount) ||
    draft.period !== original.period
  );
}

function SetBudgets() {
  const navigate = useNavigate();
  const [month, setMonth] = useState(thisMonthIso());
  const [plan, setPlan] = useState(null);
  const [drafts, setDrafts] = useState({});
  const [carryOver, setCarryOver] = useState(true);
  const [carryOverTouched, setCarryOverTouched] = useState(false);
  const [loadError, setLoadError] = useState("");
  const [saveError, setSaveError] = useState("");
  const [saving, setSaving] = useState(false);
  const latestRequest = useRef(0);

  const load = useCallback(() => {
    const request = ++latestRequest.current;
    setLoadError("");
    setPlan(null);
    fetchBudgetPlan(month)
      .then((data) => {
        if (request !== latestRequest.current) return;
        const lines = data.savingsTarget
          ? [data.savingsTarget, ...data.lines]
          : data.lines;
        setDrafts(
          Object.fromEntries(
            lines.map((line) => [line.segmentId, draftFor(line)])
          )
        );
        setCarryOver(data.carryOverBudgets);
        setCarryOverTouched(false);
        setPlan(data);
      })
      .catch((err) => {
        if (request === latestRequest.current) setLoadError(err.message);
      });
  }, [month]);

  useEffect(() => {
    load();
  }, [load]);

  const update = (segmentId, field, value) => {
    setDrafts((previous) => ({
      ...previous,
      [segmentId]: { ...previous[segmentId], [field]: value },
    }));
  };

  const allLines = plan
    ? plan.savingsTarget
      ? [plan.savingsTarget, ...plan.lines]
      : plan.lines
    : [];
  const total = allLines.reduce(
    (sum, line) => sum + monthlyOf(drafts[line.segmentId] ?? draftFor(line)),
    0
  );
  const available = plan ? Number(plan.availableIncomeAverage) : 0;
  const overBy = Math.round(total * 100) - Math.round(available * 100);
  const invalid = allLines.find((line) => {
    const amount = drafts[line.segmentId]?.amount ?? "";
    return (
      amount !== "" && (Number.isNaN(Number(amount)) || Number(amount) < 0)
    );
  });

  const handleSave = async (event) => {
    event.preventDefault();
    if (invalid) {
      setSaveError(`Enter £0 or more for ${invalid.segmentName}.`);
      return;
    }
    const budgets = allLines
      .filter((line) => changed(line, drafts[line.segmentId]))
      .map((line) => ({
        segmentId: line.segmentId,
        amount:
          drafts[line.segmentId].amount === ""
            ? 0
            : Number(drafts[line.segmentId].amount),
        period: drafts[line.segmentId].period,
      }));
    setSaving(true);
    setSaveError("");
    try {
      await saveBudgetPlan(month, carryOverTouched ? carryOver : null, budgets);
      navigate("/");
    } catch (err) {
      setSaveError(err.message);
      setSaving(false);
    }
  };

  const monthOptions = Array.from({ length: MONTHS_AHEAD + 1 }, (_, index) =>
    shiftMonth(thisMonthIso(), index)
  );
  if (!monthOptions.includes(month)) monthOptions.unshift(month);

  return (
    <div className="set-budgets">
      <p className="text-muted mb-1">{longMonth(thisMonthIso())}</p>
      <h1 className="pageTitle">Set budgets</h1>

      {loadError && (
        <Alert variant="danger">
          {loadError}{" "}
          <Button size="sm" variant="outline-danger" onClick={load}>
            Retry
          </Button>
        </Alert>
      )}
      {!plan && !loadError && (
        <Spinner
          animation="border"
          role="status"
          aria-label="Loading budgets"
        />
      )}

      {plan && (
        <Form onSubmit={handleSave} noValidate>
          {plan.savingsTarget && (
            <section className="budget-card budget-target">
              <div>
                <h2 id="savings-target-label" className="h5 mb-1">
                  Savings target
                </h2>
                <p className="text-muted mb-0">
                  Set this first, then share out the rest.
                </p>
              </div>
              <div className="d-flex align-items-center gap-2">
                <InputGroup className="budget-amount">
                  <InputGroup.Text>£</InputGroup.Text>
                  <Form.Control
                    aria-labelledby="savings-target-label"
                    inputMode="decimal"
                    value={drafts[plan.savingsTarget.segmentId]?.amount ?? ""}
                    onChange={(event) =>
                      update(
                        plan.savingsTarget.segmentId,
                        "amount",
                        event.target.value
                      )
                    }
                    disabled={saving}
                  />
                </InputGroup>
                <span>a month</span>
              </div>
            </section>
          )}

          <section className="budget-card" aria-label="Budgets by segment">
            <div className="budget-start">
              <Form.Group controlId="budget-start-month">
                <Form.Label>Starting from</Form.Label>
                <Form.Select
                  value={month}
                  onChange={(event) => setMonth(event.target.value)}
                  disabled={saving}
                >
                  {monthOptions.map((option) => (
                    <option key={option} value={option}>
                      {longMonth(option)}
                    </option>
                  ))}
                </Form.Select>
              </Form.Group>
              <p className="text-muted mb-0">
                Repeats every month until you change it. Earlier months keep
                their old budgets.{" "}
                <Link to="/help#budgets">How budgets work</Link>
              </p>
            </div>

            <table className="table budget-table">
              <thead>
                <tr>
                  <th scope="col">Segment</th>
                  <th scope="col" className="text-end">
                    Average, last 3 months
                  </th>
                  <th scope="col">Budget</th>
                  <th scope="col">Per</th>
                </tr>
              </thead>
              <tbody>
                {plan.lines.map((line) => {
                  const draft = drafts[line.segmentId] ?? draftFor(line);
                  return (
                    <tr key={line.segmentId}>
                      <th scope="row" className="fw-normal">
                        {line.segmentName}
                        {draft.period === "YEAR" && draft.amount !== "" && (
                          <div className="small text-muted">
                            Sets aside {formatMoney(monthlyOf(draft))} a month
                          </div>
                        )}
                      </th>
                      <td
                        className="text-end budget-average"
                        data-label="Average, last 3 months"
                      >
                        {formatMoney(line.averageLastThreeMonths)}
                      </td>
                      <td>
                        <InputGroup className="budget-amount">
                          <InputGroup.Text>£</InputGroup.Text>
                          <Form.Control
                            aria-label={`Budget for ${line.segmentName}`}
                            inputMode="decimal"
                            value={draft.amount}
                            onChange={(event) =>
                              update(
                                line.segmentId,
                                "amount",
                                event.target.value
                              )
                            }
                            disabled={saving}
                          />
                        </InputGroup>
                      </td>
                      <td>
                        <Form.Select
                          aria-label={`Budget period for ${line.segmentName}`}
                          value={draft.period}
                          onChange={(event) =>
                            update(line.segmentId, "period", event.target.value)
                          }
                          disabled={saving}
                        >
                          <option value="MONTH">a month</option>
                          <option value="YEAR">a year</option>
                        </Form.Select>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>

            <p
              className={`budget-total ${overBy > 0 ? "text-danger" : ""}`}
              aria-live="polite"
            >
              <strong>{formatMoney(total)} a month</strong> saved and budgeted,
              from {formatMoney(available)} available
              {overBy > 0 && (
                <> ({formatMoney(overBy / 100)} more than comes in)</>
              )}
            </p>
            <p className="text-muted small mb-0">
              Available is your average for{" "}
              {formatMonth(shiftMonth(thisMonthIso(), -3))} to{" "}
              {formatMonth(shiftMonth(thisMonthIso(), -1))}.
            </p>
          </section>

          <section className="budget-card budget-footer">
            <Form.Check
              type="switch"
              id="carry-over-budgets"
              label="Carry unspent money into the next month"
              checked={carryOver}
              onChange={(event) => {
                setCarryOver(event.target.checked);
                setCarryOverTouched(true);
              }}
              disabled={saving}
            />
            <div className="d-flex gap-2">
              <Link to="/" className="btn btn-secondary">
                Cancel
              </Link>
              <Button type="submit" disabled={saving}>
                {saving ? "Saving…" : "Save budgets"}
              </Button>
            </div>
          </section>
          {saveError && (
            <Alert variant="danger" className="mt-3">
              {saveError}
            </Alert>
          )}
        </Form>
      )}
    </div>
  );
}

export default SetBudgets;
