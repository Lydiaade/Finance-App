import {Component} from "react";
import {Col, Row} from "react-bootstrap";
import "./AccountOverview.css"
import {BACKEND_URL} from "../config";
import {formatIsoDateForDisplay, formatMoney} from "../helpers/utils";

class AccountOverview extends Component {
    state = {
        balance: null,
        hasError: false
    }

    componentDidMount() {
        this.getBalance();
    }

    getBalance = () => {
        fetch(`${BACKEND_URL}/accounts/account/${this.props.account.id}/balance`)
            .then((response) => {
                if (!response.ok) {
                    throw new Error("Balance request failed");
                }
                return response.json();
            })
            .then((balance) => this.setState({balance: balance}))
            .catch(() => this.setState({hasError: true}));
    }

    renderBalance() {
        const {balance, hasError} = this.state;
        if (hasError) {
            return <h1 className="accountCurrentBalance">Current Balance: unavailable</h1>;
        }
        if (balance === null) {
            return <h1 className="accountCurrentBalance">Current Balance: loading…</h1>;
        }
        return (
            <>
                <h1 className="accountCurrentBalance">Current Balance: {formatMoney(balance.currentBalance)}</h1>
                <p>Opening balance: {formatMoney(balance.openingBalance)} on {formatIsoDateForDisplay(balance.openingBalanceDate)}</p>
            </>
        );
    }

    render() {
        const {id, name, accountType} = this.props.account;
        return (
            <Row className="account">
                <Col lg={10} className="col">
                    <h4 className="accountName">Account Name: {name.toString().toLocaleUpperCase()}</h4>
                    <div className="accountMain">
                        {this.renderBalance()}
                    </div>
                    <h6 className="accountType">Account Type: {accountType}</h6>
                </Col>
                <Col lg={2} className="account-buttons">
                    <a role="button" className="btn btn-outline-primary" href={`/${id}/edit`}>Edit Account</a>
                    <a role="button" className="btn btn-primary" href={`/${id}/transactions`}>View Account</a>
                </Col>
            </Row>
        );
    }
}

export default AccountOverview;
