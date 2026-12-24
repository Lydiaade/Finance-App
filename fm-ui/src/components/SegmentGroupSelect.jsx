import { useState } from "react";
import { Form } from "react-bootstrap";
import { setSegmentGroup } from "../helpers/segments";

function SegmentGroupSelect({ segment, groups, onSegmentChanged }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const handleChange = async (event) => {
    const groupId = event.target.value === "" ? null : Number(event.target.value);
    setBusy(true);
    setError("");
    try {
      onSegmentChanged(await setSegmentGroup(segment.id, groupId));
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
        aria-label={`Group for ${segment.name}`}
        value={segment.group?.id ?? ""}
        onChange={handleChange}
        disabled={busy}
      >
        <option value="">No group</option>
        {groups.map((group) => (
          <option value={group.id} key={group.id}>
            {group.name}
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

export default SegmentGroupSelect;
