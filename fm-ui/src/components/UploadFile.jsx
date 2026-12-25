import { Component } from "react";
import { BACKEND_URL } from "../config";
import { Button, Form } from "react-bootstrap";
import UploadResult from "./UploadResult";
import ColumnMatcher from "./ColumnMatcher";
import {
  describeFile,
  fetchColumnMatch,
  saveColumnMatch,
} from "../helpers/columnMatch";

class UploadFile extends Component {
  state = {
    bankAccount: this.props.initialAccountId ?? "",
    selectedFile: null,
    bankAccounts: [],
    alert: null,
    fieldErrors: {},
    result: null,
    summary: null,
    matching: null,
    hasMatch: null,
  };

  componentDidMount() {
    this.getBankAccounts();
    this.checkMatch(this.state.bankAccount);
  }

  // Whether the account's columns are already matched, shown under the account choice.
  checkMatch = (accountId) => {
    this.setState({ hasMatch: null });
    if (!accountId) return;
    fetchColumnMatch(accountId)
      .then((match) => {
        if (this.state.bankAccount === accountId) {
          this.setState({ hasMatch: match !== null });
        }
      })
      .catch(() => {});
  };

  openMatcher = async () => {
    const { selectedFile, bankAccount } = this.state;
    if (!selectedFile) {
      this.setState({
        fieldErrors: {
          selectedFile: "Choose the file first, so its columns can be shown.",
        },
      });
      return;
    }
    try {
      this.setState({
        matching: await describeFile(selectedFile, bankAccount),
        alert: null,
      });
    } catch (error) {
      this.setState({
        alert: {
          type: "danger",
          title: "Couldn't read this file",
          body: error.message,
        },
      });
    }
  };

  // Saves the match, then imports the same file with it.
  saveMatchAndImport = async (match) => {
    await saveColumnMatch(this.state.bankAccount, match);
    this.setState({ matching: null, hasMatch: true });
    await this.onSubmit();
  };

  getBankAccounts = () => {
    fetch(`${BACKEND_URL}/accounts`)
      .then((data) => data.json())
      .then((data) => this.setState({ bankAccounts: data }));
  };

  clearFieldError = (field) => {
    const { [field]: _removed, ...rest } = this.state.fieldErrors;
    this.setState({ fieldErrors: rest, alert: null });
  };

  onFileChange = (event) => {
    this.setState({ selectedFile: event.target.files[0] });
    this.clearFieldError("selectedFile");
  };

  handleBankAccountChange = (event) => {
    this.setState({ bankAccount: event.target.value });
    this.clearFieldError("bankAccount");
    this.checkMatch(event.target.value);
  };

  // The import's counts: added, already in the account (likely duplicates) and skipped rows.
  summaryOf = (info, skippedCount) => ({
    fileName: info.fileName,
    added: info.successfulTransactions,
    alreadyThere: info.failedTransactions - skippedCount,
    skipped: skippedCount,
  });

  handleDuplicateImported = (upload) => {
    this.setState((previous) => ({
      summary: this.summaryOf(upload, previous.result.skippedRows.length),
    }));
    this.props.onUploaded?.();
  };

  readErrorMessage = async (response) => {
    try {
      const message = await response.text();
      return message || this.errorMessageForStatus(response.status);
    } catch (error) {
      return this.errorMessageForStatus(response.status);
    }
  };

  errorMessageForStatus = (status) => {
    if (status === 422) {
      return "Ensure all transactions match the selected bank account.";
    }
    if (status === 400) {
      return "Ensure all transactions match the required format.";
    }
    return "Upload failed. Please try again.";
  };

  onSubmit = async () => {
    const { selectedFile, bankAccount } = this.state;

    const fieldErrors = {};
    if (!bankAccount) fieldErrors.bankAccount = "Please select a bank account.";
    if (!selectedFile) fieldErrors.selectedFile = "Please select a CSV file.";

    if (Object.keys(fieldErrors).length > 0) {
      this.setState({
        fieldErrors,
        alert: {
          type: "danger",
          title: "Missing details",
          body: Object.values(fieldErrors).join(" "),
        },
      });
      return;
    }

    const formData = new FormData();
    formData.append("file", selectedFile);
    formData.append("bankAccount", bankAccount);

    try {
      const response = await fetch(`${BACKEND_URL}/uploads/upload`, {
        method: "POST",
        body: formData,
      });

      if (response.status === 202) {
        const result = await response.json();
        this.setState({
          alert: null,
          summary: this.summaryOf(result.upload, result.skippedRows.length),
          result,
          bankAccount: "",
          selectedFile: null,
          fieldErrors: {},
        });
        this.props.onUploaded?.();
        return;
      }

      if (response.status === 409) {
        this.setState({
          matching: await response.json(),
          alert: null,
          result: null,
          summary: null,
        });
        return;
      }

      const message = await this.readErrorMessage(response);
      this.setState({
        alert: {
          type: "danger",
          title: "Couldn't import this file",
          body: message,
        },
        result: null,
        summary: null,
      });
    } catch (error) {
      this.setState({
        alert: {
          type: "danger",
          title: "Couldn't import this file",
          body: "An error occurred while uploading. Please try again.",
        },
        result: null,
        summary: null,
      });
    }
  };

  render() {
    const { alert, bankAccount, bankAccounts, fieldErrors, result, summary } =
      this.state;

    if (this.state.matching) {
      return (
        <ColumnMatcher
          layout={this.state.matching}
          onSave={this.saveMatchAndImport}
          onCancel={() => this.setState({ matching: null })}
        />
      );
    }

    return (
      <div>
        <Form className="import-form">
          <Form.Group className="mb-3" controlId="formBankAccount">
            <Form.Label>Account</Form.Label>
            <Form.Select
              value={bankAccount}
              onChange={this.handleBankAccountChange}
              isInvalid={!!fieldErrors.bankAccount}
              required
            >
              <option value="">Choose an account</option>
              {bankAccounts.map((account) => (
                <option value={account.id} key={account.id}>
                  {account.name}
                </option>
              ))}
            </Form.Select>
            <Form.Control.Feedback type="invalid">
              {fieldErrors.bankAccount}
            </Form.Control.Feedback>
          </Form.Group>
          {bankAccount && this.state.hasMatch !== null && (
            <p className="text-muted small mb-3">
              {this.state.hasMatch ? (
                <>
                  Columns already matched.{" "}
                  <Button
                    variant="link"
                    className="p-0 align-baseline small"
                    onClick={this.openMatcher}
                  >
                    Change
                  </Button>
                </>
              ) : (
                "The first file you import for this account will ask which column is which."
              )}
            </p>
          )}
          <Form.Group controlId="formFile" className="mb-3">
            <Form.Label>Bank file (.csv)</Form.Label>
            <Form.Control
              type="file"
              accept=".csv"
              required
              onChange={this.onFileChange}
              isInvalid={!!fieldErrors.selectedFile}
            />
            <Form.Control.Feedback type="invalid">
              {fieldErrors.selectedFile}
            </Form.Control.Feedback>
          </Form.Group>
          <Button variant="primary" type="button" onClick={this.onSubmit}>
            Import file
          </Button>
        </Form>

        {alert && (
          <div className={`alert alert-${alert.type} mt-3`} role="alert">
            <h2 className="h5 alert-heading">{alert.title}</h2>
            <p style={{ whiteSpace: "pre-line", marginBottom: 0 }}>
              {alert.body}
            </p>
          </div>
        )}

        {summary && (
          <section
            className="import-summary"
            aria-label={`Imported ${summary.fileName}`}
          >
            <h2 className="h5">{summary.fileName}</h2>
            <dl className="import-counts">
              <div>
                <dd>{summary.added}</dd>
                <dt>added</dt>
              </div>
              <div>
                <dd>{summary.alreadyThere}</dd>
                <dt>already in your account</dt>
              </div>
              <div>
                <dd>{summary.skipped}</dd>
                <dt>skipped</dt>
              </div>
            </dl>
          </section>
        )}
        {result && (
          <UploadResult
            key={result.upload.id}
            uploadId={result.upload.id}
            duplicates={result.duplicates}
            skippedRows={result.skippedRows}
            onImported={this.handleDuplicateImported}
          />
        )}
      </div>
    );
  }
}

export default UploadFile;
