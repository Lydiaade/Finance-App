import React, { Component } from "react";
import "./App.css";
import NavigationBar from "./components/general/Navbar";
import "bootstrap/dist/css/bootstrap.min.css";
import "./theme.css";
import { Navigate, Route, Routes } from "react-router-dom";
import AccountsPage from "./pages/Accounts";
import AccountInformation from "./pages/AccountInformation";
import CreateNewAccount from "./components/CreateNewBankAccount";
import Segments from "./pages/Segments";
import MergeSegment from "./pages/MergeSegment";
import PayeeRules from "./pages/PayeeRules";
import EditAccount from "./pages/EditAccount";
import ViewUpload from "./pages/ViewUpload";
import AddTransaction from "./pages/AddTransaction";
import MonthlyDashboard from "./pages/MonthlyDashboard";
import SetBudgets from "./pages/SetBudgets";
import Transactions from "./pages/Transactions";
import Import from "./pages/Import";

class App extends Component {
  state = {};

  componentDidMount() {}

  render() {
    return (
      <div className="app-shell">
        <NavigationBar />
        <main className="app-main">
          <Routes>
            <Route path="/" element={<MonthlyDashboard />} />
            <Route path="/:id/transactions" element={<AccountInformation />} />
            <Route
              path="/uploadTransactions"
              element={<Navigate to="/import" replace />}
            />
            <Route
              path="/uploadHistory"
              element={<Navigate to="/import" replace />}
            />
            <Route path="/transactions" element={<Transactions />} />
            <Route path="/import" element={<Import />} />
            <Route path="/uploadHistory/:id" element={<ViewUpload />} />
            <Route path="/addTransaction" element={<AddTransaction />} />
            <Route path="/accounts" element={<AccountsPage />} />
            <Route path="/account" element={<CreateNewAccount />} />
            <Route path="/segments" element={<Segments />} />
            <Route path="/segments/:id/merge" element={<MergeSegment />} />
            <Route path="/payee-rules" element={<PayeeRules />} />
            <Route path="/month" element={<MonthlyDashboard />} />
            <Route path="/budgets" element={<SetBudgets />} />
            <Route path="/:id/edit" element={<EditAccount />} />
          </Routes>
        </main>
      </div>
    );
  }
}

export default App;
