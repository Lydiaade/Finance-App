import { useEffect, useState } from "react";
import { Alert, Button, Form, Table } from "react-bootstrap";
import {
  createPayeeRule,
  deletePayeeRule,
  fetchPayeeRules,
  previewPayeeRule,
} from "../helpers/payeeRules";

const MINIMUM_PATTERN_LENGTH = 3;

function PayeeRules({ segments }) {
  const [rules, setRules] = useState([]);
  const [loadError, setLoadError] = useState("");
  const [pattern, setPattern] = useState("");
  const [segment, setSegment] = useState("");
  const [matchCount, setMatchCount] = useState(null);
  const [applyToUncategorised, setApplyToUncategorised] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");

  // Renaming or deleting a segment changes or removes its rules on the server, so reload them
  // whenever the segment list changes.
  const segmentKey = segments.map((option) => `${option.id}:${option.name}`).join("|");
  useEffect(() => {
    let ignore = false;
    fetchPayeeRules()
      .then((loaded) => {
        if (!ignore) {
          setRules(loaded);
          setLoadError("");
        }
      })
      .catch((err) => {
        if (!ignore) setLoadError(err.message);
      });
    return () => {
      ignore = true;
    };
  }, [segmentKey]);

  const trimmedPattern = pattern.trim();

  useEffect(() => {
    setMatchCount(null);
    if (trimmedPattern.length < MINIMUM_PATTERN_LENGTH) return undefined;
    let ignore = false;
    const timer = setTimeout(() => {
      previewPayeeRule(trimmedPattern)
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
  }, [trimmedPattern]);

  const handleAdd = async (event) => {
    event.preventDefault();
    if (trimmedPattern.length < MINIMUM_PATTERN_LENGTH || !segment) {
      setError(`Enter at least ${MINIMUM_PATTERN_LENGTH} characters and choose a segment.`);
      return;
    }
    setBusy(true);
    setError("");
    setMessage("");
    try {
      const apply = applyToUncategorised && matchCount > 0;
      const response = await createPayeeRule(trimmedPattern, segment, apply);
      setRules((previous) => [
        ...previous.filter((rule) => rule.id !== response.rule.id),
        response.rule,
      ]);
      setMessage(
        response.updatedTransactionCount > 0
          ? `Rule saved. ${response.updatedTransactionCount} uncategorised transaction${
              response.updatedTransactionCount === 1 ? "" : "s"
            } moved to ${response.rule.segment}.`
          : "Rule saved."
      );
      setPattern("");
      setSegment("");
      setApplyToUncategorised(true);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleDelete = async (rule) => {
    setError("");
    setMessage("");
    try {
      await deletePayeeRule(rule.id);
      setRules((previous) => previous.filter((existing) => existing.id !== rule.id));
    } catch (err) {
      setError(err.message);
    }
  };

  return (
    <section aria-labelledby="payee-rules-heading" className="mt-4">
      <h2 id="payee-rules-heading" className="h4">
        Payee rules
      </h2>
      <p>
        A rule gives every payee containing some text the same segment, so &quot;ASDA&quot; covers
        every Asda store. A payee&apos;s own segment, set on a transaction, still wins.
      </p>
      {loadError && <Alert variant="warning">{loadError}</Alert>}
      {rules.length > 0 && (
        <Table size="sm" striped bordered>
          <thead>
            <tr>
              <th>Payee contains</th>
              <th>Segment</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            {rules.map((rule) => (
              <tr key={rule.id}>
                <td>{rule.pattern}</td>
                <td>{rule.segment}</td>
                <td>
                  <Button
                    size="sm"
                    variant="outline-danger"
                    aria-label={`Delete rule for ${rule.pattern}`}
                    onClick={() => handleDelete(rule)}
                  >
                    Delete
                  </Button>
                </td>
              </tr>
            ))}
          </tbody>
        </Table>
      )}
      <Form onSubmit={handleAdd} className="d-flex flex-wrap gap-2 align-items-end">
        <Form.Group controlId="payeeRulePattern">
          <Form.Label>Payee contains</Form.Label>
          <Form.Control
            value={pattern}
            onChange={(event) => setPattern(event.target.value)}
            placeholder="e.g. ASDA"
            disabled={busy}
          />
        </Form.Group>
        <Form.Group controlId="payeeRuleSegment">
          <Form.Label>Segment</Form.Label>
          <Form.Select
            value={segment}
            onChange={(event) => setSegment(event.target.value)}
            disabled={busy}
          >
            <option value="">Choose a segment</option>
            {segments.map((option) => (
              <option value={option.name} key={option.id}>
                {option.name}
              </option>
            ))}
          </Form.Select>
        </Form.Group>
        <Button type="submit" disabled={busy}>
          Add rule
        </Button>
      </Form>
      {matchCount > 0 && (
        <Form.Check
          className="mt-2"
          id="payeeRuleApply"
          label={`Also give this segment to ${matchCount} uncategorised transaction${
            matchCount === 1 ? "" : "s"
          } that match`}
          checked={applyToUncategorised}
          onChange={(event) => setApplyToUncategorised(event.target.checked)}
          disabled={busy}
        />
      )}
      {error && (
        <Alert variant="danger" className="mt-2">
          {error}
        </Alert>
      )}
      {message && (
        <Alert variant="success" className="mt-2">
          {message}
        </Alert>
      )}
    </section>
  );
}

export default PayeeRules;
