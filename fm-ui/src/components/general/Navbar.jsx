import { Link, useLocation } from "react-router-dom";

// Transactions opens past imports until it has its own page (build plan ticket 4).
const SECTIONS = [
  {
    label: "Month",
    to: "/",
    matches: (path) => path === "/" || path === "/month" || path === "/budgets",
  },
  {
    label: "Transactions",
    to: "/uploadHistory",
    matches: (path) =>
      path.startsWith("/uploadHistory") ||
      path === "/uploadTransactions" ||
      path === "/addTransaction",
  },
  {
    label: "Accounts",
    to: "/accounts",
    matches: (path) =>
      path === "/accounts" ||
      path === "/account" ||
      /^\/\d+\/(transactions|edit)$/.test(path),
  },
  {
    label: "Settings",
    to: "/segments",
    matches: (path) => path === "/segments",
  },
];

// One menu: a sidebar on desktop and a bottom bar on phones (see theme.css).
function NavigationBar() {
  const { pathname } = useLocation();

  return (
    <nav className="app-nav" aria-label="Main">
      <Link to="/" className="app-nav-brand">
        Finance Manager
      </Link>
      {SECTIONS.map((section) => {
        const active = section.matches(pathname);
        return (
          <Link
            key={section.label}
            to={section.to}
            className={`app-nav-link${active ? " active" : ""}`}
            aria-current={active ? "page" : undefined}
          >
            {section.label}
          </Link>
        );
      })}
    </nav>
  );
}

export default NavigationBar;
