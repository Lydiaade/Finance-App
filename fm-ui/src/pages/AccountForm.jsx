import { useEffect, useState } from "react";
import { Alert, Button, Form, Modal, Spinner } from "react-bootstrap";
import { Link, useNavigate, useParams } from "react-router-dom";
import {
  ACCOUNT_TYPES,
  canBeIsa,
  createAccount,
  deleteAccount,
  fetchAccount,
  fetchBankSuggestions,
  isaKindsFor,
  isOwedType,
  toStoredBalance,
  updateAccount,
} from "../helpers/accounts";
import "./Accounts.css";

function todayIso() {
  const now = new Date();
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(
    2,
    "0"
  )}-${String(now.getDate()).padStart(2, "0")}`;
}

const EMPTY = {
  name: "",
  bankName: "",
  accountType: "",
  balance: "0.00",
  balanceDate: todayIso(),
  sortCode: "",
  accountNumber: "",
  mainAccount: false,
  isIsa: false,
  isaKind: "",
};

// What's sent for the kind of ISA: blank when it isn't one.
function isaKindToSave(form) {
  return canBeIsa(form.accountType) && form.isIsa ? form.isaKind : "";
}

// Adding (no id) and editing (/accounts/:id/edit) share this form. If saving fails, everything
// typed stays and the reason is shown.
function AccountForm() {
  const { id } = useParams();
  const editing = id !== undefined;
  const navigate = useNavigate();
  const [form, setForm] = useState(editing ? null : EMPTY);
  const [banks, setBanks] = useState([]);
  const [showDetails, setShowDetails] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [loadError, setLoadError] = useState("");
  const [confirmingDelete, setConfirmingDelete] = useState(false);

  useEffect(() => {
    fetchBankSuggestions()
      .then(setBanks)
      .catch(() => setBanks([]));
  }, []);

  useEffect(() => {
    if (!editing) return;
    fetchAccount(id)
      .then((account) => {
        const loaded = {
          name: account.name ?? "",
          bankName: account.bankName ?? "",
          accountType: account.accountType ?? "",
          balance:
            account.currentBalance === null
              ? "0.00"
              : Number(account.currentBalance).toFixed(2),
          balanceDate: account.currentBalanceDate ?? todayIso(),
          sortCode: account.sortCode ?? "",
          accountNumber: account.accountNumber ?? "",
          mainAccount: account.mainBankAccount,
          isIsa: Boolean(account.isaKind),
          isaKind:
            account.isaKind && account.isaKind !== "NOT_SET"
              ? account.isaKind
              : "",
          isaKindNotSet: account.isaKind === "NOT_SET",
        };
        setForm(loaded);
        setShowDetails(Boolean(account.sortCode || account.accountNumber));
      })
      .catch((err) => setLoadError(err.message));
  }, [editing, id]);

  const update = (field) => (event) => {
    const value =
      event.target.type === "checkbox"
        ? event.target.checked
        : event.target.value;
    setForm((previous) => {
      const next = { ...previous, [field]: value };
      // A kind of ISA the new type can't be is cleared, so it has to be chosen again.
      if (
        !isaKindsFor(next.accountType).some(
          (kind) => kind.value === next.isaKind
        )
      ) {
        next.isaKind = "";
      }
      return next;
    });
  };

  const validate = () => {
    if (!form.name.trim()) return "Give the account a name.";
    if (!form.accountType) return "Choose the type of account.";
    if (canBeIsa(form.accountType) && form.isIsa && !form.isaKind)
      return "Choose the kind of ISA.";
    if (editing) return "";
    if (form.balance === "" || Number.isNaN(Number(form.balance)))
      return "Enter the balance, or 0.";
    if (!form.balanceDate) return "Choose the date of the balance.";
    return "";
  };

  const save = async (event) => {
    event.preventDefault();
    const problem = validate();
    if (problem) {
      setError(problem);
      return;
    }
    setBusy(true);
    setError("");
    try {
      let accountId = id;
      if (editing) {
        await updateAccount(id, {
          name: form.name,
          bankName: form.bankName,
          accountType: form.accountType,
          sortCode: form.sortCode,
          accountNumber: form.accountNumber,
          mainAccount: form.mainAccount,
          isaKind: isaKindToSave(form),
        });
      } else {
        const created = await createAccount({
          name: form.name,
          accountBank: form.bankName,
          accountType: form.accountType,
          sortCode: form.sortCode,
          accountNumber: form.accountNumber,
          currentBalance: toStoredBalance(form.accountType, form.balance),
          balanceDate: form.balanceDate,
          currency: "GBP",
          isMainAccount: form.mainAccount,
          isaKind: isaKindToSave(form),
        });
        accountId = created.id;
      }
      navigate(`/accounts/${accountId}`);
    } catch (err) {
      setError(err.message);
      setBusy(false);
    }
  };

  const remove = async () => {
    setBusy(true);
    setError("");
    try {
      await deleteAccount(id);
      navigate("/accounts");
    } catch (err) {
      setConfirmingDelete(false);
      setError(err.message);
      setBusy(false);
    }
  };

  const backTo = editing ? `/accounts/${id}` : "/accounts";

  return (
    <div className="account-form-page">
      <Link to={backTo} className="d-inline-block mb-3 fw-semibold">
        ‹ {editing ? "Account" : "Accounts"}
      </Link>
      <h1 className="pageTitle">
        {editing ? "Edit account" : "Add an account"}
      </h1>

      {loadError && <Alert variant="danger">{loadError}</Alert>}
      {form === null && !loadError && (
        <Spinner
          animation="border"
          role="status"
          aria-label="Loading account"
        />
      )}

      {form && (
        <Form onSubmit={save} noValidate>
          <section className="fm-card mb-4">
            <div className="account-form-grid mb-3">
              <Form.Group controlId="account-name">
                <Form.Label>Name</Form.Label>
                <Form.Control
                  value={form.name}
                  onChange={update("name")}
                  disabled={busy}
                />
              </Form.Group>
              <Form.Group controlId="account-bank">
                <Form.Label>Bank or provider</Form.Label>
                <Form.Control
                  value={form.bankName}
                  onChange={update("bankName")}
                  list="bank-suggestions"
                  disabled={busy}
                  aria-describedby="account-bank-help"
                />
                <datalist id="bank-suggestions">
                  {banks.map((bank) => (
                    <option key={bank} value={bank} />
                  ))}
                </datalist>
                <Form.Text id="account-bank-help">Any name works.</Form.Text>
              </Form.Group>
            </div>

            <fieldset className="mb-3">
              <legend className="form-label fs-6">Type</legend>
              <div className="type-choices">
                {ACCOUNT_TYPES.map((type) => (
                  <Form.Check
                    key={type.value}
                    type="radio"
                    className="type-choice"
                    id={`account-type-${type.value}`}
                    name="accountType"
                    label={type.label}
                    value={type.value}
                    checked={form.accountType === type.value}
                    onChange={update("accountType")}
                    disabled={busy}
                  />
                ))}
              </div>
            </fieldset>

            {canBeIsa(form.accountType) && (
              <div className="mb-3">
                <Form.Check
                  id="account-is-isa"
                  label="This is an ISA"
                  checked={form.isIsa}
                  onChange={update("isIsa")}
                  disabled={busy}
                />
                {form.isIsa && (
                  <fieldset className="mt-2 ms-4">
                    <legend className="form-label fs-6">Kind of ISA</legend>
                    {form.isaKindNotSet && (
                      <p className="small mb-2">
                        This account was set up before ISAs had a kind. Choose
                        Savings or Investments above, then its kind. It counts
                        towards your allowance whichever you choose.
                      </p>
                    )}
                    <div className="type-choices">
                      {isaKindsFor(form.accountType).map((kind) => (
                        <Form.Check
                          key={kind.value}
                          type="radio"
                          className="type-choice"
                          id={`isa-kind-${kind.value}`}
                          name="isaKind"
                          label={kind.label}
                          value={kind.value}
                          checked={form.isaKind === kind.value}
                          onChange={update("isaKind")}
                          disabled={busy}
                        />
                      ))}
                    </div>
                    <Form.Text>
                      Money you pay in counts towards your ISA allowance.
                    </Form.Text>
                  </fieldset>
                )}
              </div>
            )}

            {editing ? (
              <p className="text-muted mb-0">
                To change the balance, use Update balance on the account&apos;s
                page, so earlier balances are kept.
              </p>
            ) : (
              <div className="account-form-grid">
                <Form.Group controlId="account-balance">
                  <Form.Label>
                    {isOwedType(form.accountType)
                      ? "Amount you owe (£)"
                      : "Balance today (£)"}
                  </Form.Label>
                  <Form.Control
                    type="number"
                    step="0.01"
                    value={form.balance}
                    onChange={update("balance")}
                    disabled={busy}
                    aria-describedby="account-balance-help"
                  />
                  <Form.Text id="account-balance-help">
                    {isOwedType(form.accountType)
                      ? "If it's in credit, enter it as a minus. "
                      : "Enter an overdraft as a minus. "}
                    The balance at the end of that day.
                  </Form.Text>
                </Form.Group>
                <Form.Group controlId="account-balance-date">
                  <Form.Label>Date</Form.Label>
                  <Form.Control
                    type="date"
                    value={form.balanceDate}
                    onChange={update("balanceDate")}
                    disabled={busy}
                  />
                </Form.Group>
              </div>
            )}
          </section>

          <section className="fm-card mb-4">
            <Form.Check
              id="account-main"
              label="This is my main account"
              checked={form.mainAccount}
              onChange={update("mainAccount")}
              disabled={busy}
            />
            {showDetails ? (
              <div className="account-form-grid mt-3">
                <Form.Group controlId="account-sort-code">
                  <Form.Label>Sort code (optional)</Form.Label>
                  <Form.Control
                    value={form.sortCode}
                    onChange={update("sortCode")}
                    placeholder="12-34-56"
                    inputMode="numeric"
                    disabled={busy}
                  />
                </Form.Group>
                <Form.Group controlId="account-number">
                  <Form.Label>Account number (optional)</Form.Label>
                  <Form.Control
                    value={form.accountNumber}
                    onChange={update("accountNumber")}
                    inputMode="numeric"
                    disabled={busy}
                  />
                </Form.Group>
                <Form.Text className="mt-0">
                  Imports into this account check that the file is for it.
                </Form.Text>
              </div>
            ) : (
              <Button
                variant="link"
                className="px-0 mt-2"
                onClick={() => setShowDetails(true)}
              >
                Add a sort code and account number (optional)
              </Button>
            )}
          </section>

          {error && (
            <Alert variant="danger" role="alert">
              {error}
            </Alert>
          )}

          <div className="d-flex flex-wrap gap-2 align-items-center">
            <Button type="submit" disabled={busy}>
              {editing ? "Save changes" : "Add account"}
            </Button>
            <Link to={backTo} className="btn btn-outline-primary">
              Cancel
            </Link>
            {editing && (
              <Button
                variant="outline-danger"
                className="ms-auto"
                onClick={() => setConfirmingDelete(true)}
                disabled={busy}
              >
                Delete account
              </Button>
            )}
          </div>
        </Form>
      )}

      {confirmingDelete && (
        <Modal
          show
          onHide={() => !busy && setConfirmingDelete(false)}
          aria-labelledby="delete-account-title"
        >
          <Modal.Header closeButton>
            <Modal.Title id="delete-account-title">
              Delete {form.name}?
            </Modal.Title>
          </Modal.Header>
          <Modal.Body>
            Its transactions and past imports are deleted too. This can&apos;t
            be undone.
          </Modal.Body>
          <Modal.Footer>
            <Button
              variant="outline-secondary"
              onClick={() => setConfirmingDelete(false)}
              disabled={busy}
            >
              Cancel
            </Button>
            <Button variant="danger" onClick={remove} disabled={busy}>
              Delete account
            </Button>
          </Modal.Footer>
        </Modal>
      )}
    </div>
  );
}

export default AccountForm;
