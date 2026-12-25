import React, { Component } from "react";
import "./App.css";
import NavigationBar from "./components/general/Navbar";
import "bootstrap/dist/css/bootstrap.min.css";
import "./theme.css";
import { Route, Routes } from "react-router-dom";
import UploadTransactionPage from "./pages/UploadTransactions";
import AccountsPage from "./pages/Accounts";
import AccountInformation from "./pages/AccountInformation";
import CreateNewAccount from "./components/CreateNewBankAccount";
import Segments from "./pages/Segments";
import EditAccount from "./pages/EditAccount";
import UploadHistory from "./pages/UploadHistory";
import ViewUpload from "./pages/ViewUpload";
import AddTransaction from "./pages/AddTransaction";
import MonthlyDashboard from "./pages/MonthlyDashboard";
import SetBudgets from "./pages/SetBudgets";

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
              element={<UploadTransactionPage />}
            />
            <Route path="/uploadHistory" element={<UploadHistory />} />
            <Route path="/uploadHistory/:id" element={<ViewUpload />} />
            <Route path="/addTransaction" element={<AddTransaction />} />
            <Route path="/accounts" element={<AccountsPage />} />
            <Route path="/account" element={<CreateNewAccount />} />
            <Route path="/segments" element={<Segments />} />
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
