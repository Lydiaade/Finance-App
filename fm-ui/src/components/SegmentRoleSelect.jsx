import { useState } from "react";
import { Form } from "react-bootstrap";
import { SEGMENT_ROLES, setSegmentRole } from "../helpers/segments";

function SegmentRoleSelect({ segment, onSegmentChanged }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const handleChange = async (event) => {
    setBusy(true);
    setError("");
    try {
      onSegmentChanged(await setSegmentRole(segment.id, event.target.value));
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <Form.Select
        size="sm"
        aria-label={`Role for ${segment.name}`}
        value={segment.role ?? "SPENDING"}
        onChange={handleChange}
        disabled={busy}
      >
        {SEGMENT_ROLES.map((role) => (
          <option value={role.value} key={role.value}>
            {role.label}
          </option>
        ))}
      </Form.Select>
      {error && (
        <div className="text-danger small" role="alert">
          {error}
        </div>
      )}
    </>
  );
}

export default SegmentRoleSelect;
