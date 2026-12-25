import { useState } from "react";
import UploadFile from "../components/UploadFile";
import PastImports from "../components/PastImports";
import "./Import.css";

// Import a bank file, see what was added, and manage past imports, on one page.
function Import() {
  const [refreshKey, setRefreshKey] = useState(0);

  return (
    <div className="import-page">
      <h1 className="pageTitle">Import a file</h1>
      <section className="import-card">
        <UploadFile onUploaded={() => setRefreshKey((key) => key + 1)} />
      </section>
      <section className="import-card">
        <PastImports refreshKey={refreshKey} />
      </section>
    </div>
  );
}

export default Import;
