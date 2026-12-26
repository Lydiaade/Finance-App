import React, { Component } from "react";
import "./App.css";
import NavigationBar from "./components/general/Navbar";
import "bootstrap/dist/css/bootstrap.min.css";
import "./theme.css";
import { Navigate, Route, Routes, useParams } from "react-router-dom";
import AccountsPage from "./pages/Accounts";
import Account from "./pages/Account";
import AccountForm from "./pages/AccountForm";
import Segments from "./pages/Segments";
import MergeSegment from "./pages/MergeSegment";
import PayeeRules from "./pages/PayeeRules";
import ViewUpload from "./pages/ViewUpload";
import AddTransaction from "./pages/AddTransaction";
import MonthlyDashboard from "./pages/MonthlyDashboard";
import YearView from "./pages/YearView";
import SetBudgets from "./pages/SetBudgets";
import Transactions from "./pages/Transactions";
import Import from "./pages/Import";
import Help from "./pages/Help";

// Old account links (/:id/transactions and /:id/edit) open the new account pages.
function RedirectToAccount({ suffix = "" }) {
  const { id } = useParams();
  return <Navigate to={`/accounts/${id}${suffix}`} replace />;
}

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
            <Route path="/:id/transactions" element={<RedirectToAccount />} />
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
            <Route path="/accounts/new" element={<AccountForm />} />
            <Route path="/accounts/:id" element={<Account />} />
            <Route path="/accounts/:id/edit" element={<AccountForm />} />
            <Route
              path="/account"
              element={<Navigate to="/accounts/new" replace />}
            />
            <Route path="/segments" element={<Segments />} />
            <Route path="/segments/:id/merge" element={<MergeSegment />} />
            <Route path="/payee-rules" element={<PayeeRules />} />
            <Route path="/month" element={<MonthlyDashboard />} />
            <Route path="/year" element={<YearView />} />
            <Route path="/budgets" element={<SetBudgets />} />
            <Route path="/help" element={<Help />} />
            <Route
              path="/:id/edit"
              element={<RedirectToAccount suffix="/edit" />}
            />
          </Routes>
        </main>
      </div>
    );
  }
}

export default App;
