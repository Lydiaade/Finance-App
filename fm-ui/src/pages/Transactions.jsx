import { useCallback, useEffect, useRef, useState } from "react";
import { Alert, Button, Form, Spinner } from "react-bootstrap";
import { Link, useSearchParams } from "react-router-dom";
import { BACKEND_URL } from "../config";
import TransactionTypeCell from "../components/TransactionTypeCell";
import { thisMonthIso } from "../helpers/budgets";
import { shiftMonth } from "../helpers/dashboard";
import { activeSegments, segmentGroups } from "../helpers/segments";
import { updateTransactionSegment } from "../helpers/transactionSegments";
import { searchTransactions } from "../helpers/transactions";
import {
  dismissMove,
  fetchMoveSuggestions,
  linkClearMoves,
  linkMove,
  setTransferAccount,
} from "../helpers/moves";
import { formatIsoDateForDisplay, formatMoney } from "../helpers/utils";
import "./Transactions.css";

const PAGE_SIZE = 25;
const UNCATEGORISED = "Undefined";
const MONTHS_BACK = 24;
const CARDS_SHOWN_AT_FIRST = 5;
const MAX_PAGES_KEPT = 4;

function longMonth(isoMonth) {
  const [year, month] = isoMonth.split("-").map(Number);
  return new Date(year, month - 1, 1).toLocaleString("en-GB", {
    month: "long",
    year: "numeric",
  });
}

// "27 Jan", with the year added when it isn't this year.
function shortDate(isoDate) {
  const [year, month, day] = isoDate.split("-").map(Number);
  return new Date(year, month - 1, day).toLocaleDateString("en-GB", {
    day: "numeric",
    month: "short",
    year: year === new Date().getFullYear() ? undefined : "numeric",
  });
}

// Money in is shown with a plus, as on the design.
function signedMoney(amount) {
  return Number(amount) > 0 ? `+${formatMoney(amount)}` : formatMoney(amount);
}

const MOVE_PREFIX = "move:";

function dayMonth(isoDate) {
  const [year, month, day] = isoDate.split("-").map(Number);
  return new Date(year, month - 1, day).toLocaleDateString("en-GB", {
    day: "numeric",
    month: "long",
  });
}

// "Moved to" (money out) or "Moved from" (money in) each of your other accounts.
function MoveOptions({ accounts, transaction }) {
  const others = accounts.filter(
    (account) => account.name !== transaction.accountName
  );
  if (others.length === 0) return null;
  const word = Number(transaction.amount) < 0 ? "to" : "from";
  return (
    <optgroup label="Moved between your accounts">
      {others.map((account) => (
        <option key={account.id} value={`${MOVE_PREFIX}${account.id}`}>
          Moved {word} {account.name}
        </option>
      ))}
    </optgroup>
  );
}

function choiceFor(transaction) {
  if (transaction.transferAccountId)
    return `${MOVE_PREFIX}${transaction.transferAccountId}`;
  return transaction.segment === UNCATEGORISED ? "" : transaction.segment;
}

function SegmentOptions({ segments, current }) {
  const groups = segmentGroups(segments);
  const known = segments.some((segment) => segment.name === current);
  return (
    <>
      {current && current !== UNCATEGORISED && !known && (
        <option value={current}>{current}</option>
      )}
      {groups.map((group) => (
        <optgroup key={group.name} label={group.name}>
          {group.segments.map((segment) => (
            <option key={segment.id} value={segment.name}>
              {segment.name}
            </option>
          ))}
        </optgroup>
      ))}
    </>
  );
}

// A payment to categorise: choosing a segment saves it, and remembers it for the payee unless
// "Always use this" is unticked.
function CategoriseCard({ transaction, segments, accounts, onSave, busy }) {
  const [remember, setRemember] = useState(true);
  return (
    <li className="categorise-card">
      <div className="d-flex justify-content-between gap-2 fw-semibold">
        <span>{transaction.paid_to}</span>
        <span>{signedMoney(transaction.amount)}</span>
      </div>
      <div
        className="text-muted small"
        title={formatIsoDateForDisplay(transaction.date)}
      >
        {shortDate(transaction.date)}, {transaction.accountName}
      </div>
      <Form.Select
        className="mt-2"
        aria-label={`Segment for ${
          transaction.paid_to
        } on ${formatIsoDateForDisplay(transaction.date)}`}
        value=""
        disabled={busy}
        onChange={(event) => onSave(transaction, event.target.value, remember)}
      >
        <option value="">Choose a segment</option>
        <SegmentOptions segments={segments} />
        <MoveOptions accounts={accounts} transaction={transaction} />
      </Form.Select>
      <Form.Check
        className="mt-2"
        id={`remember-${transaction.id}`}
        label={`Always use this for ${transaction.paid_to}`}
        checked={remember}
        onChange={(event) => setRemember(event.target.checked)}
        disabled={busy}
      />
    </li>
  );
}

function Transactions() {
  const [searchText, setSearchText] = useState("");
  const [search, setSearch] = useState("");
  const [month, setMonth] = useState("");
  const [searchParams] = useSearchParams();
  const [accountId, setAccountId] = useState(
    searchParams.get("accountId") ?? ""
  );
  const [segment, setSegment] = useState("");
  const [accounts, setAccounts] = useState([]);
  const [segments, setSegments] = useState([]);
  const [rows, setRows] = useState(null);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(0);
  const [toCategorise, setToCategorise] = useState([]);
  const [toCategoriseTotal, setToCategoriseTotal] = useState(0);
  const [suggestions, setSuggestions] = useState([]);
  const [loadingMore, setLoadingMore] = useState(false);
  const [showAllCards, setShowAllCards] = useState(false);
  const [busyId, setBusyId] = useState(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [matching, setMatching] = useState(false);
  const latestRequest = useRef(0);
  const pagesShown = useRef(1);

  useEffect(() => {
    if (searchText.trim() === search) return undefined;
    const timer = setTimeout(() => setSearch(searchText.trim()), 300);
    return () => clearTimeout(timer);
  }, [searchText, search]);

  useEffect(() => {
    fetch(`${BACKEND_URL}/accounts`)
      .then((response) => response.json())
      .then((data) => setAccounts(Array.isArray(data) ? data : []))
      .catch(() => setAccounts([]));
    fetch(`${BACKEND_URL}/segments`)
      .then((response) => response.json())
      .then((data) =>
        setSegments(Array.isArray(data) ? activeSegments(data) : [])
      )
      .catch(() => setSegments([]));
  }, []);

  const showCards = segment === "" || segment === UNCATEGORISED;
  const showTable = segment !== UNCATEGORISED;

  // Loads the list again, plus the payments to categorise, for the current filters. After a save
  // it keeps as many pages as were showing (up to the largest page the server allows), so "Show
  // more" doesn't jump back to the top.
  const load = useCallback(
    (keepPages = false) => {
      const request = ++latestRequest.current;
      const filters = { search, month, accountId };
      const pages = keepPages
        ? Math.min(pagesShown.current, MAX_PAGES_KEPT)
        : 1;
      setError("");
      const listRequest = showTable
        ? searchTransactions({
            ...filters,
            page: 0,
            size: pages * PAGE_SIZE,
            segment,
            uncategorised: segment ? null : false,
          })
        : Promise.resolve({ content: [], totalElements: 0 });
      const cardsRequest = showCards
        ? searchTransactions({
            ...filters,
            page: 0,
            size: 100,
            uncategorised: true,
          })
        : Promise.resolve({ content: [], totalElements: 0 });
      const suggestionsRequest = fetchMoveSuggestions().catch(() => []);
      Promise.all([listRequest, cardsRequest, suggestionsRequest])
        .then(([list, cards, moves]) => {
          if (request !== latestRequest.current) return;
          setRows(list.content);
          setTotal(list.totalElements);
          setPage(pages - 1);
          pagesShown.current = pages;
          setToCategorise(cards.content);
          setToCategoriseTotal(cards.totalElements);
          setSuggestions(moves);
        })
        .catch((err) => {
          if (request === latestRequest.current) setError(err.message);
        });
    },
    [search, month, accountId, segment, showCards, showTable]
  );

  const refresh = useCallback(() => load(true), [load]);

  useEffect(() => {
    setRows(null);
    load();
  }, [load]);

  const showMore = async () => {
    if (loadingMore) return;
    const request = latestRequest.current;
    setLoadingMore(true);
    try {
      const next = await searchTransactions({
        search,
        month,
        accountId,
        segment,
        uncategorised: segment ? null : false,
        page: page + 1,
        size: PAGE_SIZE,
      });
      if (request !== latestRequest.current) return;
      setRows((previous) => [...previous, ...next.content]);
      setPage(page + 1);
      pagesShown.current = page + 2;
    } catch (err) {
      setError(err.message);
    } finally {
      setLoadingMore(false);
    }
  };

  // A segment, or "Moved to/from" one of your accounts.
  const saveSegment = async (transaction, choice, remember) => {
    if (!choice || choice === choiceFor(transaction)) return;
    setBusyId(transaction.id);
    setError("");
    setNotice("");
    try {
      if (choice.startsWith(MOVE_PREFIX)) {
        await setTransferAccount(
          transaction.id,
          Number(choice.slice(MOVE_PREFIX.length)),
          remember
        );
      } else {
        const { updatedTransactionCount: others } =
          await updateTransactionSegment(
            transaction.id,
            choice,
            false,
            remember
          );
        if (others > 0) {
          setNotice(
            `${choice} also used for ${others} other uncategorised ${
              others === 1 ? "payment" : "payments"
            } to ${transaction.paid_to}.`
          );
        }
      }
      refresh();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusyId(null);
    }
  };

  const matchMoves = async () => {
    setMatching(true);
    setError("");
    setNotice("");
    try {
      const linked = await linkClearMoves();
      setNotice(
        linked === 0
          ? "No more clear matches between your accounts."
          : `Linked ${linked} ${
              linked === 1 ? "move" : "moves"
            } between your accounts.`
      );
      refresh();
    } catch (err) {
      setError(err.message);
    } finally {
      setMatching(false);
    }
  };

  const answerSuggestion = async (suggestion, link) => {
    setBusyId(suggestion.out.id);
    setError("");
    try {
      if (link) {
        await linkMove(suggestion.out.id, suggestion.in.id);
      } else {
        await dismissMove(suggestion.out.id, suggestion.in.id);
      }
      refresh();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusyId(null);
    }
  };

  const monthOptions = Array.from({ length: MONTHS_BACK }, (_, index) =>
    shiftMonth(thisMonthIso(), -index)
  );
  const cards = showAllCards
    ? toCategorise
    : toCategorise.slice(0, CARDS_SHOWN_AT_FIRST);

  return (
    <div className="transactions-page">
      <div className="page-header">
        <h1 className="pageTitle">Transactions</h1>
        <div className="d-flex flex-wrap gap-2">
          <Button
            variant="outline-primary"
            onClick={matchMoves}
            disabled={matching}
          >
            {matching ? "Matching…" : "Match moves"}
          </Button>
          <Link className="btn btn-outline-primary" to="/addTransaction">
            Add one
          </Link>
          <Link className="btn btn-primary" to="/import">
            Import file
          </Link>
        </div>
      </div>

      <div className="transaction-filters">
        <Form.Control
          type="search"
          placeholder="Search payee or note"
          aria-label="Search"
          value={searchText}
          onChange={(event) => setSearchText(event.target.value)}
        />
        <Form.Select
          aria-label="Month"
          value={month}
          onChange={(event) => setMonth(event.target.value)}
        >
          <option value="">All months</option>
          {monthOptions.map((option) => (
            <option key={option} value={option}>
              {longMonth(option)}
            </option>
          ))}
        </Form.Select>
        <Form.Select
          aria-label="Account"
          value={accountId}
          onChange={(event) => setAccountId(event.target.value)}
        >
          <option value="">All accounts</option>
          {accounts.map((account) => (
            <option key={account.id} value={account.id}>
              {account.name}
            </option>
          ))}
        </Form.Select>
        <Form.Select
          aria-label="Segment"
          value={segment}
          onChange={(event) => setSegment(event.target.value)}
        >
          <option value="">All segments</option>
          <option value={UNCATEGORISED}>Uncategorised</option>
          <SegmentOptions segments={segments} />
        </Form.Select>
      </div>

      {error && (
        <Alert variant="danger">
          {error}{" "}
          <Button size="sm" variant="outline-danger" onClick={() => load()}>
            Retry
          </Button>
        </Alert>
      )}
      {notice && (
        <Alert variant="success" role="status">
          {notice}
        </Alert>
      )}
      {rows === null && !error && (
        <Spinner
          animation="border"
          role="status"
          aria-label="Loading transactions"
        />
      )}

      {rows !== null && suggestions.length > 0 && (
        <section
          className="move-suggestions fm-card mb-4"
          aria-labelledby="move-suggestions-heading"
        >
          <h2 id="move-suggestions-heading" className="h5">
            {suggestions.length === 1
              ? "1 looks like a move between your accounts"
              : `${suggestions.length} look like moves between your accounts`}
          </h2>
          <ul className="move-suggestion-list">
            {suggestions.map((suggestion) => (
              <li key={`${suggestion.out.id}-${suggestion.in.id}`}>
                <div>
                  <div className="fw-semibold">
                    {suggestion.out.accountName} → {suggestion.in.accountName}
                  </div>
                  <div className="text-muted small">
                    {formatMoney(Math.abs(Number(suggestion.out.amount)))} out
                    on {dayMonth(suggestion.out.date)}, and{" "}
                    {formatMoney(Number(suggestion.in.amount))} in on{" "}
                    {dayMonth(suggestion.in.date)}
                  </div>
                </div>
                <div className="d-flex gap-2">
                  <Button
                    size="sm"
                    onClick={() => answerSuggestion(suggestion, true)}
                    disabled={busyId === suggestion.out.id}
                  >
                    Link them
                  </Button>
                  <Button
                    size="sm"
                    variant="outline-secondary"
                    onClick={() => answerSuggestion(suggestion, false)}
                    disabled={busyId === suggestion.out.id}
                  >
                    Not the same
                  </Button>
                </div>
              </li>
            ))}
          </ul>
          <p className="text-muted small mb-0">
            Linking keeps it out of your income and spending.
          </p>
        </section>
      )}

      {rows !== null && showCards && toCategorise.length > 0 && (
        <section
          className="to-categorise"
          aria-labelledby="to-categorise-heading"
        >
          <h2 id="to-categorise-heading" className="h5">
            {toCategoriseTotal} to categorise
          </h2>
          <ul className="categorise-cards">
            {cards.map((transaction) => (
              <CategoriseCard
                key={transaction.id}
                transaction={transaction}
                segments={segments}
                accounts={accounts}
                onSave={saveSegment}
                busy={busyId === transaction.id}
              />
            ))}
          </ul>
          {!showAllCards && toCategorise.length > CARDS_SHOWN_AT_FIRST && (
            <Button
              variant="link"
              className="px-0"
              onClick={() => setShowAllCards(true)}
            >
              Show all {toCategorise.length} to categorise
            </Button>
          )}
        </section>
      )}

      {rows !== null && showTable && (
        <section className="transaction-list" aria-label="Transactions">
          {rows.length === 0 ? (
            <p className="mb-0 text-muted">
              No transactions match these filters.
            </p>
          ) : (
            <>
              <table className="table transaction-rows">
                <thead>
                  <tr>
                    <th scope="col">Payee</th>
                    <th scope="col">Date</th>
                    <th scope="col">Account</th>
                    <th scope="col">Segment</th>
                    <th scope="col">Type</th>
                    <th scope="col" className="text-end">
                      Amount
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {rows.map((transaction) => (
                    <tr key={transaction.id}>
                      <th scope="row" className="fw-normal">
                        {transaction.paid_to}
                        {transaction.memo && (
                          <div className="small text-muted">
                            {transaction.memo}
                          </div>
                        )}
                      </th>
                      <td data-label="Date" className="text-nowrap">
                        {shortDate(transaction.date)}
                      </td>
                      <td data-label="Account">{transaction.accountName}</td>
                      <td>
                        <Form.Select
                          size="sm"
                          aria-label={`Segment for ${
                            transaction.paid_to
                          } on ${formatIsoDateForDisplay(transaction.date)}`}
                          value={choiceFor(transaction)}
                          disabled={busyId === transaction.id}
                          onChange={(event) =>
                            saveSegment(transaction, event.target.value, true)
                          }
                        >
                          {choiceFor(transaction) === "" && (
                            <option value="">Choose a segment</option>
                          )}
                          <SegmentOptions
                            segments={segments}
                            current={
                              transaction.transferAccountId
                                ? null
                                : transaction.segment
                            }
                          />
                          <MoveOptions
                            accounts={accounts}
                            transaction={transaction}
                          />
                        </Form.Select>
                      </td>
                      <td>
                        <TransactionTypeCell
                          transaction={transaction}
                          onTypeUpdated={refresh}
                        />
                      </td>
                      <td className="text-end transaction-amount">
                        {signedMoney(transaction.amount)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
              <div className="d-flex align-items-center gap-3">
                <span className="text-muted">
                  {rows.length} of {total}
                </span>
                {rows.length < total && (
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
      )}
    </div>
  );
}

export default Transactions;
