import { formatMoney } from "../helpers/utils";

function signed(amount) {
  const value = Number(amount);
  return `${value > 0 ? "+" : ""}${formatMoney(value)}`;
}

// What made up the change in net worth over the year.
function NetWorthChanges({ year, since }) {
  if (year.netWorthChange === null || year.changes.length === 0) return null;
  return (
    <section className="month-card year-card" aria-labelledby="changes-heading">
      <h2 id="changes-heading" className="h5 mb-0">
        What changed it
      </h2>
      <p className="text-muted">
        {signed(year.netWorthChange)} since {since}
      </p>
      <dl className="year-rows">
        {year.changes.map((change) => (
          <div key={change.label} className="year-row">
            <dt className="fw-normal">{change.label}</dt>
            <dd className="fw-semibold mb-0">{signed(change.amount)}</dd>
          </div>
        ))}
      </dl>
      <p className="text-muted small mb-0">
        Moving money between your own accounts doesn’t change your net worth.
      </p>
    </section>
  );
}

export default NetWorthChanges;
