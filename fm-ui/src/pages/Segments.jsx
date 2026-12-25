import { useCallback, useEffect, useState } from "react";
import { Alert, Button, Form, Modal, Spinner } from "react-bootstrap";
import { BACKEND_URL } from "../config";
import GroupMenu from "../components/GroupMenu";
import SegmentMenu from "../components/SegmentMenu";
import SettingsTabs from "../components/SettingsTabs";
import {
  addSegment,
  createSegmentGroup,
  fetchSegmentGroups,
  fetchSegmentTransactionCounts,
  roleName,
  setSegmentGroup,
} from "../helpers/segments";
import "./Segments.css";

const OPEN_GROUPS_KEY = "fm-open-segment-groups";
const NO_GROUP = "none";

function readOpenGroups() {
  try {
    return JSON.parse(localStorage.getItem(OPEN_GROUPS_KEY)) ?? [];
  } catch (error) {
    return [];
  }
}

function saveOpenGroups(open) {
  try {
    localStorage.setItem(OPEN_GROUPS_KEY, JSON.stringify(open));
  } catch (error) {
    // Remembering open groups is only a convenience.
  }
}

function plural(count, word) {
  return `${count} ${word}${count === 1 ? "" : "s"}`;
}

function SegmentRow({ segment, groups, transactionCount, onChanged }) {
  return (
    <li className="segment-row">
      <div>
        <div>{segment.name}</div>
        <div className="segment-row-detail">
          {roleName(segment.role)}, {plural(transactionCount, "transaction")}
          {segment.setAside && ", set aside"}
          {segment.countsTowardsIsa && ", counts towards ISA allowance"}
        </div>
      </div>
      <SegmentMenu
        segment={segment}
        groups={groups}
        transactionCount={transactionCount}
        onChanged={onChanged}
      />
    </li>
  );
}

// "Add group" or "Add segment": one name, and for a segment, an optional group.
function AddDialog({ kind, groups, onClose, onAdded }) {
  const [name, setName] = useState("");
  const [groupId, setGroupId] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const submit = async (event) => {
    event.preventDefault();
    setBusy(true);
    setError("");
    try {
      if (kind === "group") {
        await createSegmentGroup(name.trim());
      } else {
        const segment = await addSegment(name.trim());
        if (groupId) await setSegmentGroup(segment.id, Number(groupId));
      }
      onAdded();
      onClose();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal
      show
      onHide={() => !busy && onClose()}
      aria-labelledby="add-dialog-title"
    >
      <Form onSubmit={submit}>
        <Modal.Header closeButton>
          <Modal.Title id="add-dialog-title">
            {kind === "group" ? "Add a group" : "Add a segment"}
          </Modal.Title>
        </Modal.Header>
        <Modal.Body>
          <Form.Group controlId="add-name" className="mb-3">
            <Form.Label>Name</Form.Label>
            <Form.Control
              value={name}
              onChange={(event) => setName(event.target.value)}
              disabled={busy}
              autoFocus
            />
          </Form.Group>
          {kind === "segment" && (
            <Form.Group controlId="add-group">
              <Form.Label>Group</Form.Label>
              <Form.Select
                value={groupId}
                onChange={(event) => setGroupId(event.target.value)}
                disabled={busy}
              >
                <option value="">No group</option>
                {groups.map((group) => (
                  <option key={group.id} value={group.id}>
                    {group.name}
                  </option>
                ))}
              </Form.Select>
              <Form.Text>
                A segment in a group counts the way the group does, until you
                change it.
              </Form.Text>
            </Form.Group>
          )}
          {error && (
            <Alert variant="danger" className="mt-3 mb-0">
              {error}
            </Alert>
          )}
        </Modal.Body>
        <Modal.Footer>
          <Button variant="outline-secondary" onClick={onClose} disabled={busy}>
            Cancel
          </Button>
          <Button type="submit" disabled={busy || !name.trim()}>
            {kind === "group" ? "Add group" : "Add segment"}
          </Button>
        </Modal.Footer>
      </Form>
    </Modal>
  );
}

function Segments() {
  const [segments, setSegments] = useState(null);
  const [groups, setGroups] = useState([]);
  const [counts, setCounts] = useState({});
  const [openGroups, setOpenGroups] = useState(readOpenGroups);
  const [showArchived, setShowArchived] = useState(false);
  const [adding, setAdding] = useState(null);
  const [error, setError] = useState("");

  const load = useCallback(() => {
    setError("");
    Promise.all([
      fetch(`${BACKEND_URL}/segments`).then((response) => {
        if (!response.ok) throw new Error("Couldn't load segments.");
        return response.json();
      }),
      fetchSegmentGroups(),
      fetchSegmentTransactionCounts(),
    ])
      .then(([loadedSegments, loadedGroups, loadedCounts]) => {
        setSegments(loadedSegments);
        setGroups([...loadedGroups].sort((a, b) => a.position - b.position));
        setCounts(loadedCounts);
      })
      .catch((err) => setError(err.message));
  }, []);

  useEffect(load, [load]);

  const toggle = (key) => {
    setOpenGroups((previous) => {
      const next = previous.includes(key)
        ? previous.filter((open) => open !== key)
        : [...previous, key];
      saveOpenGroups(next);
      return next;
    });
  };

  const active = (segments ?? []).filter((segment) => !segment.archived);
  const archived = (segments ?? [])
    .filter((segment) => segment.archived)
    .sort((a, b) => a.name.localeCompare(b.name));
  const inGroup = (groupId) =>
    active
      .filter((segment) => (segment.group?.id ?? null) === groupId)
      .sort((a, b) => a.name.localeCompare(b.name));
  const ungrouped = inGroup(null);
  const sections = [
    ...groups.map((group) => ({
      key: String(group.id),
      group,
      segments: inGroup(group.id),
    })),
    ...(ungrouped.length > 0
      ? [{ key: NO_GROUP, group: null, segments: ungrouped }]
      : []),
  ];

  const rowProps = { groups, onChanged: load };

  return (
    <div className="segments-page">
      <h1 className="pageTitle">Settings</h1>
      <SettingsTabs />

      {error && (
        <Alert variant="danger">
          {error}{" "}
          <Button size="sm" variant="outline-danger" onClick={load}>
            Retry
          </Button>
        </Alert>
      )}
      {segments === null && !error && (
        <Spinner
          animation="border"
          role="status"
          aria-label="Loading segments"
        />
      )}

      {segments !== null && (
        <>
          <div className="segments-summary">
            <p className="mb-0 text-muted">
              {plural(active.length, "segment")} in{" "}
              {plural(groups.length, "group")}
            </p>
            <div className="d-flex flex-wrap gap-2">
              <Button
                variant="outline-primary"
                onClick={() => setAdding("group")}
              >
                Add group
              </Button>
              <Button
                variant="outline-primary"
                onClick={() => setAdding("segment")}
              >
                Add segment
              </Button>
            </div>
          </div>

          {sections.map(({ key, group, segments: groupSegments }, index) => {
            const isOpen = openGroups.includes(key);
            const name = group ? group.name : "No group";
            return (
              <section key={key} className="segment-group" aria-label={name}>
                <div className="segment-group-header">
                  <button
                    type="button"
                    className="segment-group-toggle"
                    aria-expanded={isOpen}
                    aria-controls={`segment-group-${key}`}
                    onClick={() => toggle(key)}
                  >
                    <span>{name}</span>
                    <span className="segment-group-count">
                      {groupSegments.length}
                    </span>
                  </button>
                  {group && (
                    <GroupMenu
                      group={group}
                      isFirst={index === 0}
                      isLast={index === groups.length - 1}
                      segmentCount={
                        (segments ?? []).filter(
                          (segment) => segment.group?.id === group.id
                        ).length
                      }
                      onChanged={load}
                    />
                  )}
                </div>
                {isOpen && (
                  <ul className="segment-rows" id={`segment-group-${key}`}>
                    {groupSegments.length === 0 && (
                      <li className="segment-row text-muted">
                        No segments in this group yet.
                      </li>
                    )}
                    {groupSegments.map((segment) => (
                      <SegmentRow
                        key={segment.id}
                        segment={segment}
                        transactionCount={counts[segment.id] ?? 0}
                        {...rowProps}
                      />
                    ))}
                  </ul>
                )}
              </section>
            );
          })}

          {archived.length > 0 && (
            <>
              <Button
                variant="link"
                className="px-0"
                aria-expanded={showArchived}
                onClick={() => setShowArchived(!showArchived)}
              >
                {showArchived
                  ? "Hide archived segments"
                  : `Show ${plural(archived.length, "archived segment")}`}
              </Button>
              {showArchived && (
                <section className="segment-group" aria-label="Archived">
                  <ul className="segment-rows pt-2">
                    {archived.map((segment) => (
                      <SegmentRow
                        key={segment.id}
                        segment={segment}
                        transactionCount={counts[segment.id] ?? 0}
                        {...rowProps}
                      />
                    ))}
                  </ul>
                </section>
              )}
            </>
          )}
        </>
      )}

      {adding && (
        <AddDialog
          kind={adding}
          groups={groups}
          onClose={() => setAdding(null)}
          onAdded={load}
        />
      )}
    </div>
  );
}

export default Segments;
