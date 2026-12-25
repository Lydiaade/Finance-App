import { Table } from "react-bootstrap";
import { shade, shortMonth, wholePounds } from "../helpers/year";
import { formatMoney } from "../helpers/utils";

// Where the year's spending went: each segment's total, then each month in whole pounds.
function YearSpending({ year }) {
  const segments = year.segments;
  if (segments.length === 0) return null;
  const total = segments.reduce(
    (sum, segment) => sum + Number(segment.total),
    0
  );
  const largestTotal = Math.max(
    ...segments.map((segment) => Number(segment.total))
  );
  const months = year.months.slice(0, year.monthsSoFar);
  const largestMonth = Math.max(
    1,
    ...segments.flatMap((segment) =>
      segment.months
        .slice(0, year.monthsSoFar)
        .map((amount) => Number(amount ?? 0))
    )
  );
  const monthTotals = months.map((_, index) =>
    segments.reduce(
      (sum, segment) => sum + Number(segment.months[index] ?? 0),
      0
    )
  );

  return (
    <>
      <section
        className="month-card year-card"
        aria-labelledby="segments-heading"
      >
        <h2 id="segments-heading" className="h5 mb-0">
          Where your spending went
        </h2>
        <p className="text-muted">
          {formatMoney(total)}
          {year.monthsSoFar < year.months.length ? " so far" : ""}
        </p>
        <ul className="year-segment-bars">
          {segments.map((segment) => {
            const amount = Number(segment.total);
            return (
              <li key={segment.segmentName}>
                <span className="year-segment-name">{segment.segmentName}</span>
                <span className="year-segment-track" aria-hidden="true">
                  <span
                    className="year-segment-bar"
                    style={{
                      width: `${Math.max(0, amount / largestTotal) * 100}%`,
                    }}
                  />
                </span>
                <span className="year-segment-amount">
                  {formatMoney(amount)}{" "}
                  <span className="text-muted">
                    {total > 0 ? Math.round((amount / total) * 100) : 0}%
                  </span>
                </span>
              </li>
            );
          })}
        </ul>
      </section>

      <section
        className="month-card year-card"
        aria-labelledby="by-month-heading"
      >
        <h2 id="by-month-heading" className="h5 mb-0">
          Spending by month
        </h2>
        <p className="text-muted">In whole pounds. Darker means more.</p>
        <Table responsive className="year-heat-table mb-0">
          <thead>
            <tr>
              <th scope="col">Segment</th>
              {months.map((month) => (
                <th scope="col" key={month} className="text-end">
                  {shortMonth(month)}
                </th>
              ))}
              <th scope="col" className="text-end">
                Total
              </th>
            </tr>
          </thead>
          <tbody>
            {segments.map((segment) => (
              <tr key={segment.segmentName}>
                <th scope="row" className="fw-normal">
                  {segment.segmentName}
                </th>
                {months.map((month, index) => {
                  const amount = segment.months[index];
                  return (
                    <td
                      key={month}
                      className="text-end"
                      style={{ "--heat": shade(amount, largestMonth) }}
                    >
                      {amount === null ? "–" : wholePounds(amount)}
                    </td>
                  );
                })}
                <td className="text-end fw-semibold">
                  {wholePounds(segment.total)}
                </td>
              </tr>
            ))}
          </tbody>
          <tfoot>
            <tr>
              <th scope="row">All spending</th>
              {monthTotals.map((amount, index) => (
                <td key={months[index]} className="text-end fw-semibold">
                  {wholePounds(amount)}
                </td>
              ))}
              <td className="text-end fw-semibold">{wholePounds(total)}</td>
            </tr>
          </tfoot>
        </Table>
      </section>
    </>
  );
}

export default YearSpending;
