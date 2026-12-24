import { useState } from "react";
import { Alert, Button, Form, ListGroup } from "react-bootstrap";
import {
  createSegmentGroup,
  deleteSegmentGroup,
  moveSegmentGroup,
  renameSegmentGroup,
} from "../helpers/segments";

function GroupManager({ groups, segments, onGroupsChanged }) {
  const [editingId, setEditingId] = useState(null);
  const [editName, setEditName] = useState("");
  const [newName, setNewName] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const segmentCount = (groupId) => segments.filter((segment) => segment.group?.id === groupId).length;

  const run = async (action) => {
    setBusy(true);
    setError("");
    try {
      await action();
      onGroupsChanged();
      return true;
    } catch (err) {
      setError(err.message);
      return false;
    } finally {
      setBusy(false);
    }
  };

  const saveRename = async (group) => {
    if (await run(() => renameSegmentGroup(group.id, editName.trim()))) setEditingId(null);
  };

  const addGroup = async (event) => {
    event.preventDefault();
    if (!newName.trim()) return;
    if (await run(() => createSegmentGroup(newName.trim()))) setNewName("");
  };

  return (
    <section aria-labelledby="groups-heading" className="mt-4">
      <h2 id="groups-heading" className="h4">
        Groups
      </h2>
      <p className="text-muted small">Groups order the segments here and on the monthly review.</p>
      <ListGroup as="ul" className="mb-2">
        {groups.map((group, index) => {
          const count = segmentCount(group.id);
          return (
            <ListGroup.Item as="li" key={group.id} className="d-flex flex-wrap align-items-center gap-2">
              {editingId === group.id ? (
                <>
                  <Form.Control
                    size="sm"
                    aria-label={`New name for ${group.name}`}
                    value={editName}
                    onChange={(event) => setEditName(event.target.value)}
                    disabled={busy}
                    style={{ maxWidth: "16rem" }}
                  />
                  <Button size="sm" onClick={() => saveRename(group)} disabled={busy || !editName.trim()}>
                    Save
                  </Button>
                  <Button size="sm" variant="secondary" onClick={() => setEditingId(null)} disabled={busy}>
                    Cancel
                  </Button>
                </>
              ) : (
                <>
                  <span className="me-auto">
                    {group.name} <span className="text-muted small">({count})</span>
                  </span>
                  <Button
                    size="sm"
                    variant="outline-secondary"
                    aria-label={`Move ${group.name} up`}
                    onClick={() => run(() => moveSegmentGroup(group.id, "up"))}
                    disabled={busy || index === 0}
                  >
                    ↑
                  </Button>
                  <Button
                    size="sm"
                    variant="outline-secondary"
                    aria-label={`Move ${group.name} down`}
                    onClick={() => run(() => moveSegmentGroup(group.id, "down"))}
                    disabled={busy || index === groups.length - 1}
                  >
                    ↓
                  </Button>
                  <Button
                    size="sm"
                    variant="outline-secondary"
                    aria-label={`Rename ${group.name}`}
                    onClick={() => {
                      setEditingId(group.id);
                      setEditName(group.name);
                      setError("");
                    }}
                    disabled={busy}
                  >
                    Rename
                  </Button>
                  <Button
                    size="sm"
                    variant="outline-danger"
                    aria-label={`Delete ${group.name}`}
                    title={count > 0 ? "Move its segments to another group first" : undefined}
                    onClick={() => run(() => deleteSegmentGroup(group.id))}
                    disabled={busy || count > 0}
                  >
                    Delete
                  </Button>
                </>
              )}
            </ListGroup.Item>
          );
        })}
      </ListGroup>
      <Form onSubmit={addGroup} className="d-flex gap-2">
        <Form.Control
          aria-label="New group name"
          placeholder="Add a group"
          value={newName}
          onChange={(event) => setNewName(event.target.value)}
          disabled={busy}
          style={{ maxWidth: "16rem" }}
        />
        <Button type="submit" disabled={busy || !newName.trim()}>
          Add group
        </Button>
      </Form>
      {error && (
        <Alert variant="danger" className="mt-2">
          {error}
        </Alert>
      )}
    </section>
  );
}

export default GroupManager;
