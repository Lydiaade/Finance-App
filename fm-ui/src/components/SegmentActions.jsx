import { useRef, useState } from "react";
import { formatMoney } from "../helpers/utils";
import { Alert, Button, Dropdown, Form, Modal } from "react-bootstrap";
import {
  SEGMENT_ROLES,
  deleteSegmentById,
  fetchMergePreview,
  fetchSegmentUsage,
  mergeSegment,
  renameSegment,
  setSegmentArchived,
} from "../helpers/segments";

function roleLabel(role) {
  return SEGMENT_ROLES.find((option) => option.value === role)?.label ?? role;
}

// dialog: null | { kind: "rename" | "merge" | "delete" | "inUse", usage? }
function SegmentActions({ segment, segments, onRenamed, onChanged, onDeleted, onMerged }) {
  const [dialog, setDialog] = useState(null);
  const [name, setName] = useState(segment.name);
  const [targetId, setTargetId] = useState("");
  const [preview, setPreview] = useState(null);
  const previewRequest = useRef(0);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const mergeTargets = segments.filter((other) => other.id !== segment.id && !other.archived);
  const target = mergeTargets.find((other) => String(other.id) === targetId);
  const sameRole = !target || target.role === segment.role;

  const open = (kind, extra = {}) => {
    setError("");
    setName(segment.name);
    setTargetId("");
    setDialog({ kind, ...extra });
    if (kind === "merge") {
      const request = ++previewRequest.current;
      setPreview(null);
      fetchMergePreview(segment.id)
        .then((result) => {
          if (request === previewRequest.current) setPreview(result);
        })
        .catch((err) => {
          if (request === previewRequest.current) setError(err.message);
        });
    }
  };

  const close = () => {
    if (!busy) setDialog(null);
  };

  const run = async (action) => {
    setBusy(true);
    setError("");
    try {
      await action();
      setDialog(null);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleRename = () =>
    run(async () => {
      const response = await renameSegment(segment.id, name.trim());
      onRenamed(segment.id, response.segment.name);
    });

  const handleMerge = () =>
    run(async () => {
      await mergeSegment(segment.id, Number(targetId));
      onMerged();
    });

  const handleDelete = () =>
    run(async () => {
      await deleteSegmentById(segment.id);
      onDeleted(segment.id);
    });

  const handleArchive = (archived) =>
    run(async () => {
      onChanged(await setSegmentArchived(segment.id, archived));
    });

  const startDelete = async () => {
    setError("");
    try {
      const usage = await fetchSegmentUsage(segment.id);
      open(usage > 0 ? "inUse" : "delete", { usage });
    } catch (err) {
      setError(err.message);
    }
  };

  return (
    <>
      <Dropdown align="end">
        <Dropdown.Toggle size="sm" variant="outline-secondary" aria-label={`Actions for ${segment.name}`}>
          Actions
        </Dropdown.Toggle>
        <Dropdown.Menu>
          <Dropdown.Item onClick={() => open("rename")}>Rename</Dropdown.Item>
          <Dropdown.Item onClick={() => open("merge")}>Merge into…</Dropdown.Item>
          {segment.archived ? (
            <Dropdown.Item onClick={() => handleArchive(false)}>Unarchive</Dropdown.Item>
          ) : (
            <Dropdown.Item onClick={() => handleArchive(true)}>Archive</Dropdown.Item>
          )}
          <Dropdown.Divider />
          <Dropdown.Item className="text-danger" onClick={startDelete}>
            Delete
          </Dropdown.Item>
        </Dropdown.Menu>
      </Dropdown>
      {error && !dialog && (
        <div className="text-danger small" role="alert">
          {error}
        </div>
      )}

      {dialog && (
        <Modal show onHide={close} aria-labelledby={`segment-dialog-${segment.id}`}>
          <Modal.Header closeButton>
            <Modal.Title id={`segment-dialog-${segment.id}`}>
              {dialog.kind === "rename" && `Rename ${segment.name}`}
              {dialog.kind === "merge" && `Merge ${segment.name}`}
              {dialog.kind === "delete" && `Delete ${segment.name}?`}
              {dialog.kind === "inUse" && `${segment.name} is in use`}
            </Modal.Title>
          </Modal.Header>
          <Modal.Body>
            {dialog.kind === "rename" && (
              <Form.Group controlId={`rename-${segment.id}`}>
                <Form.Label>New name</Form.Label>
                <Form.Control value={name} onChange={(event) => setName(event.target.value)} disabled={busy} autoFocus />
              </Form.Group>
            )}
            {dialog.kind === "merge" && (
              <>
                <Form.Group controlId={`merge-${segment.id}`}>
                  <Form.Label>Merge into</Form.Label>
                  <Form.Select value={targetId} onChange={(event) => setTargetId(event.target.value)} disabled={busy}>
                    <option value="">Choose a segment</option>
                    {mergeTargets.map((other) => (
                      <option value={other.id} key={other.id}>
                        {other.name}
                      </option>
                    ))}
                  </Form.Select>
                </Form.Group>
                {preview && (
                  <dl className="row mt-3 mb-0" aria-label={`What moves to ${target ? target.name : "the segment you choose"}`}>
                    <dt className="col-7 fw-normal">Transactions</dt>
                    <dd className="col-5 text-end">{preview.transactionCount}</dd>
                    <dt className="col-7 fw-normal">Payee rules</dt>
                    <dd className="col-5 text-end">{preview.ruleCount}</dd>
                    <dt className="col-7 fw-normal">Monthly budget</dt>
                    <dd className="col-5 text-end">
                      {preview.monthlyBudget === null ? "None set" : formatMoney(preview.monthlyBudget)}
                    </dd>
                  </dl>
                )}
                <p className="mt-3 mb-0">
                  {preview && preview.monthlyBudget !== null && "Budgets for the same month are added together. "}
                  {sameRole ? `Your totals stay the same, and ${segment.name} is removed.` : `${segment.name} is removed.`}
                </p>
                {!sameRole && (
                  <Alert variant="warning" className="mt-3 mb-0">
                    {target.name} counts as {roleLabel(target.role)}, so {segment.name}&apos;s
                    transactions will count that way too.
                  </Alert>
                )}
              </>
            )}
            {dialog.kind === "delete" && <p className="mb-0">Its budget and payee rules are deleted too.</p>}
            {dialog.kind === "inUse" && (
              <p className="mb-0">
                {dialog.usage} transaction{dialog.usage === 1 ? " uses" : "s use"} this segment, so it
                can&apos;t be deleted. Merge it into another segment, or archive it to hide it while
                keeping its history.
              </p>
            )}
            {error && (
              <Alert variant="danger" className="mt-3 mb-0">
                {error}
              </Alert>
            )}
          </Modal.Body>
          <Modal.Footer>
            <Button variant="secondary" onClick={close} disabled={busy}>
              Cancel
            </Button>
            {dialog.kind === "rename" && (
              <Button onClick={handleRename} disabled={busy || !name.trim()}>
                Save name
              </Button>
            )}
            {dialog.kind === "merge" && (
              <Button onClick={handleMerge} disabled={busy || !target}>
                Merge
              </Button>
            )}
            {dialog.kind === "delete" && (
              <Button variant="danger" onClick={handleDelete} disabled={busy}>
                Delete
              </Button>
            )}
            {dialog.kind === "inUse" && (
              <>
                <Button variant="outline-primary" onClick={() => handleArchive(true)} disabled={busy}>
                  Archive instead
                </Button>
                <Button onClick={() => open("merge")} disabled={busy}>
                  Merge instead
                </Button>
              </>
            )}
          </Modal.Footer>
        </Modal>
      )}
    </>
  );
}

export default SegmentActions;
