import { Nav } from "react-bootstrap";
import { Link, useLocation } from "react-router-dom";

// Month and Year at the top of the Overview. The Tax tab comes with payslips (ticket 16).
function OverviewTabs() {
  const { pathname } = useLocation();
  const onYear = pathname === "/year";

  return (
    <Nav
      variant="tabs"
      className="overview-tabs mb-4"
      as="nav"
      aria-label="Overview"
    >
      <Nav.Item>
        <Nav.Link
          as={Link}
          to="/"
          active={!onYear}
          aria-current={!onYear ? "page" : undefined}
        >
          Month
        </Nav.Link>
      </Nav.Item>
      <Nav.Item>
        <Nav.Link
          as={Link}
          to="/year"
          active={onYear}
          aria-current={onYear ? "page" : undefined}
        >
          Year
        </Nav.Link>
      </Nav.Item>
    </Nav>
  );
}

export default OverviewTabs;
