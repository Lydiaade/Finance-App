import { useCallback, useEffect, useState } from "react";
import { Alert, Button, Form } from "react-bootstrap";
import {
  deleteBalance,
  fetchBalanceHistory,
  isOwedType,
  recordBalance,
  toStoredBalance,
} from "../helpers/accounts";
import { formatMoney } from "../helpers/utils";

function todayIso() {
  const now = new Date();
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(
    2,
    "0"
  )}-${String(now.getDate()).padStart(2, "0")}`;
}

function longDate(isoDate) {
  const [year, month, day] = isoDate.split("-").map(Number);
  return new Date(year, month - 1, day).toLocaleDateString("en-GB", {
    day: "numeric",
    month: "long",
    year: "numeric",
  });
}

// Balances entered for the account, newest first, with a form to add one. The latest is what the
// account's balance is worked out from, so a pension or loan can be kept up to date by hand.
function BalanceHistory({ accountId, accountType, onChanged }) {
  const [history, setHistory] = useState(null);
  const [adding, setAdding] = useState(false);
  const [balance, setBalance] = useState("");
  const [date, setDate] = useState(todayIso());
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const load = useCallback(() => {
    fetchBalanceHistory(accountId)
      .then(setHistory)
      .catch((err) => setError(err.message));
  }, [accountId]);

  useEffect(load, [load]);

  const run = async (action) => {
    setBusy(true);
    setError("");
    try {
      await action();
      load();
      onChanged();
      return true;
    } catch (err) {
      setError(err.message);
      return false;
    } finally {
      setBusy(false);
    }
  };

  const save = async (event) => {
    event.preventDefault();
    if (balance === "" || Number.isNaN(Number(balance))) {
      setError("Enter the balance, or 0.");
      return;
    }
    if (
      await run(() =>
        recordBalance(accountId, toStoredBalance(accountType, balance), date)
      )
    ) {
      setAdding(false);
      setBalance("");
      setDate(todayIso());
    }
  };

  return (
    <section className="fm-card mb-4" aria-labelledby="balance-history-heading">
      <div className="d-flex justify-content-between align-items-baseline gap-2 mb-2">
        <h2 id="balance-history-heading" className="h5 mb-0">
          Balance history
        </h2>
        {!adding && (
          <Button
            variant="outline-primary"
            size="sm"
            onClick={() => setAdding(true)}
          >
            Update balance
          </Button>
        )}
      </div>

      {adding && (
        <Form onSubmit={save} className="mb-3">
          <div className="account-form-grid">
            <Form.Group controlId="new-balance">
              <Form.Label>
                {isOwedType(accountType) ? "Amount you owe (£)" : "Balance (£)"}
              </Form.Label>
              <Form.Control
                type="number"
                step="0.01"
                value={balance}
                onChange={(event) => setBalance(event.target.value)}
                disabled={busy}
                aria-describedby="new-balance-help"
                autoFocus
              />
              <Form.Text id="new-balance-help">
                {isOwedType(accountType)
                  ? "If it's in credit, enter it as a minus. "
                  : "Enter an overdraft as a minus. "}
                The balance at the end of that day.
              </Form.Text>
            </Form.Group>
            <Form.Group controlId="new-balance-date">
              <Form.Label>On</Form.Label>
              <Form.Control
                type="date"
                value={date}
                max={todayIso()}
                onChange={(event) => setDate(event.target.value)}
                disabled={busy}
              />
            </Form.Group>
          </div>
          <div className="d-flex gap-2 mt-3">
            <Button type="submit" disabled={busy}>
              Save balance
            </Button>
            <Button
              variant="outline-secondary"
              onClick={() => setAdding(false)}
              disabled={busy}
            >
              Cancel
            </Button>
          </div>
        </Form>
      )}

      {error && <Alert variant="danger">{error}</Alert>}
      {history !== null && history.length === 0 && (
        <p className="text-muted mb-0">
          No balances entered since the account was added. Transactions you
          import or add keep the balance up to date; for accounts without files,
          update it here.
        </p>
      )}
      {history !== null && history.length > 0 && (
        <ul className="account-rows">
          {history.map((entry) => (
            <li key={entry.id} className="account-row">
              <span>{longDate(entry.balanceDate)}</span>
              <span className="d-flex align-items-center gap-3">
                <span className="account-row-balance">
                  {formatMoney(entry.balance)}
                </span>
                <Button
                  variant="link"
                  size="sm"
                  className="text-danger p-0"
                  aria-label={`Delete the balance on ${longDate(
                    entry.balanceDate
                  )}`}
                  onClick={() => run(() => deleteBalance(accountId, entry.id))}
                  disabled={busy}
                >
                  Delete
                </Button>
              </span>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

export default BalanceHistory;
