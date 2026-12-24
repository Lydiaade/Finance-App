import React, { Component } from "react";
import "../App.css";
import { BACKEND_URL } from "../config";
import "bootstrap/dist/css/bootstrap.min.css";
import SegmentContainer from "../components/SegmentContainer";
import PayeeRules from "../components/PayeeRules";
import { Alert } from "react-bootstrap";
import { activeSegments, fetchSegmentGroups } from "../helpers/segments";
import GroupManager from "../components/GroupManager";
import { fetchBudgets } from "../helpers/budgets";

class TransactionsPage extends Component {
  state = {
    segmentData: [],
    groups: [],
    budgets: [],
    loadError: "",
  };

  componentDidMount() {
    this.getSegments();
    this.getGroups();
    this.getBudgets();
  }

  getGroups = () => {
    fetchSegmentGroups()
      .then((groups) => this.setState({ groups }))
      .catch((error) => this.setState({ loadError: error.message }));
  };

  // Group changes alter what each segment shows (its group's name and order), so reload both.
  handleGroupsChanged = () => {
    this.getGroups();
    this.getSegments();
  };

  // A merge moves transactions, rules and budgets and deletes a segment, so reload everything.
  handleSegmentsMerged = () => {
    this.getSegments();
    this.getBudgets();
  };

  getBudgets = () => {
    fetchBudgets()
      .then((budgets) => this.setState({ budgets }))
      .catch((error) => this.setState({ loadError: error.message }));
  };

  handleSegmentChanged = (updated) => {
    this.setState((prevState) => ({
      segmentData: prevState.segmentData.map((segment) =>
        segment.id === updated.id ? updated : segment
      ),
    }));
  };

  getSegments = () => {
    fetch(`${BACKEND_URL}/segments`)
      .then((data) => data.json())
      .then((data) => this.setState({ segmentData: data }));
  };

  // FM-19 follow-up: SegmentContainer no longer mutates the segment list (or
  // reloads the page) itself for the rename/delete-anyway flows - this page
  // owns segmentData and updates it in place based on what actually
  // succeeded server-side.
  handleSegmentDeleted = (segmentId) => {
    this.setState((prevState) => ({
      segmentData: prevState.segmentData.filter((segment) => segment.id !== segmentId),
    }));
  };

  handleSegmentRenamed = (segmentId, newName) => {
    this.setState((prevState) => ({
      segmentData: prevState.segmentData.map((segment) =>
        segment.id === segmentId ? { ...segment, name: newName } : segment
      ),
    }));
  };

  render() {
    return (
      <div>
        <React.Fragment>
          <h1 className="pageTitle">All Segments</h1>
          <main className="container-fluid m-2">
            {this.state.loadError && <Alert variant="warning">{this.state.loadError}</Alert>}
            <p className="text-muted small">
              A segment&apos;s role decides how it counts in the monthly review. Changing a role
              recalculates past months too.
            </p>
            <div className="itemList">
              <SegmentContainer
                segments={this.state.segmentData}
                onSegmentDeleted={this.handleSegmentDeleted}
                onSegmentRenamed={this.handleSegmentRenamed}
                groups={this.state.groups}
                budgets={this.state.budgets}
                onSegmentChanged={this.handleSegmentChanged}
                onBudgetsChanged={this.getBudgets}
                onSegmentsMerged={this.handleSegmentsMerged}
                onSegmentAdded={(segment) =>
                  this.setState((prevState) => ({ segmentData: [...prevState.segmentData, segment] }))
                }
              />
            </div>
            <GroupManager
              groups={this.state.groups}
              segments={this.state.segmentData}
              onGroupsChanged={this.handleGroupsChanged}
            />
            <PayeeRules segments={activeSegments(this.state.segmentData)} />
          </main>
        </React.Fragment>
      </div>
    );
  }
}

export default TransactionsPage;
