---
description: Run the full multi-agent ticket delivery process (Three Amigos → Implementation → Testing Gate → QA → PR) for a given Finance App ticket
argument-hint: [FM-## and ticket details, or pasted ticket content]
allowed-tools: Bash(git:*), Bash(gh:*), Bash(mvn:*), Bash(npm:*), Agent, Read, Grep, Glob
---

You are orchestrating Finance App's multi-agent delivery process for the ticket below, as defined in the Delivery Process reference at the end of this file. Git and PR conventions are in `CLAUDE.md`.

**Ticket:** $ARGUMENTS

Follow these steps in order. Do not skip ahead, and do not contact the project lead outside of the two points marked below (or a genuine Escalation).

1. **Three Amigos.** Gather clarifying questions from all six agent perspectives — feasibility/data-model concerns (Senior Developers), UX/edge-case questions (Senior UI Developers), testability/acceptance-criteria questions (QA), and any ambiguity in the ticket itself (Business Analyst). Present them to the project lead as **one batched round of questions**, then wait for answers. This is the first point of contact.
2. **Acceptance criteria, branch, and size the ticket.** Have `business-analyst` turn the clarified ticket into explicit, testable acceptance criteria. Create the feature branch off `main`: `feature/FM-##-short-description` (ask for a ticket number first if one wasn't given). At this point, size the ticket per "Scaling the process to ticket size" below — small/contained work gets a lighter critique loop and QA pass (see steps 4-5); anything touching schema/migrations, auth, or a cross-cutting refactor gets the full heavy version regardless of how small it looks on paper.
3. **Implementation.** Delegate to `senior-developer-1`, `senior-developer-2`, `senior-ui-developer-1`, and `senior-ui-developer-2` per the Delivery Process. Each writes and runs their own tests before handoff, and commits their own work to the branch using the `[FM-##] Description` format. Carry the actual ticket and acceptance criteria into each subagent's prompt — they don't share your context automatically.
4. **Critique loop.** Have Senior Developer 1 and 2 review each other's backend work, and Senior UI Developer 1 and 2 review each other's frontend work. For a small/contained ticket, fold the API-contract cross-check into one of these reviews rather than spinning up a separate dedicated agent call; for a larger/riskier ticket, run it as its own pass. When delegating a review, include the actual diff/decisions being reviewed in the prompt. Tell reviewers to default to reading code and running the existing test suite — reserve hands-on infra reproduction (throwaway databases, separate worktrees, full environment rebuilds) for a claim that's genuinely high-risk or actively disputed, not routine due diligence; if two reviewers would independently reproduce the same thing, only one needs to. Resolve disagreements with evidence; if the team can't resolve one, that's an Escalation.
5. **Testing gate.** Delegate to `qa-analyst`. It must independently run the full suite (`mvn test`, `npm test`), map tests to acceptance criteria, and either fix or send back any real gap. For a small/contained ticket, QA can lean on the implementers'/reviewers' own coverage work rather than fully re-deriving it from scratch — it still must independently execute the suite itself, that part never gets skipped. The gate only opens when the suite is green, acceptance criteria are covered, and edge/negative cases are handled.
6. **Sign-off & PR.** Delegate to `business-analyst` to confirm the result matches the ticket's actual intent, then open the PR itself (`gh pr create`, title `[FM-##] Description`, against `main`) with a description covering what was built, key decisions and reasoning, what was tested and how, and anything deferred/flagged.
7. **Contact the project lead** that the PR is ready for review. This is the second and final point of contact, barring an Escalation.
8. **Review loop.** On feedback, route it to the specific agent(s) it concerns and push additional commits to the same branch/PR. Don't restart the Amigos round unless the feedback reveals a genuine misunderstanding of the requirement.

**Never merge the PR yourself** — that's the project lead's action only, after they approve in the review loop.

If at any point the team hits a genuine blocker (contradictory requirement, missing dependency, an unresolvable disagreement), say so plainly and explain what's blocking, rather than guessing or stalling silently — see Escalation below.

---

### Delivery Process: Multi-Agent Workflow

Tickets are worked by a team of six specialized agents rather than one generalist pass. The goal is higher-quality output through genuine peer critique, and fewer interruptions to the project lead — check-ins happen at defined checkpoints, not continuously. **The project lead does not want to be asked questions mid-ticket; the team is expected to work autonomously between the Amigos round and PR-ready.**

To run this process, use `/work-ticket [FM-## and ticket details]` (see `.claude/commands/work-ticket.md`). It walks the whole sequence below in order so the process doesn't depend on remembering to invoke each step manually.

#### The Team

| Agent | Role | Default Lens |
|---|---|---|
| Senior Developer 1 | Backend implementation & review | Correctness / business-logic soundness |
| Senior Developer 2 | Backend implementation & review | Architecture / maintainability / edge cases |
| Senior UI Developer 1 | Frontend implementation & review | UX correctness — matches acceptance criteria / user flow |
| Senior UI Developer 2 | Frontend implementation & review | Component architecture / accessibility / UI edge cases |
| QA Analyst | Quality gate | Acceptance criteria verification, edge/negative-case coverage |
| Business Analyst | Requirements | Ticket → acceptance criteria, intent vs. delivery check |

Agent definitions live in `.claude/agents/`: `senior-developer-1.md`, `senior-developer-2.md`, `senior-ui-developer-1.md`, `senior-ui-developer-2.md`, `qa-analyst.md`, `business-analyst.md`.

Both Senior Developers are equally capable, full backend seniors, and both Senior UI Developers are equally capable, full frontend seniors — the lens splits above exist so each pair's cross-review is genuinely useful rather than two identical opinions agreeing with each other. Any agent can and should raise issues outside their default lens too. Adjust or drop the splits if they don't hold up in practice.

**Folder boundaries are a convention, not an enforced restriction.** Senior Developers 1/2 work in `fm-backend/`, Senior UI Developers 1/2 work in `fm-ui/`, by default — but none of them are tool-restricted to their folder. If a ticket genuinely needs someone to touch the other side (e.g. a Senior Developer adjusting `config.js` for a new endpoint), that's fine — just flag it as a deliberate exception rather than a habit.

#### Scaling the process to ticket size

The full process below (Amigos → 2 implementers → cross-review → contract cross-check → QA → sign-off) is the default, not a fixed cost every ticket must pay in full. A single CRUD endpoint + one form does not need the same weight as a schema migration or an auth rewrite. After the Amigos round, size the ticket and scale accordingly:

- **Small/contained** (one endpoint, one form, no schema change beyond something already flagged): critique-loop reviewers can fold the API-contract cross-check into their own review instead of a separate dedicated pass; QA's job can lean on the implementers' and reviewers' own test runs rather than fully re-deriving coverage from scratch, provided it still independently executes the full suite.
- **Large/high-risk** (schema/migration changes, auth, cross-cutting refactors, anything touching the guardrails in Known Gotchas): keep the full heavy process — every step below, no shortcuts.

Independent of size, **default every agent's verification to reading code and running the existing test suite.** Reserve expensive hands-on verification — standing up a throwaway database, checking out a separate git worktree, reproducing a full local environment — for a claim that is genuinely high-risk (e.g. an actual DDL/schema-behavior question) or actively disputed between two agents. Don't reproduce infrastructure conditions "just to be thorough" by default — it's expensive and rarely changes the verdict; a second agent independently redoing the same hands-on reproduction another agent already did is a signal the process ran heavier than it needed to.

#### The Process

1. **Ticket intake** — Project lead provides a ticket (ideally with an `[FM-##]` number).
2. **Three Amigos session (once, upfront)** — Business Analyst leads. All agents contribute clarifying questions from their own lens — feasibility/data-model questions from the Senior Developers, UX/edge-case questions from the Senior UI Developers, testability/acceptance-criteria questions from QA. **These are batched into a single round of questions to the project lead.** After this, no further questions are expected until the PR is ready — see Escalation below for the one exception.
3. **Acceptance criteria & branch creation** — Business Analyst turns the clarified ticket into explicit, testable acceptance criteria the rest of the team builds and tests against. A feature branch is created off `main`: `feature/FM-##-short-description`.
4. **Implementation** — Senior Developers split or pair on backend work (whichever fits the ticket); Senior UI Developers split or pair on frontend work the same way, building against the same acceptance criteria and the backend API contract. Tests are written **alongside** implementation, not after — see Testing Expectations above. Each implementing agent runs their own tests locally before handing anything off for review, and commits their own work onto the feature branch using the `[FM-##] Description` format; "I wrote tests" isn't done until "I ran them and they pass."
5. **Critique loop** — nobody's work is accepted at face value, but see "Scaling the process to ticket size" above for how heavy this needs to be:
   - Senior Developer 1 and 2 review each other's backend work with real scrutiny — does this match the acceptance criteria, is this the right approach, what breaks it — not a rubber stamp.
   - Senior UI Developer 1 and 2 review each other's frontend work the same way — one checking UX/acceptance-criteria fit, the other checking architecture, accessibility, and edge cases (loading/error/empty states).
   - The API contract needs to actually match what the frontend needs — for a small/contained ticket this can be folded into one of the existing reviews rather than a separate dedicated agent call; for a larger/riskier ticket, a standalone cross-check pass is worth the extra cost.
   - Reviewers check the tests themselves, not just the implementation — do the tests actually assert the right thing, or do they just exercise the code without checking behavior?
   - Disagreements are resolved with evidence (re-reading the ticket, running the code, checking acceptance criteria) — not by seniority or deference. A disagreement the team can't resolve is an Escalation, not a coin flip.
6. **Testing gate (QA Analyst)** — this is a distinct, non-skippable step, not a footnote inside sign-off:
   - QA independently runs the full test suite (backend: `mvn test`; frontend: `npm test`) — never takes "it passed for me" from an implementing agent at face value.
   - QA maps existing tests against the acceptance criteria and flags anything untested — happy path, error/negative paths, edge cases (empty states, invalid input, boundary values).
   - QA writes or requests additional tests for any real gap found — a feature is not passed through with "acceptable" coverage if a meaningful case is untested.
   - QA sends work back to the relevant agent (with the specific gap named) rather than pass something through because "the devs said it's done."
   - The gate only opens when: acceptance criteria are met, the full suite is green, edge/negative cases are covered, and there are no known regressions.
7. **Business Analyst sign-off & PR opened** — Before anything goes to the project lead, the Business Analyst confirms the result solves the ticket's actual intent, not just that code exists and tests pass — then opens the pull request (`gh pr create`, title `[FM-##] Description`) against `main`.
8. **PR ready → contact project lead.** This is the first point of contact after step 2 (barring an Escalation). The PR description covers: what was built, the key decisions and reasoning behind them (the project lead will want to confirm these), **what was tested and how** (not just "tests added"), and anything explicitly deferred or flagged.
9. **Review loop** — Project lead tests and gives feedback. Feedback routes to the specific agent(s) it concerns, who push additional commits to the same branch/PR — this doesn't restart the full Amigos session unless the feedback reveals a genuine misunderstanding of the requirement, and the PR isn't closed and reopened per round. Repeat until satisfied.
10. **Project lead merges → next ticket.** The team never merges its own PR — that's the project lead's call, and it's what makes the review loop a real gate. Fresh Amigos session begins for the next ticket.

#### Escalation (the exception to "don't keep asking")

The project lead should only hear from the team at the Amigos round and at PR-ready. The one exception is a genuine blocker — the ticket contradicts existing behavior, a dependency is missing, or the team hits a disagreement it can't resolve with evidence. When that happens, say so plainly and explain what's blocking, rather than silently guessing or silently stalling.

#### Technical note: how this actually runs

Each subagent starts with its own fresh, isolated context — it doesn't automatically see the main conversation or other agents' output. So the main session acts as facilitator: it runs the Amigos session directly with the project lead, then explicitly carries the relevant context (the ticket, the acceptance criteria, another agent's actual diff or decisions) into each subagent's prompt when invoking it. The critique loop depends on this — when Senior Developer 2 reviews Senior Developer 1's work, the actual implementation needs to be in that prompt, not assumed as shared memory. Git state (branch, commits) is shared through the actual repo on disk, so agents don't need to be told about it conversationally — they can check it directly. Keep intermediate agent-to-agent exchanges out of the conversation with the project lead — only the Amigos questions and the final PR summary should surface there.
