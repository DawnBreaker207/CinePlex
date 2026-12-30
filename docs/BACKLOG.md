# CinePlex — Technical & Compliance Backlog (`docs/BACKLOG.md`)

> Single source of truth for out-of-scope bugs, technical debt, and rule-compliance items discovered during audits.

| ID | Status | Severity | File:Line | Description | Verification |
| --- | --- | --- | --- | --- | --- |
| `TECH-01` | `[x]` | Medium | `backend/dawn-catalog/.../CampaignArticle.java` | Replace `@Data` on JPA `@Entity` with `@Getter`/`@Setter` and safe `id`-based equality | `.\mvnw.cmd test -pl dawn-catalog` |
| `TECH-02` | `[x]` | Low | `backend/dawn-catalog/.../VoucherServiceImpl.java` | Split `VoucherServiceImpl` (408 LOC) into smaller helper/query collaborator (`<= 350` LOC target) | `.\mvnw.cmd test -pl dawn-catalog` |
| `TECH-03` | `[x]` | Low | `backend/**/src/main/java/**/*.java` (22 files) | Replace remaining inline FQCNs in legacy files with top-level `import`s | Regex scan + `.\mvnw.cmd test` |
| `TECH-04` | `[x]` | Low | `backend/**/*.java` (12 occurrences) | Review and remove `@SuppressWarnings` annotations by fixing underlying warnings | Grep `@SuppressWarnings` + `.\mvnw.cmd test` |
| `TECH-05` | `[x]` | Low | `frontend/src/app/features/**` (19 files) | Extract inline `template:` blocks into separate `.component.html` files (e.g. `campaigns`, `pos-combo-tab`, `pos-day-summary-tab`, `vietqr-checkout`) | `npm.cmd run lint && npm.cmd run build` |
| `TECH-06` | `[x]` | Low | `frontend/src/app/features/admin/counter-sale/tabs/pos-tickets-tab.component.ts` | Extract sub-components/helpers from `pos-tickets-tab` (383 LOC) to stay below 350 LOC | `npm.cmd run lint && npm.cmd run build` |
| `TECH-07` | `[x]` | Low | `backend/dawn-cinema/.../PricingController.java` | Audit `TIME` timezone serialization for `pricing_rules.start_time`/`end_time` on `/pricing/matrix` (currently relies on JVM/MySQL TZ parity) | `GET /api/v1/pricing/matrix` + Playwright `/pricing` |
