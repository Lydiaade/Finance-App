import { useCallback, useEffect, useState } from "react";
import { Alert, Button, Form, Modal, Spinner } from "react-bootstrap";
import { BACKEND_URL } from "../config";
import SettingsTabs from "../components/SettingsTabs";
import {
  createPayeeRule,
  deletePayeeRule,
  fetchPayeeRules,
  previewPayeeRule,
  updatePayeeRule,
} from "../helpers/payeeRules";
import { activeSegments, segmentGroups } from "../helpers/segments";
import "./PayeeRules.css";

const MINIMUM_PATTERN_LENGTH = 3;
const TRANSFER_ROLES = ["SAVINGS", "TRANSFER_ONLY"];

// A segment, or "Move to" one of your accounts.
function SegmentSelect({ segments, accounts, value, onChange, disabled, id }) {
  return (
    <Form.Select id={id} value={value} onChange={onChange} disabled={disabled}>
      <option value="">Choose a segment</option>
      {segmentGroups(segments).map((group) => (
        <optgroup key={group.name} label={group.name}>
          {group.segments.map((segment) => (
            <option key={segment.id} value={segment.name}>
              {segment.name}
            </option>
          ))}
        </optgroup>
      ))}
      {accounts.length > 0 && (
        <optgroup label="Moved between your accounts">
          {accounts.map((account) => (
            <option key={account.id} value={`move:${account.id}`}>
              Move to {account.name}
            </option>
          ))}
        </optgroup>
      )}
    </Form.Select>
  );
}

function ruleChoice(rule) {
  return rule.transferAccountId
    ? `move:${rule.transferAccountId}`
    : rule.segment;
}

function AddRule({ segments, accounts, onAdded }) {
  const [pattern, setPattern] = useState("");
  const [segment, setSegment] = useState("");
  const [matchCount, setMatchCount] = useState(null);
  const [apply, setApply] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const trimmed = pattern.trim();

  useEffect(() => {
    setMatchCount(null);
    if (trimmed.length < MINIMUM_PATTERN_LENGTH) return undefined;
    let ignore = false;
    const timer = setTimeout(() => {
      previewPayeeRule(trimmed)
        .then((count) => {
          if (!ignore) setMatchCount(count);
        })
        .catch(() => {
          if (!ignore) setMatchCount(null);
        });
    }, 300);
    return () => {
      ignore = true;
      clearTimeout(timer);
    };
  }, [trimmed]);

  const submit = async (event) => {
    event.preventDefault();
    if (trimmed.length < MINIMUM_PATTERN_LENGTH || !segment) {
      setError(
        `Enter at least ${MINIMUM_PATTERN_LENGTH} characters and choose a segment.`
      );
      return;
    }
    setBusy(true);
    setError("");
    setMessage("");
    try {
      const response = await createPayeeRule(
        trimmed,
        segment,
        apply && matchCount > 0
      );
      const moved = response.updatedTransactionCount;
      const plural = moved === 1 ? "" : "s";
      const where = response.rule.transferAccountName
        ? `are now moves to ${response.rule.transferAccountName}`
        : `moved to ${response.rule.segment}`;
      setMessage(
        moved > 0
          ? `Rule saved. ${moved} uncategorised transaction${plural} ${where}.`
          : "Rule saved."
      );
      setPattern("");
      setSegment("");
      setApply(true);
      onAdded();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <section className="fm-card mb-4" aria-labelledby="add-rule-heading">
      <h2 id="add-rule-heading" className="h5 mb-3">
        Add a rule
      </h2>
      <Form onSubmit={submit}>
        <div className="rule-fields">
          <Form.Group controlId="rule-pattern">
            <Form.Label>Payee contains</Form.Label>
            <Form.Control
              value={pattern}
              onChange={(event) => setPattern(event.target.value)}
              placeholder="e.g. GREGGS"
              disabled={busy}
              aria-describedby="rule-pattern-help"
            />
            <Form.Text id="rule-pattern-help">
              {trimmed.length >= MINIMUM_PATTERN_LENGTH
                ? `Covers every payee containing ${trimmed.toUpperCase()}, such as ${trimmed.toUpperCase()} 1204.`
                : "Covers every branch, so GREGGS covers GREGGS 1204."}
            </Form.Text>
          </Form.Group>
          <Form.Group>
            <Form.Label htmlFor="rule-segment">Use this segment</Form.Label>
            <SegmentSelect
              accounts={accounts}
              id="rule-segment"
              segments={segments}
              value={segment}
              onChange={(event) => setSegment(event.target.value)}
              disabled={busy}
            />
          </Form.Group>
        </div>
        {matchCount > 0 && (
          <Form.Check
            className="mt-3"
            id="rule-apply"
            label={`Also apply to ${matchCount} uncategorised transaction${
              matchCount === 1 ? "" : "s"
            }`}
            checked={apply}
            onChange={(event) => setApply(event.target.checked)}
            disabled={busy}
          />
        )}
        <Button
          type="submit"
          variant="outline-primary"
          className="mt-3"
          disabled={busy}
        >
          Add rule
        </Button>
      </Form>
      {error && (
        <Alert variant="danger" className="mt-3 mb-0">
          {error}
        </Alert>
      )}
      {message && (
        <Alert variant="success" className="mt-3 mb-0">
          {message}
        </Alert>
      )}
    </section>
  );
}

function EditRule({ rule, segments, accounts, onClose, onSaved }) {
  const [pattern, setPattern] = useState(rule.pattern);
  const [segment, setSegment] = useState(ruleChoice(rule));
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const exact = rule.matchType === "EXACT";

  const run = async (action) => {
    setBusy(true);
    setError("");
    try {
      await action();
      onSaved();
      onClose();
    } catch (err) {
      setError(err.message);
      setBusy(false);
    }
  };

  return (
    <Modal
      show
      onHide={() => !busy && onClose()}
      aria-labelledby="edit-rule-title"
    >
      <Form
        onSubmit={(event) => {
          event.preventDefault();
          run(() => updatePayeeRule(rule.id, pattern.trim(), segment));
        }}
      >
        <Modal.Header closeButton>
          <Modal.Title id="edit-rule-title">
            Edit the rule for {rule.pattern}
          </Modal.Title>
        </Modal.Header>
        <Modal.Body>
          <Form.Group controlId="edit-rule-pattern" className="mb-3">
            <Form.Label>
              {exact ? "Payee is exactly" : "Payee contains"}
            </Form.Label>
            <Form.Control
              value={pattern}
              onChange={(event) => setPattern(event.target.value)}
              disabled={busy}
            />
          </Form.Group>
          <Form.Group>
            <Form.Label htmlFor="edit-rule-segment">
              Use this segment
            </Form.Label>
            <SegmentSelect
              accounts={accounts}
              id="edit-rule-segment"
              segments={segments}
              value={segment}
              onChange={(event) => setSegment(event.target.value)}
              disabled={busy}
            />
          </Form.Group>
          <p className="text-muted small mt-3 mb-0">
            The rule applies to transactions from now on. Ones already
            categorised stay as they are.
          </p>
          {error && (
            <Alert variant="danger" className="mt-3 mb-0">
              {error}
            </Alert>
          )}
        </Modal.Body>
        <Modal.Footer className="justify-content-between">
          <Button
            variant="outline-danger"
            onClick={() => run(() => deletePayeeRule(rule.id))}
            disabled={busy}
          >
            Delete rule
          </Button>
          <div className="d-flex gap-2">
            <Button
              variant="outline-secondary"
              onClick={onClose}
              disabled={busy}
            >
              Cancel
            </Button>
            <Button
              type="submit"
              disabled={busy || !pattern.trim() || !segment}
            >
              Save
            </Button>
          </div>
        </Modal.Footer>
      </Form>
    </Modal>
  );
}

function PayeeRules() {
  const [rules, setRules] = useState(null);
  const [segments, setSegments] = useState([]);
  const [accounts, setAccounts] = useState([]);
  const [editing, setEditing] = useState(null);
  const [error, setError] = useState("");

  const loadRules = useCallback(() => {
    fetchPayeeRules()
      .then((loaded) => {
        setRules(loaded);
        setError("");
      })
      .catch((err) => setError(err.message));
  }, []);

  useEffect(() => {
    loadRules();
    fetch(`${BACKEND_URL}/segments`)
      .then((response) => response.json())
      .then((data) => setSegments(Array.isArray(data) ? data : []))
      .catch(() => setSegments([]));
    fetch(`${BACKEND_URL}/accounts`)
      .then((response) => response.json())
      .then((data) => setAccounts(Array.isArray(data) ? data : []))
      .catch(() => setAccounts([]));
  }, [loadRules]);

  const pickable = activeSegments(segments);
  const segmentLabel = (rule) => {
    if (rule.transferAccountName) return `Move to ${rule.transferAccountName}`;
    const name = rule.segment;
    const found = segments.find(
      (segment) => segment.name.toLowerCase() === name.toLowerCase()
    );
    return found && TRANSFER_ROLES.includes(found.role)
      ? `${name}, transfer`
      : name;
  };

  return (
    <div className="payee-rules-page">
      <h1 className="pageTitle">Settings</h1>
      <SettingsTabs />
      <AddRule segments={pickable} accounts={accounts} onAdded={loadRules} />

      <section className="fm-card" aria-labelledby="your-rules-heading">
        <h2 id="your-rules-heading" className="h5 mb-3">
          Your rules
        </h2>
        {error && <Alert variant="danger">{error}</Alert>}
        {rules === null && !error && (
          <Spinner
            animation="border"
            role="status"
            aria-label="Loading rules"
          />
        )}
        {rules !== null && rules.length === 0 && (
          <p className="text-muted mb-0">
            No rules yet. Add one above, or choose a segment for a transaction
            and keep &quot;Always use this&quot; ticked.
          </p>
        )}
        {rules !== null && rules.length > 0 && (
          <table className="table rule-table mb-0">
            <thead>
              <tr>
                <th scope="col">Payee</th>
                <th scope="col">Segment</th>
                <th scope="col" className="text-end">
                  Times used
                </th>
                <th scope="col">
                  <span className="visually-hidden">Actions</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {rules.map((rule) => (
                <tr key={rule.id}>
                  <th scope="row" className="fw-normal">
                    {rule.pattern}
                    <div className="small text-muted">
                      {rule.matchType === "EXACT"
                        ? "Exactly this payee"
                        : "Payee contains"}
                    </div>
                  </th>
                  <td>{segmentLabel(rule)}</td>
                  <td className="text-end">{rule.timesUsed}</td>
                  <td className="text-end">
                    <Button
                      variant="outline-primary"
                      size="sm"
                      aria-label={`Edit the rule for ${rule.pattern}`}
                      onClick={() => setEditing(rule)}
                    >
                      Edit
                    </Button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>

      {editing && (
        <EditRule
          rule={editing}
          segments={pickable}
          accounts={accounts}
          onClose={() => setEditing(null)}
          onSaved={loadRules}
        />
      )}
    </div>
  );
}

export default PayeeRules;
