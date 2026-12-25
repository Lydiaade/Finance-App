import { formatMoney } from "../helpers/utils";

function longDay(month, day) {
  const [year, monthNumber] = month.split("-").map(Number);
  return new Date(year, monthNumber - 1, day).toLocaleDateString("en-GB", {
    day: "numeric",
    month: "long",
  });
}

function perDayText(perDay) {
  if (perDay >= 1)
    return `About ${formatMoney(Math.round(perDay)).replace(".00", "")} a day`;
  if (perDay > 0) return "Less than £1 a day";
  return "Nothing left to spend";
}

// This month's lead: what's left to spend in the spread budgets, and about how much a day.
function LeftToSpend({ month, left }) {
  const [year, monthNumber] = month.split("-").map(Number);
  const lastDay = new Date(year, monthNumber, 0).getDate();
  const setAsideText = left.setAside
    .map((line) => `${formatMoney(line.left)} for ${line.name}`)
    .join(" and ");
  return (
    <section className="left-to-spend" aria-label="Left to spend this month">
      <p className="month-money-label">Left to spend this month</p>
      <p className={`month-money-total ${left.total < 0 ? "text-danger" : ""}`}>
        {formatMoney(left.total)}
      </p>
      {left.perDay !== null && (
        <p className="fw-semibold mb-1">
          {perDayText(left.perDay)} until {longDay(month, lastDay)}
        </p>
      )}
      <p className="text-muted">
        {formatMoney(left.inBudgets)} left in your budgets
        {setAsideText ? `, minus ${setAsideText} set aside` : ""}
      </p>
    </section>
  );
}

export default LeftToSpend;
