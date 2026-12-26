import { barParts, moneyIn } from "../helpers/month";
import { formatMoney } from "../helpers/utils";

function percentOf(amount, total) {
  return total > 0 ? `${Math.round((amount / total) * 100)}%` : "—";
}

// The four amounts that share out the money that came in, and the bar that shows them.
// lead shows "Left over this month" above the bar; this month leads with left to spend instead.
// period is "month" or "year", for the wording.
function MoneyBar({ summary, spendingBudget, lead = true, period = "month" }) {
  const income = moneyIn(summary);
  const leftOver = Number(summary.leftOver);
  const overspent = leftOver < 0;
  const parts = barParts(summary);

  const notes = {
    tithe: `from ${formatMoney(income)} in`,
    spent:
      spendingBudget === null
        ? "No budgets set"
        : `of ${formatMoney(spendingBudget)} budget`,
    saved:
      summary.savingsRate === null
        ? `No take-home pay this ${period}`
        : `${Math.round(Number(summary.savingsRate) * 100)}% of take-home pay`,
    leftOver: overspent
      ? "More went out than came in"
      : `${percentOf(leftOver, income)} of money in`,
  };
  const amounts = {
    tithe: Number(summary.tithe),
    spent: Number(summary.spending),
    saved: Number(summary.saved),
    leftOver,
  };

  return (
    <section aria-label="Where the money went" className="month-money">
      {lead && (
        <>
          <p className="month-money-label">Left over this month</p>
          <p className={`month-money-total ${overspent ? "text-danger" : ""}`}>
            {formatMoney(leftOver)}
          </p>
        </>
      )}
      <div className="money-bar" aria-hidden="true">
        {parts
          .filter((part) => part.percent > 0)
          .map((part) => (
            <span
              key={part.key}
              className={`money-bar-part money-bar-${part.key}`}
              style={{ width: `${part.percent}%` }}
            />
          ))}
      </div>
      <dl className="money-legend">
        {["tithe", "spent", "saved", "leftOver"].map((key) => (
          <div key={key} className="money-legend-item">
            <dt>
              <span
                className={`money-swatch money-bar-${key}`}
                aria-hidden="true"
              />
              {
                {
                  tithe: "Tithe",
                  spent: "Spent",
                  saved: "Saved",
                  leftOver: "Left over",
                }[key]
              }
            </dt>
            <dd
              className={key === "leftOver" && overspent ? "text-danger" : ""}
            >
              {formatMoney(amounts[key])}
            </dd>
            <dd className="money-legend-note">{notes[key]}</dd>
          </div>
        ))}
      </dl>
    </section>
  );
}

export default MoneyBar;
