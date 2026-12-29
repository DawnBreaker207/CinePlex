# CinePlex — Documentation Index (`docs/INDEX.md`)

> Central lookup entry point separating AI Agent behavioral instructions (`docs/agent/`) from Human & System reference documentation (`docs/`). Every file follows [docs.md](./agent/rules/docs.md).

## Part A — For AI Agents (`docs/agent/`)

Behavioral guardrails, forbidden patterns, and execution rules for AI agents and developers:

| Document | Audience | Summary |
| --- | --- | --- |
| [AGENTS.md](./agent/AGENTS.md) | AI & Developer | Active stack, mandatory rules table, and strictly forbidden actions |
| [workflow.md](./agent/rules/workflow.md) | AI & Developer | 5-step engineering workflow, repo layout, and quick check commands |
| [backend.md](./agent/rules/backend.md) | Backend | Modular Monolith, `*ModuleApi`, Flyway, Outbox, `AfterCommit`, `Clock` |
| [frontend.md](./agent/rules/frontend.md) | Frontend | Angular 20 Zoneless, SignalStore + `withCallState()`, SSE resilience |
| [design.md](./agent/rules/design.md) | Frontend, Design | Modern Cinema Crimson UI rules (palette, typography, anti box-soup) |
| [testing.md](./agent/rules/testing.md) | QA & Developer | Unit tests, ArchUnit (`ModularArchitectureTest`), OpenAPI, E2E |
| [performance-verification.md](./agent/rules/performance-verification.md) | Backend, SRE | Performance verification gates and regression prevention |
| [docs.md](./agent/rules/docs.md) | Owner, AI | 5 anti-rot documentation rules and traceability IDs (`UC-xx`, `BR-xx`, `I1`–`I4`) |

> Shared mandatory invariants for both AI Agents and Humans: [INVARIANTS.md](./security/INVARIANTS.md).

## Part B — Human & System Reference (`docs/`)

### 1. Onboarding, Business & Design (`docs/ONBOARDING.md`, `docs/business/`, `docs/design/`)

| Document | Audience | Summary |
| --- | --- | --- |
| [ONBOARDING.md](./ONBOARDING.md) | New Developer | 15-minute local onboarding guide and quick verification commands |
| [README.md](./business/README.md) | Owner, AI | Business spec entry point, reading order, actors, glossary & deferred backlog (`BL-08`..`BL-14`) |
| [rules.md](./business/rules.md) | Owner, AI | Plain-language business rules registry (`BR-01`..`BR-15`) & domain states |
| [booking-and-payment.md](./business/booking-and-payment.md) | Owner, QA, AI | `UC-05`..`UC-08`: seat map, soft hold, combos, vouchers, online checkout, refunds |
| [box-office-and-operations.md](./business/box-office-and-operations.md) | Operations, QA, AI | `UC-09`, `UC-10`, `UC-15`, `UC-16`: counter sale, check-in, combo pickup, paper collect |
| [catalog-and-pricing.md](./business/catalog-and-pricing.md) | Owner, Manager, AI | `UC-01`..`UC-03`, `UC-11`..`UC-13`, `UC-17`, `UC-18`: catalog, rooms, showtimes, pricing |
| [identity-and-non-functional.md](./business/identity-and-non-functional.md) | Security, SRE, AI | `UC-04`, `UC-14`, `UC-19`, `UC-20`: auth, Decree 13 privacy, reporting, read-only AI, NFRs |
| [ui-spec.md](./design/ui-spec.md) | Frontend, Design | UI specification, design system, and screen flows |
| [design-system.md](./design/design-system.md) | Frontend, Design | Design tokens, Light/Dark Canvas, typography, and layout standards |
| [product-principles.md](./design/product-principles.md) | Product, Design | User personas, brand personality, and UX principles |

### 2. Architecture, Data & ADRs (`docs/architecture/`)

| Document | Audience | Summary |
| --- | --- | --- |
| [overview.md](./architecture/overview.md) | AI, Developer | 10-module Modular Monolith (`dawn-*`), 3-phase booking flow, SSE, infra |
| [master-plan.md](./architecture/master-plan.md) | AI, Tech Lead | 8-phase roadmap (Non-SaaS), P0/P1 conflict tracker, and verification gates |
| [state-machine.md](./architecture/state-machine.md) | AI, Backend | State machines for Reservation, Seat, and Payment |
| [database-schema.md](./architecture/database-schema.md) | Backend, DBA | MySQL schema, table relationships, and canonical enum matrix |
| [adr-001-db-scale-redesign-100m.md](./architecture/adr/adr-001-db-scale-redesign-100m.md) | Backend, DBA | ADR for 10M–100M schema redesign (`V18`), anti-bloat, and Expand-and-Contract |
| [adr-002-long-term-storage-and-archival.md](./architecture/adr/adr-002-long-term-storage-and-archival.md) | Backend, SRE | ADR for 4-tier Hot/Warm/Cold/Backup-PITR archival (5–10 years) and Decree 13 |

### 3. API & Testing (`docs/api/`, `docs/postman/`, `docs/testing/`)

| Document | Audience | Summary |
| --- | --- | --- |
| [endpoints.md](./api/endpoints.md) | Frontend, Backend, QA | REST API `/api/v1/*` reference, RBAC, and idempotency |
| [Collection.json](./postman/Collection.json) | QA, Developer | Postman Collection synchronized with current APIs |
| [Environment.json](./postman/Environment.json) | QA, Developer | Sample Postman Environment |
| [testing-strategy.md](./testing/testing-strategy.md) | QA, Backend, SRE | ISO/IEC/IEEE 29119 testing strategy (Unit, Testcontainers IT, k6, Chaos, Playwright) |

### 4. Operations & Setup (`docs/operations/`)

| Document | Audience | Summary |
| --- | --- | --- |
| [setup.md](./operations/setup.md) | DevOps, Developer | Environment variables, Docker Compose, Flyway `db/seed/`, monitoring, and scripts |
| [dev-accounts.md](./operations/dev-accounts.md) | Developer, QA | Demo seed accounts (`V100`) and local quick-access URLs |
| [migration-cutover-runbook.md](./operations/migration-cutover-runbook.md) | Backend, DBA, SRE | Zero-downtime Flyway Expand-and-Contract cutover and rollback runbook |
| [production-readiness.md](./operations/production-readiness.md) | SRE, Tech Lead | Production readiness checklist |
| [backup-restore-runbook.md](./operations/backup-restore-runbook.md) | SRE, DBA | Backup and restore procedures |
| [incident-response-playbook.md](./operations/incident-response-playbook.md) | SRE, On-call | Operational incident response playbook |
| [scale-10m-100m-benchmark-and-partitioning.md](./operations/scale-10m-100m-benchmark-and-partitioning.md) | Backend, DBA | 3M+ row MySQL benchmarks, keyset cursor, rollup, and partitioning strategy |

### 5. Security & SRE (`docs/security/`)

| Document | Audience | Summary |
| --- | --- | --- |
| [INVARIANTS.md](./security/INVARIANTS.md) | Security, SRE, AI | 4 groups of mandatory security and SRE invariants (`I1`–`I4`) |
| [rbac-pii-matrix.md](./security/rbac-pii-matrix.md) | Security, Backend | RBAC role matrix and PII handling policy |
| [audit-checklist.md](./security/audit-checklist.md) | Security, Tech Lead | Pre-release security and compliance audit checklist |

### 6. Historical Archive (`docs/archive/`)

| Document | Audience | Summary |
| --- | --- | --- |
| [campaign-and-dynamic-pricing-plan.md](./archive/campaign-and-dynamic-pricing-plan.md) | AI, Tech Lead | Completed Campaign & Dynamic Pricing plan (Batches A–D) and reference matrix |
| [technical-debt-audit.md](./archive/technical-debt-audit.md) | Tech Lead, Developer | Read-only technical debt audit snapshot (2026-12-28) |
