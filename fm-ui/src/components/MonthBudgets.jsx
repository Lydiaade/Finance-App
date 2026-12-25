import { Link } from "react-router-dom";
import { ProgressBar } from "react-bootstrap";
import {
  availableBudget,
  budgetTotal,
  hasBudgets,
  leftOf,
  sortLines,
} from "../helpers/month";
import { formatMoney } from "../helpers/utils";

function percentUsed(line) {
  const available = availableBudget(line);
  if (available === null || available <= 0) return null;
  return Math.min(100, Math.max(0, (Number(line.actual) / available) * 100));
}

function leftText(line) {
  const left = leftOf(line);
  if (left === null) return null;
  return left < 0 ? `${formatMoney(-left)} over` : `${formatMoney(left)} left`;
}

function Bar({ line }) {
  const left = leftOf(line);
  const used = percentUsed(line);
  if (used === null) return null;
  return (
    <ProgressBar
      now={left < 0 ? 100 : used}
      variant={left < 0 ? "danger" : "success"}
      aria-label={`${line.segmentName}: ${
        left < 0 ? "over budget" : `${Math.round(used)}% of budget used`
      }`}
    />
  );
}

function CarriedOver({ line }) {
  if (line.budget === null || Number(line.carriedOver) === 0) return null;
  return (
    <div className="small text-muted">
      incl. {formatMoney(line.carriedOver)} carried over
    </div>
  );
}

// Spending against budget for every spending segment in one list, overspent first.
function MonthBudgets({ lines, spending }) {
  const sorted = sortLines(lines);
  const budgeted = hasBudgets(lines);
  const leftToSpend = budgetTotal(lines) - Number(spending);

  return (
    <section
      className="month-card month-budgets"
      aria-labelledby="budgets-heading"
    >
      <div className="month-card-header">
        <div>
          <h2 id="budgets-heading" className="h5 mb-0">
            Budgets
          </h2>
          {budgeted && (
            <p
              className={`mb-0 ${
                leftToSpend < 0 ? "text-danger" : "text-muted"
              }`}
            >
              {leftToSpend < 0
                ? `${formatMoney(-leftToSpend)} over budget`
                : `${formatMoney(leftToSpend)} left to spend`}
            </p>
          )}
        </div>
        <Link to="/segments" className="btn btn-outline-primary">
          Edit budgets
        </Link>
      </div>

      {sorted.length === 0 ? (
        <p className="mb-0 text-muted">
          No spending or budgets this month yet.
        </p>
      ) : (
        <>
          <table className="table month-budget-table d-none d-md-table">
            <thead>
              <tr>
                <th scope="col">Segment</th>
                <th scope="col" className="text-end">
                  Spent
                </th>
                <th scope="col" className="text-end">
                  Budget
                </th>
                <th scope="col" className="text-end">
                  Left
                </th>
              </tr>
            </thead>
            <tbody>
              {sorted.map((line) => {
                const left = leftOf(line);
                return (
                  <tr key={line.segmentId ?? line.segmentName}>
                    <th scope="row" className="fw-normal">
                      {line.segmentName}
                      <Bar line={line} />
                    </th>
                    <td className="text-end">{formatMoney(line.actual)}</td>
                    <td className="text-end">
                      {line.budget === null
                        ? "None"
                        : formatMoney(availableBudget(line))}
                      <CarriedOver line={line} />
                    </td>
                    <td
                      className={`text-end ${
                        left !== null && left < 0
                          ? "text-danger fw-semibold"
                          : ""
                      }`}
                    >
                      {left === null
                        ? ""
                        : left < 0
                        ? `${formatMoney(-left)} over`
                        : formatMoney(left)}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>

          <ul className="month-budget-list d-md-none">
            {sorted.map((line) => {
              const left = leftOf(line);
              return (
                <li key={line.segmentId ?? line.segmentName}>
                  <div className="d-flex justify-content-between gap-2">
                    <span>{line.segmentName}</span>
                    <span
                      className={
                        left !== null && left < 0
                          ? "text-danger fw-semibold"
                          : ""
                      }
                    >
                      {leftText(line)}
                    </span>
                  </div>
                  <div className="text-muted">
                    {line.budget === null
                      ? `${formatMoney(line.actual)}, no budget`
                      : `${formatMoney(line.actual)} of ${formatMoney(
                          availableBudget(line)
                        )}`}
                  </div>
                  <Bar line={line} />
                </li>
              );
            })}
          </ul>
        </>
      )}
    </section>
  );
}

export default MonthBudgets;
