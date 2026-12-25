import { useCallback, useEffect, useState } from "react";
import { Alert, Button, Spinner } from "react-bootstrap";
import { Link, useParams } from "react-router-dom";
import BalanceHistory from "../components/BalanceHistory";
import { fetchAccountMonth, fetchAccountSummaries } from "../helpers/accounts";
import { thisMonthIso } from "../helpers/budgets";
import { searchTransactions } from "../helpers/transactions";
import { moveLabel } from "../helpers/moves";
import { formatMoney } from "../helpers/utils";
import "./Accounts.css";

const PAGE_SIZE = 25;
const UNCATEGORISED = "Undefined";

function longDate(isoDate) {
  const [year, month, day] = isoDate.split("-").map(Number);
  return new Date(year, month - 1, day).toLocaleDateString("en-GB", {
    day: "numeric",
    month: "long",
    year: "numeric",
  });
}

function shortDate(isoDate) {
  const [year, month, day] = isoDate.split("-").map(Number);
  return new Date(year, month - 1, day).toLocaleDateString("en-GB", {
    day: "numeric",
    month: "short",
    year: year === new Date().getFullYear() ? undefined : "numeric",
  });
}

function signedMoney(amount) {
  return Number(amount) > 0 ? `+${formatMoney(amount)}` : formatMoney(amount);
}

function Account() {
  const { id } = useParams();
  const [account, setAccount] = useState(null);
  const [month, setMonth] = useState(null);
  const [transactions, setTransactions] = useState(null);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(0);
  const [loadingMore, setLoadingMore] = useState(false);
  const [error, setError] = useState("");

  const load = useCallback(() => {
    setError("");
    Promise.all([
      fetchAccountSummaries(),
      fetchAccountMonth(id, thisMonthIso()),
      searchTransactions({ accountId: id, page: 0, size: PAGE_SIZE }),
    ])
      .then(([summaries, loadedMonth, firstPage]) => {
        const found = summaries.find((summary) => String(summary.id) === id);
        if (!found) throw new Error("This account doesn't exist.");
        setAccount(found);
        setMonth(loadedMonth);
        setTransactions(firstPage.content);
        setTotal(firstPage.totalElements);
        setPage(0);
      })
      .catch((err) => setError(err.message));
  }, [id]);

  useEffect(load, [load]);

  const showMore = async () => {
    if (loadingMore) return;
    setLoadingMore(true);
    try {
      const next = await searchTransactions({
        accountId: id,
        page: page + 1,
        size: PAGE_SIZE,
      });
      setTransactions((previous) => [...previous, ...next.content]);
      setPage(page + 1);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoadingMore(false);
    }
  };

  return (
    <div className="account-page">
      <Link to="/accounts" className="d-inline-block mb-3 fw-semibold">
        ‹ Accounts
      </Link>

      {error && <Alert variant="danger">{error}</Alert>}
      {account === null && !error && (
        <Spinner
          animation="border"
          role="status"
          aria-label="Loading account"
        />
      )}

      {account && (
        <>
          <div className="page-header">
            <h1 className="pageTitle">{account.name}</h1>
            <div className="d-flex flex-wrap gap-2">
              <Link
                className="btn btn-outline-primary"
                to={`/accounts/${id}/edit`}
              >
                Edit
              </Link>
              <Link className="btn btn-primary" to={`/import?account=${id}`}>
                Import file
              </Link>
            </div>
          </div>

          <section className="mb-4" aria-label="Balance">
            <div className="text-muted">Balance</div>
            <div className="account-balance">
              {formatMoney(account.balance)}
            </div>
            {account.balanceFromDate && (
              <div className="text-muted">
                Worked out from {formatMoney(account.balanceFrom)} on{" "}
                {longDate(account.balanceFromDate)}
              </div>
            )}
          </section>

          <BalanceHistory
            accountId={id}
            accountType={account.accountType}
            onChanged={load}
          />

          {month && (
            <section
              className="fm-card mb-4"
              aria-labelledby="this-month-heading"
            >
              <h2 id="this-month-heading" className="h5 mb-3">
                This month
              </h2>
              <dl className="account-month">
                <div>
                  <dt>Money in</dt>
                  <dd>{formatMoney(month.moneyIn)}</dd>
                </div>
                <div>
                  <dt>Money out</dt>
                  <dd>{formatMoney(month.moneyOut)}</dd>
                </div>
                <div>
                  <dt>Moved to savings</dt>
                  <dd>{formatMoney(month.movedToSavings)}</dd>
                </div>
              </dl>
            </section>
          )}

          <section
            className="fm-card"
            aria-labelledby="account-transactions-heading"
          >
            <div className="d-flex justify-content-between align-items-baseline gap-2 mb-2">
              <h2 id="account-transactions-heading" className="h5 mb-0">
                Transactions
              </h2>
              <Link to={`/transactions?accountId=${id}`}>
                Categorise on the Transactions page
              </Link>
            </div>
            {transactions !== null && transactions.length === 0 && (
              <p className="text-muted mb-0">
                No transactions yet. Import a file or add one.
              </p>
            )}
            {transactions !== null && transactions.length > 0 && (
              <>
                <div className="table-responsive">
                  <table className="table mb-2">
                    <thead>
                      <tr>
                        <th scope="col">Payee</th>
                        <th scope="col">Date</th>
                        <th scope="col">Segment</th>
                        <th scope="col" className="text-end">
                          Amount
                        </th>
                      </tr>
                    </thead>
                    <tbody>
                      {transactions.map((transaction) => (
                        <tr key={transaction.id}>
                          <th scope="row" className="fw-normal">
                            {transaction.paid_to}
                          </th>
                          <td className="text-nowrap">
                            {shortDate(transaction.date)}
                          </td>
                          <td>
                            <span className="segment-pill">
                              {moveLabel(transaction) ??
                                (transaction.segment === UNCATEGORISED
                                  ? "Uncategorised"
                                  : transaction.segment) +
                                  (transaction.type === "TRANSFER"
                                    ? ", transfer"
                                    : "")}
                            </span>
                          </td>
                          <td
                            className={`text-end text-nowrap${
                              Number(transaction.amount) > 0
                                ? " text-success"
                                : ""
                            }`}
                          >
                            {signedMoney(transaction.amount)}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
                <div className="d-flex align-items-center gap-3">
                  <span className="text-muted">
                    {transactions.length} of {total}
                  </span>
                  {transactions.length < total && (
                    <Button
                      variant="outline-primary"
                      onClick={showMore}
                      disabled={loadingMore}
                    >
                      Show more
                    </Button>
                  )}
                </div>
              </>
            )}
          </section>
        </>
      )}
    </div>
  );
}

export default Account;
