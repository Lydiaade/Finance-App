import {Component} from "react";
import {BACKEND_URL} from "../config";
import {formatPounds} from "../helpers/utils";

class CurrentAccountOverview extends Component {
    state = {
        accountInfo: null,
        hasError: false
    }

    componentDidMount() {
        this.getAccountInfo();
    }

    getAccountInfo = () => {
        fetch(`${BACKEND_URL}/home/account/overview`,)
            .then((data) => data.json())
            .then((data) => this.setState({accountInfo: data}))
            .catch(() => this.setState({hasError: true}));
    }

    render() {
        const {accountInfo, hasError} = this.state;
        if (hasError) {
            return <div className="container"><h5>Balances are unavailable right now</h5></div>;
        }
        if (accountInfo === null) {
            return <div className="container"><h5>Loading balances…</h5></div>;
        }
        return (
            <div className="container">
                <h5>Opening Balances: {formatPounds(accountInfo.startingBalance)}</h5>
                <h5>Income: {formatPounds(accountInfo.totalIncome)}</h5>
                <h5>Spending: {formatPounds(accountInfo.totalSpending)}</h5>
                <h5>Transfers (net): {formatPounds(accountInfo.netTransfers)}</h5>
                <h5>Current Balance: {formatPounds(accountInfo.currentBalance)}</h5>
            </div>
        )
    }
}

export default CurrentAccountOverview;
