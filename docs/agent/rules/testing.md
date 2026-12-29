# Testing Rules (`backend/` & `frontend/`)

> Mandatory unit, architecture, integration, and E2E testing requirements for all code changes.

## 1. Backend
- **Unit tests**: Use `@ExtendWith(MockitoExtension.class)` with constructor injection; inject a fixed `Clock` for any time-dependent test.
- **Architecture tests**: `ModularArchitectureTest` (`dawn-web`) must always pass — it enforces module boundaries, bans `@Transactional` in Controllers, bans `@Autowired` field injection, and restricts `@Scheduled` placement.
- **Test Integrity**: Never lower assertions, loosen mocks, or add `@Disabled`/`test.skip` to force a green build; fix the root cause or update tests only for intentional spec changes. Run targeted classes/methods (`-q`) first to keep output concise.
- **Default test run**: `Set-Location backend; .\mvnw.cmd test` (fast unit + ArchUnit run; run `-Pintegration` separately when modifying DB/Redis/RabbitMQ flows).

## 2. Frontend
- Co-locate unit tests next to source files (`*.spec.ts`) and run headless: `npx.cmd ng test --watch=false --browsers=ChromeHeadless`.
- Playwright E2E tests live in `frontend/e2e/` (`npx.cmd playwright test`). Whenever UI labels or routes change, update the affected E2E selectors in the same commit.

## 3. Definition of Done for a Change
- Backend compiles cleanly and `.\mvnw.cmd test` passes 100%.
- When touching DB/Redis/Lua/retention/hot queries: also run `.\mvnw.cmd test-compile failsafe:integration-test failsafe:verify -Pintegration -pl dawn-web`.
- When touching Frontend: `npm.cmd run lint`, `npm.cmd run build`, and `npx.cmd ng test --watch=false --browsers=ChromeHeadless` all pass.
- Full strategy and invariant matrix (`I1`–`I4`, groups A–F): see [testing-strategy.md](../../testing/testing-strategy.md).

## 4. Performance & Release Verification Gates
- Always verify backend changes with `.\mvnw.cmd clean install -pl dawn-web -am` (plus `.\mvnw.cmd checkstyle:check -pl dawn-web -am`) after stopping any running backend JAR daemon.
- Always verify frontend changes with `npx.cmd tsc --noEmit`, `npm.cmd run lint`, `npm.cmd run build`, and `npx.cmd ng test --watch=false --browsers=ChromeHeadless`.
- Verify live endpoints via `infra/scripts/smoke-test.sh` and k6 suites (`seat-hold-race.js`, `soak-and-race.js`, `sse-fanout-load.js`).
- Never mark a Master Plan phase `[x] Complete` until all listed gates actually pass in terminal output, and never commit UI changes without visual approval on Light & Dark mode Playwright screenshots.
