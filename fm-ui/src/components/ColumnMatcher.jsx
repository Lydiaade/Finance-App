import { useState } from "react";
import { Alert, Button, Form } from "react-bootstrap";
import { COLUMN_ROLES, DATE_FORMATS } from "../helpers/columnMatch";

const ROLE_FIELDS = COLUMN_ROLES.map((role) => role.value).filter(Boolean);

// { column name: role field } from a saved or suggested match.
function rolesFrom(match, columns) {
  const roles = {};
  for (const field of ROLE_FIELDS) {
    const chosen = match?.[field];
    const column =
      chosen &&
      columns.find((name) => name.toLowerCase() === chosen.toLowerCase());
    if (column) roles[column] = field;
  }
  return roles;
}

function exampleAmount(value) {
  const number = Math.abs(Number(String(value ?? "").replace(/[£,\s]/g, "")));
  return Number.isFinite(number) && number > 0 ? number.toFixed(2) : "6.45";
}

// The "Match the columns" screen: which column of the file is the date, payee, amount and so on.
// replacing is the past import that saving will replace, if there is one.
function ColumnMatcher({ layout, onSave, onCancel, replacing = null }) {
  const { columns, examples, suggestedMatch } = layout;
  const [roles, setRoles] = useState(() => rolesFrom(suggestedMatch, columns));
  const [dateFormat, setDateFormat] = useState(
    suggestedMatch?.dateFormat ?? "DAY_MONTH_YEAR"
  );
  const [purchasesPositive, setPurchasesPositive] = useState(
    Boolean(suggestedMatch?.purchasesPositive)
  );
  const [changed, setChanged] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const isBarclays = suggestedMatch?.preset === "BARCLAYS" && !changed;

  const columnFor = (field) =>
    Object.keys(roles).find((column) => roles[column] === field) ?? null;

  // A role belongs to one column, so choosing it for another moves it.
  const chooseRole = (column, field) => {
    setRoles((previous) => {
      const next = {};
      for (const [name, role] of Object.entries(previous)) {
        if (name !== column && role !== field) next[name] = role;
      }
      if (field) next[column] = field;
      return next;
    });
    setChanged(true);
    setError("");
  };

  const validate = () => {
    if (!columnFor("dateColumn")) return "Choose which column is the date.";
    if (!columnFor("payeeColumn"))
      return "Choose which column says who was paid.";
    const amount = columnFor("amountColumn");
    const split = columnFor("moneyInColumn") || columnFor("moneyOutColumn");
    if (!amount && !split)
      return "Choose the amount column, or the money in and money out columns.";
    if (amount && split)
      return "Use either one amount column or money in and money out columns, not both.";
    return "";
  };

  const save = async (event) => {
    event.preventDefault();
    const problem = isBarclays ? "" : validate();
    if (problem) {
      setError(problem);
      return;
    }
    const match = isBarclays
      ? { preset: "BARCLAYS" }
      : {
          ...Object.fromEntries(
            ROLE_FIELDS.map((field) => [field, columnFor(field)])
          ),
          dateFormat,
          purchasesPositive:
            Boolean(columnFor("amountColumn")) && purchasesPositive,
        };
    setBusy(true);
    setError("");
    try {
      await onSave(match);
    } catch (err) {
      setError(err.message);
      setBusy(false);
    }
  };

  const amountColumn = columnFor("amountColumn");
  const amountExample = exampleAmount(
    amountColumn ? examples[amountColumn] : null
  );

  return (
    <Form onSubmit={save} className="column-matcher">
      <Button
        variant="link"
        className="px-0 mb-2"
        onClick={onCancel}
        disabled={busy}
      >
        ‹ Import a file
      </Button>
      <h2 className="h4">Match the columns</h2>
      <p className="text-muted">
        {replacing
          ? `Saving replaces the ${replacing.successfulTransactions} ${
              replacing.successfulTransactions === 1
                ? "transaction"
                : "transactions"
            } from ${replacing.fileName}. Later files use these columns too.`
          : "Later files for this account use the same columns. You can change them if something looks wrong."}
      </p>
      {isBarclays && (
        <Alert variant="light" className="border">
          This is a Barclays file, so the payee and note are taken from its Memo
          column.
        </Alert>
      )}

      <div className="table-responsive">
        <table className="table column-match-table">
          <thead>
            <tr>
              <th scope="col">Column in your file</th>
              <th scope="col">Example</th>
              <th scope="col">Use it as</th>
            </tr>
          </thead>
          <tbody>
            {columns.map((column) => (
              <tr key={column}>
                <th scope="row">{column}</th>
                <td className="text-muted text-break">
                  {examples[column] ?? ""}
                </td>
                <td>
                  <Form.Select
                    aria-label={`Use ${column} as`}
                    value={roles[column] ?? ""}
                    onChange={(event) => chooseRole(column, event.target.value)}
                    disabled={busy}
                  >
                    {COLUMN_ROLES.map((role) => (
                      <option key={role.value} value={role.value}>
                        {role.label}
                      </option>
                    ))}
                  </Form.Select>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <div className="column-match-options">
        <Form.Group controlId="match-date-format">
          <Form.Label>Dates are written as</Form.Label>
          <Form.Select
            value={dateFormat}
            onChange={(event) => {
              setDateFormat(event.target.value);
              setChanged(true);
            }}
            disabled={busy}
          >
            {DATE_FORMATS.map((format) => (
              <option key={format.value} value={format.value}>
                {format.label}
              </option>
            ))}
          </Form.Select>
        </Form.Group>
        {amountColumn && (
          <Form.Group controlId="match-purchases">
            <Form.Label>In this file, purchases are shown as</Form.Label>
            <Form.Select
              value={purchasesPositive ? "positive" : "negative"}
              onChange={(event) => {
                setPurchasesPositive(event.target.value === "positive");
                setChanged(true);
              }}
              disabled={busy}
              aria-describedby="match-purchases-help"
            >
              <option value="negative">
                Negative amounts (-{amountExample})
              </option>
              <option value="positive">
                Positive amounts ({amountExample})
              </option>
            </Form.Select>
            <Form.Text id="match-purchases-help">
              Card and bank files often do this differently.
            </Form.Text>
          </Form.Group>
        )}
      </div>

      {error && (
        <Alert variant="danger" className="mt-3">
          {error}
        </Alert>
      )}
      <div className="d-flex gap-2 mt-3">
        <Button type="submit" disabled={busy}>
          {replacing ? "Save and replace" : "Save and import"}
        </Button>
        <Button variant="outline-primary" onClick={onCancel} disabled={busy}>
          Cancel
        </Button>
      </div>
    </Form>
  );
}

export default ColumnMatcher;
