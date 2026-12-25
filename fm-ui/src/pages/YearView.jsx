import { useCallback, useEffect, useState } from "react";
import {
  Alert,
  Button,
  Spinner,
  ToggleButton,
  ToggleButtonGroup,
} from "react-bootstrap";
import AccountsYear from "../components/AccountsYear";
import MoneyBar from "../components/MoneyBar";
import NetWorthChanges from "../components/NetWorthChanges";
import OverviewTabs from "../components/OverviewTabs";
import YearIsa from "../components/YearIsa";
import YearSpending from "../components/YearSpending";
import { formatMoney } from "../helpers/utils";
import { moneyIn } from "../helpers/month";
import {
  fetchYear,
  savedYearKind,
  saveYearKind,
  shiftYear,
  startLabel,
  yearLabel,
  yearStartFor,
} from "../helpers/year";
import "./MonthlyDashboard.css";

// The Overview's Year tab: net worth and each account over a tax or calendar year, and where the
// year's money went.
function YearView() {
  const [kind, setKind] = useState(savedYearKind);
  const [start, setStart] = useState(() => yearStartFor(savedYearKind()));
  const [year, setYear] = useState(null);
  const [error, setError] = useState("");

  const load = useCallback(() => {
    setError("");
    setYear(null);
    fetchYear(start)
      .then(setYear)
      .catch((err) => setError(err.message));
  }, [start]);

  useEffect(load, [load]);

  const changeKind = (next) => {
    setKind(next);
    saveYearKind(next);
    const [startYear] = start.split("-").map(Number);
    setStart(next === "calendar" ? `${startYear}-01` : `${startYear}-04`);
  };

  const since = startLabel(start);
  const underWay =
    year && year.monthsSoFar > 0 && year.monthsSoFar < year.months.length;
  const change =
    year?.netWorthChange === null || year?.netWorthChange === undefined
      ? null
      : Number(year.netWorthChange);
  const missingStart = year
    ? year.accounts.filter(
        (account) =>
          account.endBalance !== null && account.startBalance === null
      )
    : [];

  return (
    <div className="month-page">
      <OverviewTabs />
      <header className="month-header year-header">
        <div className="month-nav">
          <Button
            variant="link"
            className="month-arrow"
            aria-label="Previous year"
            onClick={() => setStart(shiftYear(start, -1))}
          >
            ‹
          </Button>
          <h1 className="month-title">{yearLabel(start)}</h1>
          <Button
            variant="link"
            className="month-arrow"
            aria-label="Next year"
            onClick={() => setStart(shiftYear(start, 1))}
          >
            ›
          </Button>
        </div>
        <ToggleButtonGroup
          type="radio"
          name="year-kind"
          value={kind}
          onChange={changeKind}
          className="year-kind"
        >
          <ToggleButton
            id="year-kind-tax"
            value="tax"
            variant="outline-primary"
          >
            Tax year
          </ToggleButton>
          <ToggleButton
            id="year-kind-calendar"
            value="calendar"
            variant="outline-primary"
          >
            Calendar year
          </ToggleButton>
        </ToggleButtonGroup>
      </header>

      {error && (
        <Alert variant="danger">
          {error}{" "}
          <Button size="sm" variant="outline-danger" onClick={load}>
            Retry
          </Button>
        </Alert>
      )}
      {!year && !error && (
        <Spinner animation="border" role="status" aria-label="Loading year" />
      )}

      {year && year.monthsSoFar === 0 && (
        <p className="text-muted">This year hasn’t started yet.</p>
      )}

      {year && year.monthsSoFar > 0 && (
        <>
          <section className="year-net-worth" aria-label="Net worth">
            <p className="month-money-label">Net worth</p>
            <p
              className={`month-money-total ${
                Number(year.netWorthEnd) < 0 ? "text-danger" : ""
              }`}
            >
              {year.netWorthEnd === null ? "–" : formatMoney(year.netWorthEnd)}
            </p>
            {change !== null && (
              <p
                className={`fw-semibold ${
                  change < 0 ? "text-danger" : "year-up"
                }`}
              >
                {change < 0 ? "Down" : "Up"} {formatMoney(Math.abs(change))}{" "}
                {underWay ? `since ${since}` : `over ${yearLabel(start)}`}
              </p>
            )}
            {missingStart.length > 0 && (
              <p className="text-muted small">
                The change doesn’t count{" "}
                {missingStart.map((account) => account.name).join(", ")}, with
                no balance on {since}. Enter an older balance with Update
                balance to fill it in.
              </p>
            )}
          </section>

          <AccountsYear year={year} />

          <div className="year-pair">
            {kind === "tax" && <YearIsa taxYear={Number(start.slice(0, 4))} />}
            <NetWorthChanges year={year} since={since} />
          </div>

          <section
            className="month-card year-card"
            aria-labelledby="money-heading"
          >
            <h2 id="money-heading" className="h5 mb-0">
              Where your money went
            </h2>
            <p className="text-muted">
              {formatMoney(moneyIn(year.summary))} came in
            </p>
            <MoneyBar
              summary={year.summary}
              spendingBudget={year.spendingBudget}
              lead={false}
              period="year"
            />
          </section>

          <YearSpending year={year} />
        </>
      )}
    </div>
  );
}

export default YearView;
