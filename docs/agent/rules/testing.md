# Testing Rules (`backend/` & `frontend/`)

> Mandatory unit, architecture, integration, and E2E testing requirements for all code changes.

## 1. Backend
- **Unit tests**: Use `@ExtendWith(MockitoExtension.class)` with constructor injection; inject a fixed `Clock` for any time-dependent test.
- **Architecture tests**: `ModularArchitectureTest` (`dawn-web`) must always pass — it enforces module boundaries, bans `@Transactional` in Controllers, bans `@Autowired` field injection, and restricts `@Scheduled` placement.
- **Default test run**: `Set-Location backend; .\mvnw.cmd test` (fast unit + ArchUnit run; run `-Pintegration` separately when modifying DB/Redis/RabbitMQ flows).

## 2. Frontend
- Co-locate unit tests next to source files (`*.spec.ts`) and run headless: `npx.cmd ng test --watch=false --browsers=ChromeHeadless`.
- Playwright E2E tests live in `frontend/e2e/` (`npx.cmd playwright test`).

## 3. Definition of Done for a Change
- Backend compiles cleanly and `.\mvnw.cmd test` passes 100%.
- When touching DB/Redis/Lua/retention/hot queries: also run `.\mvnw.cmd test-compile failsafe:integration-test failsafe:verify -Pintegration -pl dawn-web`.
- When touching Frontend: `npm.cmd run lint`, `npm.cmd run build`, and `npx.cmd ng test --watch=false --browsers=ChromeHeadless` all pass.
- Full strategy and invariant matrix (`I1`–`I4`, groups A–F): see [testing-strategy.md](../../testing/testing-strategy.md).
