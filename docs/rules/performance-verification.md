# Performance & Verification Rules

- Always verify backend changes with `.\mvnw.cmd clean install -pl dawn-web -am` (plus `.\mvnw.cmd checkstyle:check -pl dawn-web -am`) after stopping any running backend JAR daemon.
- Always verify frontend changes with `npx.cmd tsc --noEmit`, `npm.cmd run lint`, `npm.cmd run build`, and `npx.cmd ng test --watch=false --browsers=ChromeHeadless`.
- Verify live endpoints via `infra/scripts/smoke-test.ps1` and k6 suites (`seat_hold_storm.js`, `soak_and_race.js`, `sse_fanout_load.js`).
- Never mark a Master Plan phase `[x] Complete` until all listed gates actually pass in terminal output.
- Never commit without visual approval on Light & Dark mode Playwright screenshots.
