# Finance App — Project Context for AI Coding Assistants

This document gives Claude Code (or any AI coding assistant) the context needed to work on Finance App consistently with its architecture, conventions, and priorities. Read this before making changes.

## Project Overview

**What it is:** A personal finance manager built to replace an Excel-based tracker. It's a solo project by Lydia (project lead + full-stack engineer), built partly to gain full control over personal finance tracking and partly as a vehicle to practice languages/tech not used daily. There's an open door to add more advanced features and possibly monetize it eventually — so code should be written as if it might grow beyond "just for me," not as disposable scratch work.

**Stage:** Active development, currently for personal/local use only (no auth, no public deployment yet).

**Team:** Solo. No other contributors currently.

## Tech Stack & Architecture

### Backend — `fm-backend/`
- **Java 21**, **Spring Boot 3.0.2**, Maven
- **PostgreSQL**, run locally via `docker-compose.yml` (currently uses plaintext dev credentials — fine for local, must change before any real deployment)
- **Spring Data JPA / Hibernate**, with **Flyway** owning the schema: migrations live in `fm-backend/src/main/resources/db/migration`, and Hibernate runs with `ddl-auto: validate`, so the app won't start if a table or column the entities use is missing or has the wrong type (it doesn't check nullability, constraints or indexes; `SchemaMatchesEntitiesTest` does)
- **Layered architecture**, strictly: `controller → service → repository`, with DTOs separated into `dto`, `dto.request`, and `dto.response` packages
- REST API on port 8080. **No authentication/authorization yet** (see Auth & Security below)
- Existing domains: bank accounts, transactions, CSV upload/upload history, segments (budget categories)

### Frontend — `fm-ui/`
- **React 18**, Create React App (`react-scripts`) — **no TypeScript**
- `react-router-dom` v6, `react-bootstrap` + Bootstrap 5 for UI, `recharts` for charts
- Component style: the codebase currently mixes class components (e.g. `App.js`) and functional components. **Both are fine going forward** — don't force a rewrite of existing class components unless a task specifically calls for touching that file
- Backend URL is set in `src/config.js`, currently hardcoded to `http://localhost:8080` — flag this if a task involves deployment or environment configuration

### Domain model & CSV upload flow (backend)

- **Entities** (`dto/`): `BankAccount` is the root — sort code + account number, plus `isMainBankAccount`. `Transaction` belongs to a `BankAccount` and to a `FileUpload` (both `@ManyToOne`, `@JsonIgnore`'d) — every transaction traces back to the upload that created it. `segment` on `Transaction` is a denormalized string (default `"Undefined"`), not a FK to `Segment` — `Segment` is currently just a name lookup. `FileUpload` (table `file_uploads`) records one CSV import: filename, timestamp, success/failure counts, and cascades deletes to its transactions (`orphanRemoval = true`).
- **CSV upload flow**: `UploadController` → `UploadService.saveFile` → `CSVHelper.parseTransactions`. The upload is parsed in memory with Apache Commons CSV (no temp file), and columns are found by header name (`Date`, `Account`, `Amount`, `Memo` required; `Subcategory` optional), so column order doesn't matter. The Barclays `Memo` column holds payee and memo separated by tabs. Both the sort code and account number must match the selected `BankAccount` — any mismatched row rejects the whole file (`IllegalArgumentException` → `422` with a message). Other bad rows are skipped and returned in `skippedRows` with a spreadsheet row number (header = row 1) and reason. `UploadService` then flags likely duplicates — same account, date, amount, payee and memo as an existing transaction, matched by count — and returns them in `duplicates` instead of saving them; `POST /uploads/upload/{id}/transactions` ("Import anyway") saves one. `failedTransactions` counts everything not imported (skipped + duplicates). Don't log transaction data or account numbers.

### Repo structure & workflow
- Monorepo: `fm-backend/` and `fm-ui/` as top-level folders
- Planning happens on a Notion kanban board
- Commit messages and PR titles follow the ticket format: `[FM-##] Description of change` — match the ticket number when one is known; don't invent one if it isn't provided

## Local Dev & Commands

**Backend (`fm-backend/`):**
1. `docker-compose up -d` — starts Postgres (mapped to host port `5332`, db `transaction`, user/pass `lydia`/`password` — dev-only plaintext creds, see Auth & Security)
2. Run `FinanceManagerApplication`, or `./mvnw spring-boot:run` — serves on port `8080`
3. Port conflict: `lsof -i :8080` to find and kill whatever's already bound

Use the `./mvnw` wrapper rather than a global `mvn` install, so the Maven version matches what the project expects.

- Run all tests: `./mvnw test`
- Run a single test class: `./mvnw test -Dtest=TransactionServiceTest`
- Run a single test method: `./mvnw test -Dtest=TransactionServiceTest#getTransactions`
- Quiet runs (less output in the session): `./mvnw -q test -Dtest=ClassName`; frontend: `CI=true npm test -- --watchAll=false src/path/File.test.jsx`
- Build: `./mvnw clean package`

**Frontend (`fm-ui/`):**
- `npm install`, then `npm start` — serves on port `3000`
- Tests: `npm test`
- Build: `npm run build`

## Conventions

- **Backend:** business logic belongs in the service layer, never in controllers. Controllers should stay thin — validate input, delegate to a service, return a response. New endpoints follow the existing shape: DTO(s) → service method → repository method (if new queries are needed) → controller wiring, matching how existing controllers/services/repositories are structured.
- **Frontend:** use `react-bootstrap` components instead of raw HTML/CSS where an equivalent component exists.
- **Readability over cleverness.** Since part of the point of this project is learning, prefer idiomatic, explicit code over dense one-liners or overly abstracted patterns.
- Match existing package/folder conventions when adding new domain objects — don't introduce a new pattern for a single feature.

## Testing Expectations

**Write tests alongside every change — this applies to all new work, not just complex logic.**
- Backend: JUnit 5 (`junit-jupiter`); H2 is available as the test-scope database.
- Frontend: `@testing-library/react` + Jest via `react-scripts test`.
- A feature isn't done until it has reasonable test coverage — don't treat tests as optional cleanup for later.
- **Ownership:** whoever implements a change writes and runs its tests. "I wrote tests" isn't done until "I ran them and they pass."

## Auth & Security (upcoming priority)

There's no authentication in place yet, and this is planned as a near-term addition. Since this handles financial data, treat security as a first-class concern once this work starts, not an afterthought.

No approach has been locked in yet. Recommended default: **Spring Security + JWT**, self-managed — it fits the existing Spring Boot layered architecture well, keeps full control over the auth logic (useful for a project that's also about learning), and avoids a third-party dependency for a currently single-user, self-hosted app. If ease of setup or eventual multi-user/social login becomes a priority, a third-party provider (Auth0, Clerk, Firebase Auth) or OAuth2 is a reasonable alternative worth surfacing — present the tradeoff rather than assuming.

Whatever approach is chosen:
- No hardcoded secrets — use environment variables or Spring profiles
- Plan to move the Postgres credentials out of `docker-compose.yml` and into environment variables once auth work begins
- Don't add auth headers/logic speculatively to unrelated work before this is actually built

## Known Gotchas / Guardrails

- **Schema changes go in a new Flyway migration**, `V<next number>__description.sql`, written for PostgreSQL, alongside the entity change. Never edit a migration that has been merged: Flyway checks each one's checksum and refuses to start if one changes. A new column on a table that has rows must allow nulls or have a default. The H2 test suite builds its schema from the entities (Flyway is off there), so the tests in `fm-backend/src/test/java/com/migration` are what check the migrations, against PostgreSQL in Docker: `SchemaMatchesEntitiesTest` fails if the migrations and the entities describe different columns, nullability, constraints or indexes. They're skipped when Docker isn't running, so run them with Docker up before opening a PR that changes the schema.
- A database with tables but no Flyway history fails to start ("Found non-empty schema(s) ... but no schema history table"), so the app never adopts an unexpected database. A database Hibernate built before Flyway, such as a backup taken before then, is brought up to date by starting the app once with `--spring.flyway.baseline-on-migrate=true --spring.flyway.baseline-version=0`: it's baselined at version 0, and `V1__baseline.sql` adds whatever it lacks without touching existing rows. After that it starts normally. `FlywayUpgradeTest` checks both.
- The hardcoded backend URL in `fm-ui/src/config.js` should move to environment-based config when deployment work starts — flag it rather than silently working around it.
- No auth exists yet — don't assume authenticated requests, tokens, or user context exist in either the frontend or backend unless a task is specifically building that.
- `fm-backend/pom.xml` compiles to **Java 17** (`<java.version>17</java.version>`, passed to the compiler as `<release>`), Spring Boot 3's baseline; it runs on newer JDKs. Java 17 language features are fine, Java 21 ones aren't. Compiling to 21 was tried and fails: Spring Boot 3.0.2 can't read Java 21 class files ("Failed to read candidate component class"). Moving to 21 needs a Spring Boot upgrade to 3.2 or later first.
- **`Transaction.category` and `Transaction.segment` are different concepts, don't conflate them.** `category` is populated only by CSV import (`CSVHelper`, from the CSV's "Subcategory" column) with bank-provided transaction-type text like "Debit"/"Bill Payment" — it has nothing to do with user-facing budget categorization. `segment` (default `"Undefined"`) is the actual budget-categorization field, meant to be populated from the `Segment` lookup table. This was mixed up during FM-23 (a form field meant for "segment" was wired to write into `category` to save backend work) and had to be corrected after the PR was already open — don't repeat that shortcut.
- **Running `mvn`/`./mvnw` locally can regenerate or revert `fm-backend/.mvn/wrapper/`, `mvnw`, and `mvnw.cmd` as a side effect** (observed during FM-23 — an agent's local Maven run silently deleted a just-applied wrapper fix). If your task isn't specifically about the Maven wrapper, leave those files alone and don't stage/commit changes to them as part of an unrelated commit. If `./mvnw` is broken (missing `.mvn/wrapper/maven-wrapper.properties`), regenerate it with `mvn -N wrapper:wrapper -Dmaven=3.9.6` from `fm-backend/`.
- *(This section is intentionally light — update it as specific "Claude got this wrong" moments come up, so guardrails stay grounded in real mistakes rather than speculative ones.)*

## Current Focus

The new design in `docs/Finance App build plan.md` is built: tickets 1 to 14, 17 and 18 are done. Ticket 19 (ISAs that are also savings or investments) is next and gets an independent review, since it changes account types, money rules and the schema. Tickets 15 and 16, the tax work (payslips, then the Tax view), are left until later; ticket 15 gets an independent review when it's built. Each ticket names its screens in `docs/design/`: match their look with the existing React and react-bootstrap components, don't copy the markup. Later, separate from the plan: authentication (see Auth & Security) and deployment prep (the hardcoded backend URL). Flyway migrations are done. Money rules, segment roles, starting segments, accounts, balances and the ISA allowance are in `docs/finance-rules.md`: read it for any task involving money totals. When priority is unclear, infer from the most recent commits/branch or the active Notion ticket, and ask rather than guess if it's genuinely ambiguous.

## How to Deliver Work

Match the process to the task. Keep tests and the project lead's own review on every task; the saving comes from fewer repeated readings of the same code, not from skipping checks.

| Task size | How to run it |
|---|---|
| Small fix (one endpoint, one form, config or docs) | One session, no extra agents; the project lead reviews the changes |
| Medium feature | Agree a short plan, then one session for the backend and another for the frontend |
| Money rules or data model changes (balances, transfers, schema) | As above, plus one independent review before merging |

- Work one task per session, and run only the relevant test class while building; run the full suite once at the end.
- The full six-agent process (Three Amigos, implementers, critique loop, QA gate, BA sign-off) is opt-in: use `/work-ticket` only when asked. Its definition lives in `.claude/commands/work-ticket.md`, with agent definitions in `.claude/agents/`.

### Git & PR Conventions

- **Branch:** one per ticket, off `main`: `feature/FM-##-short-description` (e.g. `feature/FM-23-segment-budgets`), or a descriptive name such as `feature/correct-account-balances` when there's no ticket number. **This is the go-forward convention** — existing branches predate it and don't follow this pattern (e.g. `FM-23_new_transaction`, no `feature/` prefix, underscore instead of hyphens); don't rename them retroactively, just use the new pattern from here on.
- **Commits:** `[FM-##] Description of change` when a ticket number is known; otherwise a plain description.
- **PR:** opened once, only when the work is complete and the full suite is green. Title matches the commit format.
- **Merging is exclusively the project lead's action.** Claude creates the branch, commits, and opens the PR — it never merges it, and never pushes directly to `main`.
- If review feedback requires changes, push additional commits to the same branch/PR rather than closing and reopening.

## How Claude Should Work Here

1. Match the existing architecture and conventions above rather than introducing new patterns for a single feature.
2. Always include tests with new work.
3. Reference the `[FM-##]` ticket format in commit messages/PR titles when a ticket number is known.
4. Flag (don't silently fix or silently ignore) anything that touches: DDL/migrations, the hardcoded backend URL, or security-sensitive areas — these are known transition points for this project.
5. Be conservative about introducing third-party services/libraries that would involve sharing financial data externally — this is personal financial data, so default to self-hosted/self-managed solutions unless asked otherwise.
6. When something in this document is out of date (stack, priorities, gotchas), say so rather than quietly working around the mismatch — this file should evolve with the project.
7. Size the process to the task as described in How to Deliver Work above; don't spawn the agent team unless asked.

---
*Update this document as the project evolves — especially "Known Gotchas" and "Current Focus", which are most likely to go stale.*
