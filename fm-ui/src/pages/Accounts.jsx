import { useCallback, useEffect, useState } from "react";
import { Alert, Badge, Button, Spinner } from "react-bootstrap";
import { Link } from "react-router-dom";
import {
  ACCOUNT_GROUPS,
  accountGroup,
  fetchAccountSummaries,
  fetchNetWorth,
} from "../helpers/accounts";
import { formatMoney } from "../helpers/utils";
import IsaAllowance from "../components/IsaAllowance";
import "./Accounts.css";

function shortDate(isoDate) {
  const [year, month, day] = isoDate.slice(0, 10).split("-").map(Number);
  return new Date(year, month - 1, day).toLocaleDateString("en-GB", {
    day: "numeric",
    month: "short",
    year: year === new Date().getFullYear() ? undefined : "numeric",
  });
}

// "Barclays, imported 20 Dec", or "updated" with the balance date for accounts never imported.
function accountDetail(account) {
  const when = account.lastImportedAt
    ? `imported ${shortDate(account.lastImportedAt)}`
    : account.balanceFromDate
    ? `updated ${shortDate(account.balanceFromDate)}`
    : null;
  const parts = [account.bankName, when].filter(Boolean);
  if (parts.length === 0) return null;
  const text = parts.join(", ");
  return text.charAt(0).toUpperCase() + text.slice(1);
}

function Accounts() {
  const [accounts, setAccounts] = useState(null);
  const [netWorth, setNetWorth] = useState(null);
  const [error, setError] = useState("");

  const load = useCallback(() => {
    setError("");
    Promise.all([fetchAccountSummaries(), fetchNetWorth()])
      .then(([summaries, worth]) => {
        setAccounts(summaries);
        setNetWorth(worth.netWorth);
      })
      .catch((err) => setError(err.message));
  }, []);

  useEffect(load, [load]);

  // Accounts that were the old ISA type, waiting for their type and kind of ISA to be chosen.
  const isasToCheck = (accounts ?? []).filter(
    (account) => account.isaKind === "NOT_SET"
  );

  const groups = ACCOUNT_GROUPS.map((name) => {
    const inGroup = (accounts ?? []).filter(
      (account) => accountGroup(account.accountType) === name
    );
    const total =
      inGroup.reduce(
        (sum, account) => sum + Math.round(Number(account.balance) * 100),
        0
      ) / 100;
    return { name, accounts: inGroup, total };
  }).filter((group) => group.accounts.length > 0);

  return (
    <div className="accounts-page">
      <div className="page-header">
        <h1 className="pageTitle">Accounts</h1>
        <Link className="btn btn-primary" to="/accounts/new">
          Add account
        </Link>
      </div>

      {error && (
        <Alert variant="danger">
          {error}{" "}
          <Button size="sm" variant="outline-danger" onClick={load}>
            Retry
          </Button>
        </Alert>
      )}
      {accounts === null && !error && (
        <Spinner
          animation="border"
          role="status"
          aria-label="Loading accounts"
        />
      )}
      {accounts !== null && accounts.length > 0 && netWorth !== null && (
        <div className="accounts-overview mb-4">
          <section className="net-worth" aria-label="Net worth">
            <div className="text-muted">Net worth</div>
            <div className="account-balance">{formatMoney(netWorth)}</div>
            <div className="text-muted small">
              Everything you have, minus loans and card balances.
            </div>
          </section>
          <IsaAllowance />
        </div>
      )}
      {isasToCheck.length > 0 && (
        <Alert variant="warning" aria-label="ISAs to check">
          <p className="mb-2">
            Choose whether{" "}
            {isasToCheck.length === 1 ? "this ISA holds" : "these ISAs hold"}{" "}
            savings or investments, and the kind of ISA. Until then{" "}
            {isasToCheck.length === 1 ? "it's" : "they're"} shown under Savings
            and still count towards your allowance.
          </p>
          <ul className="mb-0">
            {isasToCheck.map((account) => (
              <li key={account.id}>
                <Link to={`/accounts/${account.id}/edit`}>{account.name}</Link>
              </li>
            ))}
          </ul>
        </Alert>
      )}
      {accounts !== null && accounts.length === 0 && (
        <section className="fm-card">
          <p className="mb-0">
            No accounts yet. Add one to start importing your bank files.
          </p>
        </section>
      )}

      {groups.map((group) => (
        <section
          key={group.name}
          className="fm-card account-group"
          aria-label={group.name}
        >
          <div className="account-group-header">
            <h2 className="h5 mb-0">{group.name}</h2>
            <span className="account-group-total">
              {formatMoney(group.total)}
            </span>
          </div>
          <ul className="account-rows">
            {group.accounts.map((account) => (
              <li key={account.id}>
                <Link to={`/accounts/${account.id}`} className="account-row">
                  <div>
                    <div className="account-row-name">
                      {account.name}
                      {account.isaKind && (
                        <Badge bg="success" className="ms-2">
                          ISA
                        </Badge>
                      )}
                      {account.mainAccount && (
                        <Badge bg="light" text="dark" className="ms-2">
                          Main
                        </Badge>
                      )}
                    </div>
                    {accountDetail(account) && (
                      <div className="account-row-detail">
                        {accountDetail(account)}
                      </div>
                    )}
                  </div>
                  <span className="account-row-balance">
                    {formatMoney(account.balance)}
                  </span>
                </Link>
              </li>
            ))}
          </ul>
        </section>
      ))}
    </div>
  );
}

export default Accounts;
