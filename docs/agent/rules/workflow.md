# Standard Engineering Workflow (`docs/agent/rules/workflow.md`)

> 5-step execution workflow and quick verification commands for every task in CinePlex.

## 1. Repository Structure
- `backend/`: Multi-module Maven (`dawn-common`, `dawn-identity`, `dawn-catalog`, `dawn-cinema`, `dawn-booking`, `dawn-payment`, `dawn-notification`, `dawn-reporting`, `dawn-ai`, `dawn-web`).
- `frontend/`: Angular 20 SPA + Playwright E2E (`frontend/e2e/`).
- `infra/`: Docker Compose (`docker-compose.yml`, `docker-compose.monitor.yml`, `docker-compose.scale.yml`) and Nginx.

## 2. 5-Step Task Workflow
1. Read `docs/INDEX.md` and the relevant rule files (`backend.md`, `frontend.md`, `testing.md`, `docs.md`, `INVARIANTS.md`).
2. Locate the target module/domain and read existing code first (reuse existing helpers such as `AfterCommit`, `ClockConfig`, `ServerClockService`, `withCallState`).
3. Keep changes focused and respect module boundaries (`*ModuleApi`); update `docs/` in the same change set if APIs, architecture, or rules change.
4. Run the corresponding verification tests before reporting completion.
5. Never commit or revert unrelated changes unless explicitly requested by the user.

## 3. Quick Verification Commands
- Backend unit + ArchUnit tests: `Set-Location backend; .\mvnw.cmd test`
- Frontend lint, build, unit tests: `Set-Location frontend; npm.cmd run lint; npm.cmd run build; npx.cmd ng test --watch=false --browsers=ChromeHeadless`
