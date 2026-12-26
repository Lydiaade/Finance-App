import { useCallback, useEffect, useRef, useState } from "react";
import { Alert, Button, Spinner } from "react-bootstrap";
import { Link } from "react-router-dom";
import MoneyBar from "../components/MoneyBar";
import MonthBudgets from "../components/MonthBudgets";
import CategorisePanel from "../components/CategorisePanel";
import LeftToSpend from "../components/LeftToSpend";
import MonthDifferences from "../components/MonthDifferences";
import OverviewTabs from "../components/OverviewTabs";
import { fetchDashboard, shiftMonth } from "../helpers/dashboard";
import { thisMonthIso } from "../helpers/budgets";
import {
  budgetTotal,
  hasBudgets,
  leftToSpend,
  spendingLines,
} from "../helpers/month";
import "./MonthlyDashboard.css";

function monthTitle(isoMonth) {
  const [year, month] = isoMonth.split("-").map(Number);
  return new Date(year, month - 1, 1).toLocaleString("en-GB", {
    month: "long",
    year: "numeric",
  });
}

function MonthlyDashboard() {
  const [month, setMonth] = useState(thisMonthIso());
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

  const lines = dashboard ? spendingLines(dashboard.groups) : [];
  // This month leads with what's left to spend and marks today on the budgets; a finished month
  // leads with what was left over and what was different.
  const now = new Date();
  const isThisMonth = month === thisMonthIso();
  const [year, monthNumber] = month.split("-").map(Number);
  const today = isThisMonth
    ? {
        day: now.getDate(),
        daysInMonth: new Date(year, monthNumber, 0).getDate(),
        label: now.toLocaleDateString("en-GB", {
          day: "numeric",
          month: "long",
        }),
      }
    : null;
  const budgets = (
    <div className="month-columns">
      <MonthBudgets
        lines={lines}
        spending={dashboard?.summary.spending ?? 0}
        today={today}
      />
      <CategorisePanel
        uncategorised={dashboard?.uncategorised ?? []}
        typeChecks={dashboard?.typeChecks ?? []}
        onChanged={load}
      />
    </div>
  );

  return (
    <div className="month-page">
      <OverviewTabs />
      <header className="month-header">
        <div className="month-nav">
          <Button
            variant="link"
            className="month-arrow"
            aria-label="Previous month"
            onClick={() => setMonth(shiftMonth(month, -1))}
          >
            ‹
          </Button>
          <h1 className="month-title">{monthTitle(month)}</h1>
          <Button
            variant="link"
            className="month-arrow"
            aria-label="Next month"
            onClick={() => setMonth(shiftMonth(month, 1))}
          >
            ›
          </Button>
        </div>
        <Link to="/import" className="btn btn-primary d-none d-md-inline-block">
          Import transactions
        </Link>
      </header>

      {error && (
        <Alert variant="danger">
          {error}{" "}
          <Button size="sm" variant="outline-danger" onClick={load}>
            Retry
          </Button>
        </Alert>
      )}
      {!dashboard && !error && (
        <Spinner animation="border" role="status" aria-label="Loading month" />
      )}

      {dashboard && (
        <>
          {isThisMonth && hasBudgets(lines) && (
            <LeftToSpend
              month={month}
              left={leftToSpend(lines, month, dashboard.latestImportDate)}
            />
          )}
          <MoneyBar
            summary={dashboard.summary}
            spendingBudget={hasBudgets(lines) ? budgetTotal(lines) : null}
            lead={!(isThisMonth && hasBudgets(lines))}
          />
          {isThisMonth ? (
            <>
              {budgets}
              <MonthDifferences month={month} />
            </>
          ) : (
            <>
              <MonthDifferences month={month} />
              {budgets}
            </>
          )}
        </>
      )}
    </div>
  );
}

export default MonthlyDashboard;
