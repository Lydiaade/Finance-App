import { Link, useLocation } from "react-router-dom";

const SECTIONS = [
  {
    label: "Overview",
    to: "/",
    matches: (path) =>
      path === "/" ||
      path === "/month" ||
      path === "/year" ||
      path === "/budgets",
  },
  {
    label: "Transactions",
    to: "/transactions",
    matches: (path) =>
      [
        "/transactions",
        "/addTransaction",
        "/import",
        "/uploadTransactions",
      ].includes(path) || path.startsWith("/uploadHistory"),
  },
  {
    label: "Accounts",
    to: "/accounts",
    matches: (path) =>
      path.startsWith("/accounts") ||
      path === "/account" ||
      /^\/\d+\/(transactions|edit)$/.test(path),
  },
  {
    label: "Settings",
    to: "/segments",
    matches: (path) => path.startsWith("/segments") || path === "/payee-rules",
  },
  {
    label: "Help",
    to: "/help",
    matches: (path) => path === "/help",
    // The bottom bar has no room for a fifth item; on phones Help is a Settings tab.
    desktopOnly: true,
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
            className={`app-nav-link${active ? " active" : ""}${
              section.desktopOnly ? " d-none d-md-block" : ""
            }`}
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
