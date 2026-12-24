import React, { useState } from "react";
import { Badge, Form } from "react-bootstrap";
import { BACKEND_URL } from "../config";
import "./SegmentContainer.css";
import SegmentGroupSelect from "./SegmentGroupSelect";
import SegmentBudgetCell from "./SegmentBudgetCell";
import SegmentRoleSelect from "./SegmentRoleSelect";
import SegmentActions from "./SegmentActions";

// Grouped segments first, in group order, then ungrouped ones; alphabetical within each.
function sortByGroup(segments) {
  return [...segments].sort((a, b) => {
    const positionA = a.group ? a.group.position : Number.MAX_SAFE_INTEGER;
    const positionB = b.group ? b.group.position : Number.MAX_SAFE_INTEGER;
    return positionA - positionB || a.name.localeCompare(b.name);
  });
}

// The parent (Segments.jsx) owns the segment list; this component reports what changed.
const SegmentContainer = ({
  segments,
  onSegmentDeleted,
  onSegmentRenamed,
  groups = [],
  budgets = [],
  onSegmentChanged = () => {},
  onBudgetsChanged = () => {},
  onSegmentsMerged = () => {},
}) => {
  const [segmentValue, setSegmentValue] = useState("");
  const [showArchived, setShowArchived] = useState(false);

  const list = Array.isArray(segments) ? segments : [];
  const archivedCount = list.filter((segment) => segment.archived).length;
  const visible = showArchived ? list : list.filter((segment) => !segment.archived);

  const handleKeyPress = async (e) => {
    if (e.key === "Enter") {
      try {
        fetch(`${BACKEND_URL}/segments/segment`, {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
          },
          body: JSON.stringify({ name: segmentValue }),
        });
        window.location.reload();
      } catch (error) {
        console.error("Error saving data:", error);
      }
    }
  };

  return (
    <div>
      {archivedCount > 0 && (
        <Form.Check
          type="switch"
          id="show-archived-segments"
          className="mb-2"
          label={`Show archived segments (${archivedCount})`}
          checked={showArchived}
          onChange={(event) => setShowArchived(event.target.checked)}
        />
      )}
      <table className="table container-fluid">
        <thead>
          <tr className="segmentHeader">
            <th scope="col" className="SegmentName">
              Segment Name
            </th>
            <th scope="col" className="SegmentGroup">
              Group
            </th>
            <th scope="col" className="SegmentRole">
              Role
            </th>
            <th scope="col" className="SegmentBudget">
              Monthly budget
            </th>
            <th scope="col" className="SegmentActions">
              <span className="visually-hidden">Actions</span>
            </th>
          </tr>
        </thead>
        <tbody>
          {sortByGroup(visible).map((segment) => (
            <tr className={`segment ${segment.archived ? "text-muted" : ""}`} key={segment.id}>
              <td className="segmentName">
                {segment.name}
                {segment.archived && (
                  <Badge bg="secondary" className="ms-2">
                    Archived
                  </Badge>
                )}
              </td>
              <td className="segmentGroup">
                <SegmentGroupSelect segment={segment} groups={groups} onSegmentChanged={onSegmentChanged} />
              </td>
              <td className="segmentRole">
                <SegmentRoleSelect segment={segment} onSegmentChanged={onSegmentChanged} />
              </td>
              <td className="segmentBudget">
                <SegmentBudgetCell segment={segment} budgets={budgets} onBudgetsChanged={onBudgetsChanged} />
              </td>
              <td className="segmentActions">
                <SegmentActions
                  segment={segment}
                  segments={list}
                  onRenamed={onSegmentRenamed}
                  onChanged={onSegmentChanged}
                  onDeleted={onSegmentDeleted}
                  onMerged={onSegmentsMerged}
                />
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      <div className="form-group">
        <input
          type="text"
          className="form-control"
          id="inputBox"
          placeholder="Add a new segment"
          value={segmentValue}
          onChange={(e) => setSegmentValue(e.target.value)}
          onKeyDown={handleKeyPress}
        />
      </div>
    </div>
  );
};

export default SegmentContainer;
