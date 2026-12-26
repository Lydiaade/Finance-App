import { Table } from "react-bootstrap";
import {
  CartesianGrid,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import {
  chartAccounts,
  chartRows,
  endLabel,
  startLabel,
} from "../helpers/year";
import { formatMoney } from "../helpers/utils";

function poundsTick(value) {
  if (Math.abs(value) >= 1000)
    return `£${Math.round(value / 100) / 10}k`.replace(".0k", "k");
  return `£${value}`;
}

function signed(amount) {
  if (amount === null) return "–";
  const value = Number(amount);
  return `${value > 0 ? "+" : ""}${formatMoney(value)}`;
}

function money(amount) {
  return amount === null ? "–" : formatMoney(amount);
}

function ChartTooltip({ active, payload, label }) {
  if (!active || !payload?.length) return null;
  return (
    <div className="year-tooltip">
      <div className="fw-semibold mb-1">
        {label === "Start" ? "Start of the year" : `End of ${label}`}
      </div>
      {payload
        .filter((item) => item.value !== null && item.value !== undefined)
        .map((item) => (
          <div
            key={item.dataKey}
            className="d-flex justify-content-between gap-3"
          >
            <span>
              <span
                className="year-swatch"
                style={{ background: item.color }}
                aria-hidden="true"
              />
              {item.name}
            </span>
            <span>{formatMoney(item.value)}</span>
          </div>
        ))}
    </div>
  );
}

// What each account held at the end of each month, drawn for what you have and listed for all.
function AccountsYear({ year }) {
  const drawn = chartAccounts(year.accounts);
  const colours = Object.fromEntries(
    drawn.map((account) => [account.id, account.colour])
  );
  const rows = chartRows(year, drawn);
  const hasOwed = year.accounts.some((account) => account.owed);
  const notDrawn = year.accounts.filter(
    (account) =>
      !account.owed &&
      !colours[account.id] &&
      account.balances.some((balance) => balance !== null)
  );

  return (
    <section
      className="month-card year-card"
      aria-labelledby="accounts-heading"
    >
      <h2 id="accounts-heading" className="h5 mb-0">
        Your accounts
      </h2>
      <p className="text-muted">What each one held at the end of each month</p>
      {drawn.length > 0 && (
        <div
          className="year-chart"
          role="img"
          aria-label="Each account's balance at the end of each month, as in the table below"
        >
          <ResponsiveContainer width="100%" height={300}>
            <LineChart
              data={rows}
              margin={{ top: 8, right: 16, bottom: 0, left: 0 }}
            >
              <CartesianGrid vertical={false} stroke="var(--fm-border)" />
              <XAxis
                dataKey="label"
                tickLine={false}
                axisLine={{ stroke: "var(--fm-border)" }}
                tick={{ fill: "var(--fm-text-muted)", fontSize: 12 }}
              />
              <YAxis
                tickFormatter={poundsTick}
                tickLine={false}
                axisLine={false}
                width={52}
                tick={{ fill: "var(--fm-text-muted)", fontSize: 12 }}
              />
              <Tooltip content={<ChartTooltip />} />
              {drawn.map((account) => (
                <Line
                  key={account.id}
                  dataKey={account.id}
                  name={account.name}
                  stroke={account.colour}
                  strokeWidth={2}
                  dot={{ r: 3, strokeWidth: 0, fill: account.colour }}
                  activeDot={{
                    r: 5,
                    stroke: "var(--fm-surface)",
                    strokeWidth: 2,
                  }}
                  connectNulls={false}
                  isAnimationActive={false}
                />
              ))}
            </LineChart>
          </ResponsiveContainer>
        </div>
      )}
      <Table responsive className="year-accounts-table mb-2">
        <thead>
          <tr>
            <th scope="col">Account</th>
            <th scope="col" className="text-end d-none d-md-table-cell">
              {startLabel(year.start)}
            </th>
            <th scope="col" className="text-end">
              {endLabel(year)}
            </th>
            <th scope="col" className="text-end d-none d-md-table-cell">
              Change
            </th>
          </tr>
        </thead>
        <tbody>
          {year.accounts.map((account) => (
            <tr key={account.id}>
              <th scope="row" className="fw-normal">
                <span
                  className="year-line-swatch"
                  style={{ background: colours[account.id] ?? "transparent" }}
                  aria-hidden="true"
                />
                {account.name}
              </th>
              <td className="text-end d-none d-md-table-cell">
                {money(account.startBalance)}
              </td>
              <td className="text-end">
                {money(account.endBalance)}
                <div className="d-md-none small text-muted">
                  {signed(account.change)}
                </div>
              </td>
              <td className="text-end d-none d-md-table-cell">
                {signed(account.change)}
              </td>
            </tr>
          ))}
        </tbody>
        <tfoot>
          <tr>
            <th scope="row">Net worth</th>
            <td className="text-end fw-semibold d-none d-md-table-cell">
              {money(year.netWorthStart)}
            </td>
            <td className="text-end fw-semibold">
              {money(year.netWorthEnd)}
              <div className="d-md-none small">
                {signed(year.netWorthChange)}
              </div>
            </td>
            <td className="text-end fw-semibold d-none d-md-table-cell">
              {signed(year.netWorthChange)}
            </td>
          </tr>
        </tfoot>
      </Table>
      {hasOwed && (
        <p className="text-muted small mb-0">
          Money you owe isn’t drawn on the chart, but it counts in the total.
        </p>
      )}
      {notDrawn.length > 0 && (
        <p className="text-muted small mb-0">
          {notDrawn.map((account) => account.name).join(", ")}{" "}
          {notDrawn.length === 1 ? "is" : "are"} in the table only, to keep the
          chart readable.
        </p>
      )}
    </section>
  );
}

export default AccountsYear;
