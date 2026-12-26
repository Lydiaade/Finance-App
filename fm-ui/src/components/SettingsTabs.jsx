import { Nav } from "react-bootstrap";
import { NavLink } from "react-router-dom";

function SettingsTabs() {
  return (
    <Nav
      variant="tabs"
      className="settings-tabs mb-4"
      as="nav"
      aria-label="Settings"
    >
      <Nav.Item>
        <Nav.Link as={NavLink} to="/segments" end>
          Segments
        </Nav.Link>
      </Nav.Item>
      <Nav.Item>
        <Nav.Link as={NavLink} to="/payee-rules">
          Payee rules
        </Nav.Link>
      </Nav.Item>
      <Nav.Item className="d-md-none">
        <Nav.Link as={NavLink} to="/help">
          Help
        </Nav.Link>
      </Nav.Item>
    </Nav>
  );
}

export default SettingsTabs;
