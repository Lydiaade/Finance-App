import { useEffect, useState } from "react";
import { Alert, Button, Form, Spinner } from "react-bootstrap";
import { Link, useNavigate, useParams } from "react-router-dom";
import { BACKEND_URL } from "../config";
import {
  activeSegments,
  fetchMergePreview,
  mergeSegment,
  roleName,
  segmentGroups,
} from "../helpers/segments";
import { formatMoney } from "../helpers/utils";
import "./Segments.css";

// Moves one segment's transactions, payee rules and budgets into another, then removes it.
function MergeSegment() {
  const { id } = useParams();
  const navigate = useNavigate();
  const [segments, setSegments] = useState(null);
  const [preview, setPreview] = useState(null);
  const [targetId, setTargetId] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    let ignore = false;
    Promise.all([
      fetch(`${BACKEND_URL}/segments`).then((response) => {
        if (!response.ok) throw new Error("Couldn't load segments.");
        return response.json();
      }),
      fetchMergePreview(id),
    ])
      .then(([loadedSegments, loadedPreview]) => {
        if (ignore) return;
        setSegments(loadedSegments);
        setPreview(loadedPreview);
      })
      .catch((err) => {
        if (!ignore) setError(err.message);
      });
    return () => {
      ignore = true;
    };
  }, [id]);

  const source = segments?.find((segment) => String(segment.id) === id);
  const targets = activeSegments(segments ?? []).filter(
    (segment) => String(segment.id) !== id
  );
  const target = targets.find((segment) => String(segment.id) === targetId);
  const differentRole =
    source &&
    target &&
    (source.role ?? "SPENDING") !== (target.role ?? "SPENDING");

  const merge = async () => {
    setBusy(true);
    setError("");
    try {
      await mergeSegment(Number(id), Number(targetId));
      navigate("/segments");
    } catch (err) {
      setError(err.message);
      setBusy(false);
    }
  };

  return (
    <div className="merge-page">
      <Link to="/segments" className="d-inline-block mb-3 fw-semibold">
        ‹ Segments
      </Link>
      <h1 className="pageTitle">
        {source ? `Merge ${source.name}` : "Merge a segment"}
      </h1>

      {error && <Alert variant="danger">{error}</Alert>}
      {segments === null && !error && (
        <Spinner animation="border" role="status" aria-label="Loading" />
      )}
      {segments !== null && !source && (
        <Alert variant="warning">This segment no longer exists.</Alert>
      )}

      {source && preview && (
        <>
          <section className="fm-card mb-4">
            <Form.Group controlId="merge-target" className="mb-4">
              <Form.Label>Merge into</Form.Label>
              <Form.Select
                value={targetId}
                onChange={(event) => setTargetId(event.target.value)}
                disabled={busy}
              >
                <option value="">Choose a segment</option>
                {segmentGroups(targets).map((group) => (
                  <optgroup key={group.name} label={group.name}>
                    {group.segments.map((segment) => (
                      <option key={segment.id} value={segment.id}>
                        {segment.name}
                      </option>
                    ))}
                  </optgroup>
                ))}
              </Form.Select>
            </Form.Group>

            <h2 className="h6 fw-bold">
              What moves to {target ? target.name : "the segment you choose"}
            </h2>
            <dl className="mb-3">
              {[
                ["Transactions", preview.transactionCount],
                ["Payee rules", preview.ruleCount],
                [
                  "Monthly budget",
                  preview.monthlyBudget === null
                    ? "None set"
                    : formatMoney(preview.monthlyBudget),
                ],
              ].map(([label, amount]) => (
                <div
                  key={label}
                  className="d-flex justify-content-between py-2 border-bottom"
                >
                  <dt className="fw-normal">{label}</dt>
                  <dd className="mb-0 fw-semibold">{amount}</dd>
                </div>
              ))}
            </dl>
            <p className="text-muted mb-0">
              {preview.monthlyBudget !== null &&
                "Budgets for the same month are added together. "}
              {differentRole
                ? `${source.name} is removed.`
                : `Your totals stay the same, and ${source.name} is removed.`}
            </p>
            {differentRole && (
              <Alert variant="warning" className="mt-3 mb-0">
                {target.name} counts as {roleName(target.role)}, so{" "}
                {source.name}&apos;s transactions will count that way too.
              </Alert>
            )}
          </section>

          <div className="d-flex flex-wrap gap-2">
            <Button onClick={merge} disabled={busy || !target}>
              {target ? `Merge into ${target.name}` : "Merge"}
            </Button>
            <Link to="/segments" className="btn btn-outline-primary">
              Cancel
            </Link>
          </div>
        </>
      )}
    </div>
  );
}

export default MergeSegment;
