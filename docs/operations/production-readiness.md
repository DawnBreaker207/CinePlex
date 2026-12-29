# Production Readiness Checklist (`docs/operations/production-readiness.md`)

> Pre-launch verification checklist for Single-Brand CinePlex production deployments.

- [ ] Secrets provisioned in runtime env (never committed): `APP_CRYPTO_MASTER_KEY` (32-byte base64), `SPRING_DATASOURCE_PASSWORD`, `REDIS_HOST`, `RABBITMQ_HOST`, `VNPAY_*`, `MOMO_*`, `VIETQR_WEBHOOK_SECRET`, `OPEN_ROUTER_API_KEY`, `TMDB_API_KEY`, `S3_*`.
- [ ] Profile `prod` active (`SPRING_PROFILES_ACTIVE=prod`); confirm `dawn.app.payment.mock-enabled=false`, `app.security.enabled=true`, `app.mfa.enforce-admins=true`, Swagger/OpenAPI disabled.
- [ ] NTP clock synchronization verified (`infra/scripts/check-ntp-sync.sh`) for TOTP MFA, JWT `iat`/`exp`, and the VietQR 5-minute webhook window.
- [ ] Flyway migrations `V1..V18` applied cleanly (`validate-on-migrate: true`).
- [ ] `GET /.well-known/jwks.json` returns the active RS256 public key (no private `d` component).
- [ ] `GET /api/v1/audit-logs/verify` returns `valid: true`.
- [ ] Nginx config passes `nginx -t`, `server_tokens off`, rate limits, and CSP active.
- [ ] Prometheus alert rules loaded (`Resilience4jCircuitBreakerOpen`, `OutboxDeadLetters`, `BulkheadSaturated`, `RedisVelocityFailOpen`, `IdempotencyRedisUnavailable`).
- [ ] Automated DB backup tested end-to-end (`infra/scripts/backup.sh` & `restore.sh`).
