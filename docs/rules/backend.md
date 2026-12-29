# Backend Rules (`backend/`)

> Mandatory architecture, transaction, Flyway, and validation standards for the 10-module Maven backend.

## 1. 10-Module Maven Boundaries
- Modules communicate with other modules **only** via `*ModuleApi` interfaces or DTOs/events in `dawn-common`.
- `dawn-common` must not depend on any business module (`dawn-*`).
- All layer and cross-module dependency violations are automatically blocked by `ModularArchitectureTest`.

## 2. Layering & Transactions
- **Controller**: Never use `@Transactional`, never inject `*Repository`, and never inject `*ServiceImpl` (inject only the `*Service` interface).
- **Service**: Use `@Transactional(readOnly = true)` for read methods (`find*`, `get*`, `list*`). Never call external HTTP services (VNPay, MoMo, Cloudinary, OpenRouter) inside `@Transactional`.
- **Side Effects**: All post-commit SSE broadcasts, emails, event publishes, or Redis mutations after a DB write must be wrapped in `AfterCommit.run("...", () -> ...)`.
- **Time**: Inject the `Clock` bean instead of calling static `LocalDateTime.now()` / `Instant.now()`.

## 3. Database & Flyway
- `spring.jpa.open-in-view` must always remain `false`.
- All schema changes go through `backend/dawn-web/src/main/resources/db/migration/schema/V<next>__<name>.sql`.
- `spring.flyway.validate-on-migrate` must always remain `true`. Demo data belongs in `db/seed/` and loads only under the `local` profile.
- Avoid `@Data` on new JPA `@Entity` classes; prefer `@Getter` / `@Setter` with safe `id`-based `equals`/`hashCode`.

## 4. Validation & Bounds
- All paginated APIs are bounded by `spring.data.web.pageable.max-page-size: 100`.
- Use `@ValidTimeWindow` for DTOs containing start/end time pairs (showtimes, vouchers).
