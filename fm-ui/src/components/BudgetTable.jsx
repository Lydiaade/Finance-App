import { ProgressBar, Table } from "react-bootstrap";
import { formatMoney } from "../helpers/utils";

function available(line, includeCarryOver) {
  if (line.budget === null) return null;
  return Number(line.budget) + (includeCarryOver ? Number(line.carriedOver) : 0);
}

// Going past a savings budget means saving more than planned, which isn't a problem.
function BudgetLine({ line, includeCarryOver, isSavings }) {
  const availableAmount = available(line, includeCarryOver);
  const left = availableAmount === null ? null : availableAmount - Number(line.actual);
  const percentUsed =
    availableAmount === null || availableAmount <= 0
      ? null
      : Math.min(100, Math.max(0, (Number(line.actual) / availableAmount) * 100));
  const overspent = left !== null && left < 0 && !isSavings;
  const overSaved = left !== null && left < 0 && isSavings;

  return (
    <tr>
      <th scope="row" className="fw-normal">
        {line.segmentName}
      </th>
      <td>{line.budget === null ? "—" : formatMoney(line.budget)}</td>
      {includeCarryOver && (
        <td>{line.budget === null ? "—" : formatMoney(line.carriedOver)}</td>
      )}
      <td>{availableAmount === null ? "—" : formatMoney(availableAmount)}</td>
      <td>{formatMoney(line.actual)}</td>
      <td className={overspent ? "text-danger fw-bold" : ""}>
        {left === null
          ? "—"
          : overspent
          ? `${formatMoney(-left)} over`
          : overSaved
          ? `${formatMoney(-left)} more than planned`
          : formatMoney(left)}
      </td>
      <td style={{ minWidth: "6rem" }}>
        {percentUsed !== null && (
          <ProgressBar
            now={overspent || overSaved ? 100 : percentUsed}
            variant={overspent ? "danger" : percentUsed > 90 ? "warning" : "success"}
            aria-label={`${line.segmentName}: ${Math.round(percentUsed)}% of budget used`}
          />
        )}
      </td>
    </tr>
  );
}

function BudgetTable({ groups, includeCarryOver }) {
  if (groups.length === 0) {
    return <p>No budgets or spending this month yet.</p>;
  }
  return groups.map((group) => (
    <section key={group.groupId ?? group.groupName} aria-labelledby={`budget-group-${group.groupName}`}>
      <h3 id={`budget-group-${group.groupName}`} className="h5 mt-3">
        {group.groupName}
      </h3>
      <Table size="sm" responsive className="align-middle">
        <thead>
          <tr>
            <th scope="col">Segment</th>
            <th scope="col">Budget</th>
            {includeCarryOver && <th scope="col">Carried over</th>}
            <th scope="col">Available</th>
            <th scope="col">Actual</th>
            <th scope="col">Left</th>
            <th scope="col">
              <span className="visually-hidden">Budget used</span>
            </th>
          </tr>
        </thead>
        <tbody>
          {group.segments.map((line) => (
            <BudgetLine
              key={line.segmentId ?? line.segmentName}
              line={line}
              includeCarryOver={includeCarryOver}
              isSavings={group.groupName === "Savings"}
            />
          ))}
        </tbody>
      </Table>
    </section>
  ));
}

export default BudgetTable;
