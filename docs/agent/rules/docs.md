# Documentation Rules (`docs/agent/rules/docs.md`)

> Mandatory standards to read before creating, editing, or deleting any file in `docs/`.

## 1. Audience and Document Types

Each file serves **one** primary audience and **one** clear purpose.

| Type | Audience | Answers | Location |
| --- | --- | --- | --- |
| Central Index | Everyone | Where each document lives | `docs/INDEX.md` |
| Governance & Rules | AI & Developer | How to work correctly | `docs/agent/AGENTS.md`, `docs/agent/rules/*` |
| Business | Owner, AI | What the system **does** and its domain rules | `docs/business/*` |
| UI & Design | Frontend, Design | UI specs, design system, product principles | `docs/design/*` |
| Architecture & Data | AI, Developer | How the system is built, ADRs, schema, states | `docs/architecture/*`, `docs/architecture/adr/*` |
| API & Testing | AI, Frontend, QA | Contracts, endpoints, Postman, test strategy | `docs/api/*`, `docs/postman/*`, `docs/testing/*` |
| Operations & Setup | DevOps, Developer | Setup, Docker, env, runbooks, scaling | `docs/operations/*` |
| Security & SRE | Security, SRE, AI | Invariants `I1`–`I4`, RBAC & PII matrix | `docs/security/*` |
| Historical Archive | Tech Lead, AI | Completed plans and historical snapshots | `docs/archive/*` |

- **Language & Format**: All documentation in `docs/` is written in **concise technical English** using `LF` line endings, starting with a clean H1 (`# ...`, no emoji) followed by a 1-line summary blockquote (`> ...`).
- **Business docs** describe behavior in plain English without code, SQL, or class names.
- **Technical docs** may use code, tables, and diagrams, and reference business rules by ID (`BR-xx`, `UC-xx`, `I1`–`I4`) rather than duplicating them.

## 2. Five Anti-Rot Rules

1. **Single Source of Truth**: Write each fact in one place and link to it elsewhere (file + section), never copy-paste.
2. **Reference Docs Describe Current State**: Avoid speculative "will do" or "100% done" phrasing in living reference docs.
3. **Update Docs With Code**: When APIs, states, security rules, or architecture change, update `docs/` in the same change set.
4. **Record Decisions With Dates**: Capture architectural rationale concisely ("Decision X, because Y, dated Z"); mark superseded decisions as replaced rather than deleting history.
5. **Code Is Truth**: If documentation diverges from code, update the documentation to match (or ask the project owner if the code violates business rules).

## 3. Traceability IDs

| ID | Meaning | Defined In |
| --- | --- | --- |
| `UC-xx` | User capability / use case | `docs/business/user-story.md` |
| `BR-xx` | Mandatory business rule | `docs/business/user-story.md` |
| `I1`–`I4` | Security & SRE invariants | `docs/security/INVARIANTS.md` |

- Once assigned, IDs are **immutable and never reused**; mark retired IDs as deprecated.

## 4. Structure of Business Docs

Every file in `docs/business/` follows the same structure:
1. **Goal** (1–2 sentences).
2. **Capabilities (`UC-xx`)**: actor, preconditions, main flow, outcome.
3. **Business Rules (`BR-xx`)**: domain invariants.
4. **Gaps vs Code**: any discrepancy between business intent and implementation.

## 5. Checklist When Editing Docs

- Before deleting or moving content, search for all incoming links and update them.
- Verify zero broken relative links and update `docs/INDEX.md` whenever files are added, renamed, or removed.
- Use the commit prefix `docs(<scope>): ...` for documentation-only commits.
