import { useEffect } from "react";
import { Link, useLocation } from "react-router-dom";
import "./Help.css";

const SECTIONS = [
  { id: "start", title: "Getting started" },
  { id: "monthly", title: "Each month" },
  { id: "budgets", title: "Budgets" },
  { id: "segments", title: "Segments" },
  { id: "moves", title: "Moving money between accounts" },
  { id: "balances", title: "Balances and net worth" },
  { id: "history", title: "What changes past months" },
];

function Section({ id, children }) {
  const { title } = SECTIONS.find((section) => section.id === id);
  return (
    <section
      id={id}
      className="fm-card help-section"
      aria-labelledby={`${id}-heading`}
    >
      <h2 id={`${id}-heading`} className="h5">
        {title}
      </h2>
      {children}
    </section>
  );
}

// How to use the app. Other screens link to a section with /help#budgets and so on. Keep it in
// step with docs/finance-rules.md and the wording on the screens it describes.
function Help() {
  const { hash } = useLocation();

  useEffect(() => {
    if (hash) document.getElementById(hash.slice(1))?.scrollIntoView?.();
  }, [hash]);

  return (
    <div className="help-page">
      <h1 className="pageTitle">Help</h1>
      <nav className="help-contents" aria-label="Help topics">
        {SECTIONS.map((section) => (
          <Link key={section.id} to={`#${section.id}`}>
            {section.title}
          </Link>
        ))}
      </nav>

      <Section id="start">
        <ol>
          <li>
            <Link to="/accounts/new">Add each account</Link> with its balance
            and the date of that balance.
          </li>
          <li>
            Download a .csv file from your bank and{" "}
            <Link to="/import">import it</Link>. The first file for an account
            asks which column is which, then remembers.
          </li>
          <li>
            <Link to="/transactions">Choose a segment</Link> for each payment,
            such as Supermarket or Bills.
          </li>
          <li>
            <Link to="/budgets">Set your budgets</Link>. The average of your
            last 3 months is shown beside each one as a guide.
          </li>
        </ol>
      </Section>

      <Section id="monthly">
        <ol>
          <li>
            Import a new file for each account. Payments you already have
            aren&apos;t added twice, so the dates can overlap.
          </li>
          <li>
            Give any payments listed as “to categorise” a segment. It&apos;s
            also used for that payee&apos;s other uncategorised payments, and
            remembered for new ones. You can change what it remembers in{" "}
            <Link to="/payee-rules">Payee rules</Link>.
          </li>
          <li>
            Check any moves the app wasn&apos;t sure about at the top of{" "}
            <Link to="/transactions">Transactions</Link>.
          </li>
          <li>
            Update the balance of accounts you don&apos;t import, such as a
            pension.
          </li>
          <li>
            Check the month on the <Link to="/">Overview</Link>.
          </li>
        </ol>
        <p className="mb-0">
          Dates, payees or amounts wrong after an import? Choose Fix columns
          beside it under Past imports on the{" "}
          <Link to="/import">Import page</Link>. Imported the wrong file
          altogether? Choose Undo instead.
        </p>
      </Section>

      <Section id="budgets">
        <p>
          To set or change budgets, go to Overview and choose{" "}
          <Link to="/budgets">Edit budgets</Link>.
        </p>
        <h3 className="h6">How long does a budget last?</h3>
        <p>
          It repeats every month from the “Starting from” month until you change
          it. You don&apos;t need to set it again each month.
        </p>
        <h3 className="h6">Does changing a budget change past months?</h3>
        <p>
          No. Months before “Starting from” keep the budget they had. For
          example, with £300 for Supermarket from October, changed to £350
          starting from January:
        </p>
        <table className="table help-example">
          <thead>
            <tr>
              <th scope="col">Month</th>
              <th scope="col" className="text-end">
                Budget
              </th>
            </tr>
          </thead>
          <tbody>
            <tr>
              <td>October to December</td>
              <td className="text-end">£300.00</td>
            </tr>
            <tr>
              <td>January onwards</td>
              <td className="text-end">£350.00</td>
            </tr>
          </tbody>
        </table>
        <p>
          “Starting from” is this month unless you change it, and the new amount
          then covers the whole of this month. If you&apos;ve already set a
          different budget for a later month, that one still takes over when the
          month arrives.
        </p>
        <h3 className="h6">Why is my budget higher or lower than I set?</h3>
        <p>
          What you didn&apos;t spend is added to the next month, and what you
          overspent is taken off. The month shows this as “carried over”. The
          switch at the bottom of Set budgets turns it off, for every month
          including past ones.
        </p>
        <h3 className="h6">Yearly budgets</h3>
        <p>
          Choose “a year” for costs such as holidays. A twelfth is set aside
          each month: £1,200 a year is £100 a month.
        </p>
        <h3 className="h6">Stopping a budget</h3>
        <p className="mb-0">
          Clear the amount or enter 0. It stops from the “Starting from” month.
        </p>
      </Section>

      <Section id="segments">
        <p>
          Segments are the categories you sort payments into. Manage them in{" "}
          <Link to="/segments">Settings</Link>, from the ••• menu beside each
          one.
        </p>
        <dl className="mb-0">
          <dt>Merge into…</dt>
          <dd>
            Combines two segments, with their payments, payee rules and budgets.
          </dd>
          <dt>Archive</dt>
          <dd>
            Hides a segment you no longer use but keeps its history. Stop its
            budget first, because an archived segment&apos;s budget carries on
            and isn&apos;t listed on Set budgets.
          </dd>
          <dt>Set aside each month</dt>
          <dd>
            For money you spend in one go, such as bills. It&apos;s left out of
            “Left to spend” so it doesn&apos;t look spare.
          </dd>
          <dt>Change how it counts</dt>
          <dd>
            Whether it counts as spending, income, giving, savings or nothing.
          </dd>
        </dl>
      </Section>

      <Section id="moves">
        <p>
          Money moved between your own accounts isn&apos;t income or spending.
          Each import links the two sides when the amounts match, the dates are
          a few days apart and it&apos;s clearly a move. Less certain ones are
          suggested on Transactions: choose “Link them”. If only one side is
          there, choose “Moved to” or “Moved from” in the payment&apos;s segment
          list.
        </p>
        <p>
          To check everything you&apos;ve already imported, choose Match moves
          on <Link to="/transactions">Transactions</Link>.
        </p>
        <p className="mb-0">
          Money moved into savings, an ISA, investments or a pension counts as
          saved. Moving it back out takes it off.
        </p>
      </Section>

      <Section id="balances">
        <p>
          A balance is the latest one you entered, plus every transaction after
          that date. If it doesn&apos;t match your bank, open the account and
          choose Update balance.
        </p>
        <p>
          Net worth is all your accounts added up, minus loans and card
          balances.
        </p>
        <p className="mb-0">
          An ISA is a Savings or Investments account with “This is an ISA”
          ticked when you add or edit it. Choose its kind: cash, Help to Buy or
          Lifetime for savings, stocks and shares or Lifetime for investments.
          Money moved into it counts towards your ISA allowance, shown on{" "}
          <Link to="/accounts">Accounts</Link> with what went into each ISA.
        </p>
      </Section>

      <Section id="history">
        <p>
          Changing a budget only affects its start month onwards. These changes
          affect past months too:
        </p>
        <ul className="mb-0">
          <li>turning carry-over on or off</li>
          <li>changing how a segment counts</li>
          <li>marking an account as an ISA, or not</li>
          <li>merging segments</li>
          <li>changing the segment or type of an old payment</li>
          <li>importing older payments, or undoing an import</li>
        </ul>
      </Section>
    </div>
  );
}

export default Help;
