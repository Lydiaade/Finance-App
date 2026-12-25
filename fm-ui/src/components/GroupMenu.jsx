import { useState } from "react";
import { Alert, Button, Dropdown, Form, Modal } from "react-bootstrap";
import {
  deleteSegmentGroup,
  moveSegmentGroup,
  renameSegmentGroup,
} from "../helpers/segments";

// The "..." menu on a group. A group can only be deleted once it has no segments.
function GroupMenu({ group, isFirst, isLast, segmentCount, onChanged }) {
  const [dialog, setDialog] = useState(null);
  const [name, setName] = useState(group.name);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const run = async (action) => {
    setBusy(true);
    setError("");
    try {
      await action();
      setDialog(null);
      onChanged();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const open = (kind) => {
    setError("");
    setName(group.name);
    setDialog(kind);
  };

  const close = () => {
    if (!busy) setDialog(null);
  };

  return (
    <>
      <Dropdown align="end">
        <Dropdown.Toggle
          variant="light"
          className="icon-menu-toggle"
          aria-label={`Options for the ${group.name} group`}
        >
          •••
        </Dropdown.Toggle>
        <Dropdown.Menu>
          <Dropdown.Item onClick={() => open("rename")}>
            Rename group
          </Dropdown.Item>
          <Dropdown.Item
            disabled={isFirst}
            onClick={() => run(() => moveSegmentGroup(group.id, "up"))}
          >
            Move up
          </Dropdown.Item>
          <Dropdown.Item
            disabled={isLast}
            onClick={() => run(() => moveSegmentGroup(group.id, "down"))}
          >
            Move down
          </Dropdown.Item>
          {segmentCount === 0 && (
            <>
              <Dropdown.Divider />
              <Dropdown.Item
                className="text-danger"
                onClick={() => open("delete")}
              >
                Delete group
              </Dropdown.Item>
            </>
          )}
        </Dropdown.Menu>
      </Dropdown>
      {error && !dialog && (
        <div className="text-danger small" role="alert">
          {error}
        </div>
      )}

      {dialog && (
        <Modal show onHide={close} aria-labelledby={`group-dialog-${group.id}`}>
          <Form
            onSubmit={(event) => {
              event.preventDefault();
              run(() =>
                dialog === "rename"
                  ? renameSegmentGroup(group.id, name.trim())
                  : deleteSegmentGroup(group.id)
              );
            }}
          >
            <Modal.Header closeButton>
              <Modal.Title id={`group-dialog-${group.id}`}>
                {dialog === "rename"
                  ? `Rename ${group.name}`
                  : `Delete ${group.name}?`}
              </Modal.Title>
            </Modal.Header>
            <Modal.Body>
              {dialog === "rename" ? (
                <Form.Group controlId={`group-name-${group.id}`}>
                  <Form.Label>Group name</Form.Label>
                  <Form.Control
                    value={name}
                    onChange={(event) => setName(event.target.value)}
                    disabled={busy}
                    autoFocus
                  />
                </Form.Group>
              ) : (
                <p className="mb-0">
                  It has no segments, so nothing else changes.
                </p>
              )}
              {error && (
                <Alert variant="danger" className="mt-3 mb-0">
                  {error}
                </Alert>
              )}
            </Modal.Body>
            <Modal.Footer>
              <Button
                variant="outline-secondary"
                onClick={close}
                disabled={busy}
              >
                Cancel
              </Button>
              {dialog === "rename" ? (
                <Button type="submit" disabled={busy || !name.trim()}>
                  Save
                </Button>
              ) : (
                <Button type="submit" variant="danger" disabled={busy}>
                  Delete group
                </Button>
              )}
            </Modal.Footer>
          </Form>
        </Modal>
      )}
    </>
  );
}

export default GroupMenu;
