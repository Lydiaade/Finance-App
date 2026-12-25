import { useEffect, useState } from "react";
import { Alert, ProgressBar } from "react-bootstrap";
import { Link } from "react-router-dom";
import { fetchIsaAllowance } from "../helpers/isa";
import { formatMoney } from "../helpers/utils";

function longDate(isoDate) {
  return new Date(`${isoDate}T00:00:00`).toLocaleDateString("en-GB", {
    day: "numeric",
    month: "long",
    year: "numeric",
  });
}

// The tax year's ISA allowance left. It's entered on the Accounts screen.
function YearIsa({ taxYear }) {
  const [isa, setIsa] = useState(null);
  const [error, setError] = useState("");

  useEffect(() => {
    setIsa(null);
    setError("");
    fetchIsaAllowance(taxYear)
      .then(setIsa)
      .catch((err) => setError(err.message));
  }, [taxYear]);

  if (error) return <Alert variant="warning">{error}</Alert>;
  if (isa === null) return null;

  const allowance = isa.allowance === null ? null : Number(isa.allowance);
  const paidIn = Number(isa.paidIn);
  const left = isa.left === null ? null : Number(isa.left);
  return (
    <section className="month-card year-card" aria-labelledby="isa-heading">
      <h2 id="isa-heading" className="h5 mb-0">
        ISA allowance
      </h2>
      <p className="text-muted">
        {isa.label} tax year, ends {longDate(isa.endDate)}
      </p>
      {allowance === null ? (
        <p className="mb-0">
          No allowance entered for {isa.label}.{" "}
          <Link to="/accounts">Enter it on the Accounts screen</Link>.
        </p>
      ) : (
        <>
          <p className={`year-isa-left ${left < 0 ? "text-danger" : ""}`}>
            {left < 0
              ? `${formatMoney(-left)} over`
              : `${formatMoney(left)} left`}
          </p>
          <ProgressBar
            now={allowance > 0 ? Math.min(100, (paidIn / allowance) * 100) : 0}
            variant={left < 0 ? "danger" : "success"}
            className="mb-3"
            aria-label={`${formatMoney(paidIn)} of ${formatMoney(
              allowance
            )} used`}
          />
          <dl className="year-rows mb-0">
            <div className="year-row">
              <dt className="fw-normal">Paid in</dt>
              <dd className="mb-0">{formatMoney(paidIn)}</dd>
            </div>
            <div className="year-row">
              <dt className="fw-normal">Total allowance</dt>
              <dd className="mb-0">{formatMoney(allowance)}</dd>
            </div>
          </dl>
        </>
      )}
    </section>
  );
}

export default YearIsa;
