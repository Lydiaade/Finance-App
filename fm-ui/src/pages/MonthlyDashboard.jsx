import { useCallback, useEffect, useRef, useState } from "react";
import { Alert, Button, Form, Spinner } from "react-bootstrap";
import MonthSummary from "../components/MonthSummary";
import BudgetTable from "../components/BudgetTable";
import TransactionTable from "../components/TransactionTable";
import { fetchDashboard, shiftMonth } from "../helpers/dashboard";
import { formatMonth, thisMonthIso } from "../helpers/budgets";

function MonthlyDashboard() {
  const [month, setMonth] = useState(thisMonthIso());
  const [includeCarryOver, setIncludeCarryOver] = useState(true);
  const [dashboard, setDashboard] = useState(null);
  const [error, setError] = useState("");
  const latestRequest = useRef(0);

  const load = useCallback(() => {
    const request = ++latestRequest.current;
    setError("");
    fetchDashboard(month)
      .then((data) => {
        if (request === latestRequest.current) setDashboard(data);
      })
      .catch((err) => {
        if (request === latestRequest.current) setError(err.message);
      });
  }, [month]);

  useEffect(() => {
    setDashboard(null);
    load();
  }, [load]);

  return (
    <div className="container">
      <h1 className="pageTitle">Monthly review</h1>

      <div className="d-flex flex-wrap align-items-center gap-2 mb-3">
        <Button variant="outline-secondary" onClick={() => setMonth(shiftMonth(month, -1))}>
          Previous month
        </Button>
        <Form.Control
          type="month"
          aria-label="Month"
          value={month}
          onChange={(event) => event.target.value && setMonth(event.target.value)}
          style={{ maxWidth: "12rem" }}
        />
        <Button variant="outline-secondary" onClick={() => setMonth(shiftMonth(month, 1))}>
          Next month
        </Button>
      </div>

      <h2 className="h3">{formatMonth(month)}</h2>
      {error && (
        <Alert variant="danger">
          {error}{" "}
          <Button size="sm" variant="outline-danger" onClick={load}>
            Retry
          </Button>
        </Alert>
      )}
      {!dashboard && !error && <Spinner animation="border" role="status" aria-label="Loading month" />}

      {dashboard && (
        <>
          <MonthSummary summary={dashboard.summary} />

          <section aria-labelledby="budgets-heading" className="mt-4">
            <div className="d-flex flex-wrap justify-content-between align-items-center">
              <h2 id="budgets-heading" className="h4 mb-0">
                Budget against actual
              </h2>
              <Form.Check
                type="switch"
                id="include-carry-over"
                label="Include carry-over from earlier months"
                checked={includeCarryOver}
                onChange={(event) => setIncludeCarryOver(event.target.checked)}
              />
            </div>
            <BudgetTable groups={dashboard.groups} includeCarryOver={includeCarryOver} />
          </section>

          {dashboard.typeChecks.length > 0 && (
            <section aria-labelledby="type-checks-heading" className="mt-4">
              <h2 id="type-checks-heading" className="h4">
                Check these are transfers ({dashboard.typeChecks.length})
              </h2>
              <p>
                Moves to savings and credit card payments only count correctly as transfers. These
                are marked as income or spending, so they&apos;re counted that way for now.
              </p>
              <TransactionTable items={dashboard.typeChecks} onTransactionChanged={load} />
            </section>
          )}

          <section aria-labelledby="uncategorised-heading" className="mt-4">
            <h2 id="uncategorised-heading" className="h4">
              Uncategorised ({dashboard.uncategorised.length})
            </h2>
            {dashboard.uncategorised.length === 0 ? (
              <p>Nothing left to categorise this month.</p>
            ) : (
              <>
                <p>Give each one a segment; the figures above update as you go.</p>
                <TransactionTable items={dashboard.uncategorised} onTransactionChanged={load} />
              </>
            )}
          </section>
        </>
      )}
    </div>
  );
}

export default MonthlyDashboard;
