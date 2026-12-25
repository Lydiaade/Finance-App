import React, { Component } from "react";
import "../App.css";
import "bootstrap/dist/css/bootstrap.min.css";
import { BACKEND_URL } from "../config";
import UploadData from "../components/UploadData";
import { Link } from "react-router-dom";

class UploadHistory extends Component {
  state = {};

  componentDidMount() {
    this.getUploads();
  }

  getUploads = () => {
    fetch(`${BACKEND_URL}/uploads`)
      .then((data) => data.json())
      .then((data) => this.setState({ uploads: data }));
  };

  render() {
    return (
      <div className="container">
        <div className="page-header">
          <h1 className="pageTitle">Past imports</h1>
          <div className="d-flex flex-wrap gap-2">
            <Link className="btn btn-outline-primary" to="/addTransaction">
              Add one
            </Link>
            <Link className="btn btn-primary" to="/uploadTransactions">
              Import file
            </Link>
          </div>
        </div>
        <div className="table-responsive">
          <table className="table">
            <thead>
              <tr className="transaction-header">
                <th scope="col" className="Name">
                  File Name
                </th>
                <th scope="col" className="Upload Date">
                  Upload Date
                </th>
                <th scope="col" className="Bank Account">
                  Bank Account
                </th>
                <th scope="col" className="transactions">
                  Number Of Transactions
                </th>
                <th scope="col" className="Actions">
                  Actions
                </th>
              </tr>
            </thead>
            <tbody>
              {this.state.uploads &&
                this.state.uploads.map((data) => (
                  <UploadData key={data.id} upload={data} />
                ))}
            </tbody>
          </table>
        </div>
      </div>
    );
  }
}

export default UploadHistory;
