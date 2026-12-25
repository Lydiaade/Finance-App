import { useState } from "react";
import { Alert, Button, Dropdown, Form, Modal } from "react-bootstrap";
import { useNavigate } from "react-router-dom";
import { setCountsTowardsIsa, setSetAside } from "../helpers/isa";
import {
  SEGMENT_ROLES,
  deleteSegmentById,
  renameSegment,
  setSegmentArchived,
  setSegmentGroup,
  setSegmentRole,
} from "../helpers/segments";

const TITLES = {
  rename: (name) => `Rename ${name}`,
  move: (name) => `Move ${name} to a group`,
  role: (name) => `Change how ${name} counts`,
  delete: (name) => `Delete ${name}?`,
};

// The "..." menu on a segment's row. Delete is only offered for unused segments.
function SegmentMenu({ segment, groups, transactionCount, onChanged }) {
  const navigate = useNavigate();
  const [dialog, setDialog] = useState(null);
  const [value, setValue] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const open = (kind) => {
    setError("");
    setValue(
      {
        rename: segment.name,
        move: segment.group ? String(segment.group.id) : "",
        role: segment.role ?? "SPENDING",
      }[kind] ?? ""
    );
    setDialog(kind);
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
      onChanged();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const save = () =>
    run(async () => {
      if (dialog === "rename") await renameSegment(segment.id, value.trim());
      if (dialog === "move")
        await setSegmentGroup(segment.id, value ? Number(value) : null);
      if (dialog === "role") await setSegmentRole(segment.id, value);
      if (dialog === "delete") await deleteSegmentById(segment.id);
    });

  const archive = (archived) =>
    run(() => setSegmentArchived(segment.id, archived));

  return (
    <>
      <Dropdown align="end">
        <Dropdown.Toggle
          variant="light"
          className="icon-menu-toggle"
          aria-label={`Options for ${segment.name}`}
        >
          •••
        </Dropdown.Toggle>
        <Dropdown.Menu>
          <Dropdown.Item onClick={() => open("rename")}>Rename</Dropdown.Item>
          {!segment.archived && (
            <Dropdown.Item
              onClick={() => navigate(`/segments/${segment.id}/merge`)}
            >
              Merge into…
            </Dropdown.Item>
          )}
          <Dropdown.Item onClick={() => open("move")}>
            Move to a group
          </Dropdown.Item>
          <Dropdown.Item onClick={() => open("role")}>
            Change how it counts
          </Dropdown.Item>
          <Dropdown.Item
            onClick={() =>
              run(() => setSetAside(segment.id, !segment.setAside))
            }
          >
            {segment.setAside
              ? "Spread through the month"
              : "Set aside each month"}
          </Dropdown.Item>
          <Dropdown.Item
            onClick={() =>
              run(() =>
                setCountsTowardsIsa(segment.id, !segment.countsTowardsIsa)
              )
            }
          >
            {segment.countsTowardsIsa
              ? "Stop counting towards ISA allowance"
              : "Count towards ISA allowance"}
          </Dropdown.Item>
          {segment.archived ? (
            <Dropdown.Item onClick={() => archive(false)}>
              Unarchive
            </Dropdown.Item>
          ) : (
            <Dropdown.Item onClick={() => archive(true)}>Archive</Dropdown.Item>
          )}
          {transactionCount === 0 && (
            <>
              <Dropdown.Divider />
              <Dropdown.Item
                className="text-danger"
                onClick={() => open("delete")}
              >
                Delete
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
        <Modal
          show
          onHide={close}
          aria-labelledby={`segment-dialog-${segment.id}`}
        >
          <Form
            onSubmit={(event) => {
              event.preventDefault();
              save();
            }}
          >
            <Modal.Header closeButton>
              <Modal.Title id={`segment-dialog-${segment.id}`}>
                {TITLES[dialog](segment.name)}
              </Modal.Title>
            </Modal.Header>
            <Modal.Body>
              {dialog === "rename" && (
                <Form.Group controlId={`rename-${segment.id}`}>
                  <Form.Label>New name</Form.Label>
                  <Form.Control
                    value={value}
                    onChange={(event) => setValue(event.target.value)}
                    disabled={busy}
                    autoFocus
                  />
                  <Form.Text>
                    Its transactions and payee rules keep it under the new name.
                  </Form.Text>
                </Form.Group>
              )}
              {dialog === "move" && (
                <Form.Group controlId={`move-${segment.id}`}>
                  <Form.Label>Group</Form.Label>
                  <Form.Select
                    value={value}
                    onChange={(event) => setValue(event.target.value)}
                    disabled={busy}
                  >
                    <option value="">No group</option>
                    {groups.map((group) => (
                      <option key={group.id} value={group.id}>
                        {group.name}
                      </option>
                    ))}
                  </Form.Select>
                </Form.Group>
              )}
              {dialog === "role" && (
                <Form.Group controlId={`role-${segment.id}`}>
                  <Form.Label>Counts as</Form.Label>
                  <Form.Select
                    value={value}
                    onChange={(event) => setValue(event.target.value)}
                    disabled={busy}
                  >
                    {SEGMENT_ROLES.map((role) => (
                      <option key={role.value} value={role.value}>
                        {role.label}
                      </option>
                    ))}
                  </Form.Select>
                  <Form.Text>
                    Past months are worked out again with the new choice.
                  </Form.Text>
                </Form.Group>
              )}
              {dialog === "delete" && (
                <p className="mb-0">
                  No transactions use it. Its budgets and payee rules are
                  deleted too.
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
              {dialog === "delete" ? (
                <Button type="submit" variant="danger" disabled={busy}>
                  Delete
                </Button>
              ) : (
                <Button
                  type="submit"
                  disabled={busy || (dialog === "rename" && !value.trim())}
                >
                  Save
                </Button>
              )}
            </Modal.Footer>
          </Form>
        </Modal>
      )}
    </>
  );
}

export default SegmentMenu;
