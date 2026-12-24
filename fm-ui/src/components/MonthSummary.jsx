import { Card, Col, Row } from "react-bootstrap";
import { formatMoney } from "../helpers/utils";

function Figure({ label, value, hint, isBad = false }) {
  return (
    <Col xs={6} md={3} className="mb-3">
      <Card className="h-100">
        <Card.Body>
          <Card.Subtitle className="text-muted mb-1">{label}</Card.Subtitle>
          <Card.Title as="p" className={`h4 mb-0 ${isBad ? "text-danger" : ""}`}>
            {value}
          </Card.Title>
          {hint && <Card.Text className="small text-muted mt-1">{hint}</Card.Text>}
        </Card.Body>
      </Card>
    </Col>
  );
}

function MonthSummary({ summary }) {
  const savingsRate =
    summary.savingsRate === null ? "—" : `${(Number(summary.savingsRate) * 100).toFixed(1)}%`;
  return (
    <section aria-label="Month summary">
      <Row>
        <Figure label="Take-home pay" value={formatMoney(summary.takeHomePay)} />
        <Figure label="Other income" value={formatMoney(summary.otherIncome)} />
        <Figure label="Tithe" value={formatMoney(summary.tithe)} />
        <Figure
          label="Available income"
          value={formatMoney(summary.availableIncome)}
          hint="Take-home pay plus other income, minus tithe"
        />
        <Figure
          label="Spending"
          value={formatMoney(summary.spending)}
          hint="After refunds and money paid back; transfers left out"
        />
        <Figure label="Saved" value={formatMoney(summary.saved)} hint="Transfers into savings and investments" />
        <Figure
          label="Left over"
          value={formatMoney(summary.leftOver)}
          isBad={Number(summary.leftOver) < 0}
          hint="Available income minus spending and saved"
        />
        <Figure label="Savings rate" value={savingsRate} hint="Saved as a share of take-home pay" />
      </Row>
    </section>
  );
}

export default MonthSummary;
