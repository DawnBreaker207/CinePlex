# CinePlex — Rules for AI Agents & Developers

> Read `docs/architecture/overview.md` first for the high-level architecture, then follow every mandatory rule below.

## Active Tech Stack

| Layer | Tech |
| --- | --- |
| Backend | Spring Boot 3.5.3 · Java 21 · 10 Maven Modules (`dawn-*`) · MySQL + Flyway |
| Cache & Async | Redis (seat soft-hold, lockout, velocity) · RabbitMQ + Outbox (`ProcessedEvent`) |
| AI | LangChain4j (`dawn-ai`) |
| Frontend | Angular 20 (Zoneless) · NgRx Signals (`signalStore` + `withCallState`, NgRx Classic Store removed) · `ng-zorro-antd` · Tailwind v4 · `@ngx-translate` |
| Observability | Prometheus + Grafana + Tempo (Tracing) + Loki + Promtail |

## Task-Specific Rules — Read Before Working

| Task Type | Read |
| --- | --- |
| Any task modifying code or docs | `docs/agent/rules/workflow.md` |
| Creating, editing, or deleting docs in `docs/` | `docs/agent/rules/docs.md` & `docs/INDEX.md` |
| Code in `backend/` | `docs/agent/rules/backend.md` |
| Code in `frontend/` | `docs/agent/rules/frontend.md` |
| Writing or running tests (unit, ArchUnit, E2E) | `docs/agent/rules/testing.md` |
| Security, RBAC, payments, SRE | `docs/security/INVARIANTS.md` |
| Upgrades, conflict resolution, or agent handoff | `docs/architecture/master-plan.md` |

## Strictly Forbidden — Backend & Infra

| # | Forbidden | Reason |
| --- | --- | --- |
| 1 | Importing `internal/` or `service.impl/` of another module | Cross-module communication only via `*ModuleApi` or `dawn-common` — enforced by `ModularArchitectureTest` |
| 2 | Putting `@Transactional` or injecting `Repository`/`*ServiceImpl` in Controllers | Controllers only map HTTP DTOs to Service interfaces |
| 3 | Using `@Autowired` field injection | Use constructor injection (`@RequiredArgsConstructor`) |
| 4 | Placing `@Scheduled` outside `*Job` / `*Scheduler` / `*Publisher` classes | Keeps background job boundaries explicit |
| 5 | Setting `hibernate.ddl-auto` to anything other than `none` or disabling `flyway.validate-on-migrate` | All schema changes must go through Flyway migrations `V*__*.sql` |
| 6 | Putting demo seed SQL into default `db/migration/` | Demo seeds belong in `db/seed/` and load only under the `local` profile |
| 7 | Calling payment gateways / AI / external HTTP inside DB `@Transactional` | Keep transactions short to avoid holding locks and connection pools |
| 8 | Emitting SSE / RabbitMQ / cache evictions before DB commit | Wrap post-commit side effects in `AfterCommit.run(...)` |
| 9 | Using inline FQCNs (`java.math.BigDecimal`, `com.dawn...`) inside class bodies | Always declare top-level `import`s; keep class bodies clean |
| 10 | Using `@Data` on JPA `@Entity` classes | Lazy collection `equals`/`hashCode` triggers `StackOverflowError`; use `@Getter`/`@Setter` with `id`-safe equality |
| 11 | Using `@SuppressWarnings`, `CHECKSTYLE:OFF`, or `NOSONAR` to silence checks | Fix root-cause type, architecture, or lint issues instead of suppressing rules |
| 12 | Growing a God Service (> ~400 LOC or > 7 dependencies) | Split into `*QueryService`, pure `*Policy`, or thin `*Scheduler`/`*Job` |
| 13 | Returning JPA Entities directly from Controllers or writing `SELECT *` | Use explicit Request/Response DTOs and column projections (anti-Mass-Assignment & leak guard) |
| 14 | Scattering `@Value` for new config groups or calling external HTTP without timeouts | Prefer `@ConfigurationProperties` `record` + `@Validated`; always configure `connectTimeout` + `readTimeout` |

## Strictly Forbidden — Frontend & AI (`dawn-ai`)

| # | Forbidden | Reason |
| --- | --- | --- |
| 1 | Using role `MODERATOR` or hardcoding only `ROLE_ADMIN` | Align the 5 roles `USER \| STAFF \| MANAGER \| ADMIN \| OWNER` with `roleGuard` |
| 2 | Committing TMDB JWT tokens or secrets into `environment*.ts` | Call TMDB via the Backend Proxy `/api/v1/movie/tmdb/**` |
| 3 | Leaving stray `console.log`/`error` in services or using `via.placeholder.com` | Keep console clean; fall back to `/assets/images/placeholder-poster.svg` |
| 4 | Adding mutating tools (cancel ticket, refund, approve review) to AI Chat | `dawn-ai` is strictly **Read-Only**; wrap untrusted text in `<untrusted_data>` |
| 5 | Using `eslint-disable*`, `@ts-ignore`, `@ts-expect-error`, or `@ts-nocheck` | Fix the underlying type/lint issue cleanly; never disable rules to force a pass |
| 6 | Writing inline `template:` for non-trivial components or raw `status: string` | Keep `.component.ts` + `.component.html` separate (<= 350–400 LOC `.ts`) and use Union Types + constants |
| 7 | Storing access tokens in `localStorage` or binding user input with `innerHTML` | Keep access tokens in memory (`AuthStore`), refresh tokens in `httpOnly` cookies, and use Angular text binding |

## Backlog, Scope & Commit Hygiene

- **Out-of-scope issues:** Never leave unrelated refactors half-done or pollute `AGENTS.md`; record 1 concise row in `docs/BACKLOG.md`.
- **Clean commits:** Use English Conventional Commits (`type(scope): description`), one feature per commit, with **no** `Co-Authored-By` or AI trailers. Never push without explicit user instruction.
