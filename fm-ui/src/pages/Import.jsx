import { useRef, useState } from "react";
import { useSearchParams } from "react-router-dom";
import UploadFile from "../components/UploadFile";
import PastImports from "../components/PastImports";
import "./Import.css";

// Import a bank file, see what was added, and manage past imports, on one page.
function Import() {
  const [refreshKey, setRefreshKey] = useState(0);
  const [searchParams] = useSearchParams();
  // The past import being done again with different columns.
  const [fixing, setFixing] = useState(null);
  const formCard = useRef(null);

  const startFixing = (upload) => {
    setFixing(upload);
    formCard.current?.scrollIntoView?.();
  };

  return (
    <div className="import-page">
      <h1 className="pageTitle">Import a file</h1>
      <section className="import-card" ref={formCard}>
        <UploadFile
          initialAccountId={searchParams.get("account") ?? ""}
          fixing={fixing}
          onFixingEnded={() => setFixing(null)}
          onUploaded={() => setRefreshKey((key) => key + 1)}
        />
      </section>
      <section className="import-card">
        <PastImports refreshKey={refreshKey} onFix={startFixing} />
      </section>
    </div>
  );
}

export default Import;
