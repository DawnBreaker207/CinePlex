# Standard Engineering Workflow (`docs/agent/rules/workflow.md`)

> 5-step execution workflow and quick verification commands for every task in CinePlex.

## 1. Repository Structure
- `backend/`: Multi-module Maven (`dawn-common`, `dawn-identity`, `dawn-catalog`, `dawn-cinema`, `dawn-booking`, `dawn-payment`, `dawn-notification`, `dawn-reporting`, `dawn-ai`, `dawn-web`).
- `frontend/`: Angular 20 SPA + Playwright E2E (`frontend/e2e/`).
- `infra/`: Docker Compose (`docker-compose.yml`, `docker-compose.monitor.yml`, `docker-compose.scale.yml`) and Nginx.

## 2. 5-Step Task Workflow
1. Read `docs/INDEX.md` and the relevant rule files (`backend.md`, `frontend.md`, `testing.md`, `docs.md`, `INVARIANTS.md`).
2. Locate the target module/domain and read existing code first (reuse existing helpers such as `AfterCommit`, `ClockConfig`, `ServerClockService`, `withCallState`).
3. Confirm scope before non-trivial edits (files to touch, behavior change, side effects). Keep changes focused, respect module boundaries (`*ModuleApi`), and record out-of-scope findings in `docs/BACKLOG.md`. Update `docs/` in the same change set if APIs, architecture, or rules change.
4. Run the corresponding verification tests before reporting completion.
5. Commit cleanly per feature using English Conventional Commits (`type(scope): summary`) with **no** `Co-Authored-By` or AI trailers. Never commit unrelated changes or push unless explicitly requested by the user.

## 3. Quick Verification Commands
- Backend unit + ArchUnit tests: `Set-Location backend; .\mvnw.cmd test`
- Frontend lint, build, unit tests: `Set-Location frontend; npm.cmd run lint; npm.cmd run build; npx.cmd ng test --watch=false --browsers=ChromeHeadless`
