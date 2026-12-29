# Security & SRE Invariants (`docs/security/INVARIANTS.md`)

> Non-negotiable Day-0 security, concurrency, reliability, and audit invariants (`I1`–`I4`) enforced across all CinePlex changes.

1. **`I1` — Auth, Crypto, MFA, Kill-Switch & Upload**:
   - `app.security.enabled=false` is permitted **only** under `local` / `dev` / `test` profiles; any other profile must fail fast at startup (`SecurityPolicy`).
   - JWTs are signed with **RS256** via `DatabaseJwkSource`, private keys are AES-256-GCM encrypted via `SecretEnvelope`, public keys are exposed at `GET /.well-known/jwks.json`, and `iss`/`aud` claims are validated.
   - `TokenRevocationService` (`auth:revoked:sub:{userId}`) immediately revokes access tokens on user lock, password change, or password reset.
   - TOTP MFA (RFC 6238) + SHA-256 backup codes: enforced for `ADMIN`/`OWNER` in `prod` (`app.mfa.enforce-admins: true`), optional in `local`/`dev`, opt-in for other roles.
   - Never grant broad `permitAll()` on prefixes containing mutating or private endpoints; open only explicit public routes (`GET /api/v1/notification/subscribe/showtime/**`, `GET /.well-known/jwks.json`, `GET /api/v1/movies/*/reviews`, `GET /api/v1/pricing`, `GET /api/v1/pricing/matrix`, `POST /api/v1/payment/callback/vietqr`).
   - Login must pass through `LoginLockoutService` (**dual Account + IP lockout** via atomic Redis Lua).
   - Every uploaded file must pass magic-byte inspection via `FileSignatureValidator` before optimization (`ImageOptimizer`) and storage via `FileStoragePort`.

2. **`I2` — Double-Submit, Anti-Replay & Race Protection**:
   - Payment creation (`POST /api/v1/payment/create`, `@DistributedIdempotent(failClosed = true)` returning `409 CONFLICT` on duplicates and `503 SERVICE_UNAVAILABLE` when Redis fails), seat holds, voucher redemptions, and counter sales must enforce atomic deduplication (`VelocityGuard` Lua / idempotency) and ownership (`assertOwnedBy`).
   - VietQR webhook (`POST /api/v1/payment/callback/vietqr`) must verify constant-time HMAC-SHA256 signatures, a ±5-minute timestamp window, and a single-use Redis nonce (`vietqr:nonce:*`).
   - Never invoke payment callbacks or external gateways inside a DB `@Transactional` block; use `Outbox` (Claim-then-Publish) + `AfterCommit.run(...)`.

3. **`I3` — Bounds, Timeouts, SSRF & Reliability**:
   - API pagination is hard-capped (`max-page-size: 100`, `@PageSpec`).
   - `ClientIps` trusts `X-Forwarded-For` / `X-Real-IP` only from proxies listed in `app.security.trusted-proxies`.
   - Outbound URLs must pass `SsrfValidator` (blocking loopback, RFC1918, link-local, and `169.254.169.254` metadata endpoints).
   - Redis client timeouts stay low (`2000–3000ms`), and external HTTP calls have explicit timeouts plus Resilience4j `CircuitBreaker` + `Bulkhead` (`vnpay`, `momo`, `vietqr`, `storage`, `mail`, `ai`).
   - SSE connections use a 20s backend heartbeat (`SseHeartbeatJob`) and a 45s frontend watchdog (`ZombieSocketWatchdog`).

4. **`I4` — Audit Integrity, Observability, CSP & Secret Protection**:
   - `audit_log` is append-only (DB triggers block `UPDATE`/`DELETE`) and SHA-256 hash-chained (`prev_hash`, `entry_hash`) via `AuditBatchWriter`; verify integrity via `GET /api/v1/audit-logs/verify`.
   - Nginx enforces CSP whitelists (`infra/nginx/security-headers.conf`) and Spring Security adds `X-Frame-Options: DENY`, `nosniff`, `Referrer-Policy`, `Permissions-Policy`, and HSTS.
   - Never log or expose passwords, JWTs, `vnp_SecureHash`, `secretKey`, or sensitive PII in logs or error responses.
   - Never expose stack traces or DB table/column names in HTTP responses. `application-prod.yml` disables Swagger/OpenAPI and restricts Actuator endpoints (`health`, `info`).
