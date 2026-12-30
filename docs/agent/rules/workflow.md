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

## 4. Git Flow & Release Strategy

CinePlex follows a **2-branch Git Flow** (`main` + `develop`):

```mermaid
flowchart LR
  M["main (prod + vX.Y.Z tags)"] -->|"hotfix/*"| H["hotfix/*"]
  H -->|"Squash & Merge + tag patch"| M
  H -->|"back-merge"| D["develop (integration)"]
  D -->|"feat/*, fix/*, refactor/*, docs/*"| F["short-lived branch"]
  F -->|"PR + CI green -> Squash & Merge"| D
  D -->|"Release PR -> Merge Commit (--no-ff) + tag"| M
```

### 4.1. Branch Roles
- **`main`**: Production-ready branch. Only accepts PRs from `develop` (releases) or `hotfix/*`. Never commit or force-push directly.
- **`develop`**: Primary integration branch. All regular development branches off and merges back here.
- **Short-lived branches**:
  - From `develop`: `feat/<slug>`, `fix/<slug>`, `refactor/<slug>`, `perf/<slug>`, `docs/<slug>`.
  - From `main`: `hotfix/<slug>` (urgent production fixes only).
- **Historical Architecture Milestones (Annotated Tags — `V<n>` Convention)**: Archive completed architectural phases as immutable annotated tags (`V0`..`V6`) so `origin` stays clean with only `main` and `develop`:
  - `V0` (`f9a9a389`, formerly `backend-V0`): Initial backend models & MVP
  - `V1` (`aadf7a06`, formerly `backend-V1`): Authorization & security foundation
  - `V2` (`8b972c64`, formerly `backend-V2`): MyBatis / persistence transition
  - `V3` (`0d662776`, formerly `backend-V3`): RabbitMQ async messaging integration
  - `V4` (`f1c2afd5`, formerly `backend-V4`): Hexagonal & initial SSE service
  - `V5` (`e521cb47`, formerly `feat/update-sse`): SSE upgrade & Java 21 migration prep
  - `V6` / `v1.0.0` (from `feat/modular-monolith` once merged into `develop` → `main`): 10-module Modular Monolith, Angular 20 Zoneless, Dynamic Pricing, POS & AI Insights

### 4.2. Merge, Tagging & Hygiene Rules
- **Feature/Fix PRs → `develop`**: Use **Squash & Merge** (1 PR = 1 clean Conventional Commit) after `.github/workflows/ci.yml` passes, then delete the source branch.
- **Release PR `develop` → `main`**: Use **Merge Commit (`--no-ff`)** to preserve release history, then create an annotated SemVer tag (`git tag -a vX.Y.Z -m "Release vX.Y.Z"`). Release on a regular cadence (weekly or per milestone) so `develop` never drifts months ahead of `main`.
- **Hotfix PR `hotfix/*` → `main`**: **Squash & Merge**, tag patch `vX.Y.(Z+1)`, and back-port via `git cherry-pick <squashed-main-commit>` onto `develop` (never cross-merge after squashing, to avoid duplicate-history conflicts).
- **Commit messages**: English Conventional Commits (`type(scope): summary`), zero `Co-Authored-By` or AI trailers.
- **Current convergence path**: `feat/modular-monolith` → PR into `develop` (CI green) → Release PR into `main` + tag `v1.0.0` (and archive as `V6`).

### 4.3. Archiving Old Branches Safely (Zero Data Loss)
```powershell
# 1. Create an annotated tag pointing to the branch's final commit
git tag -a V0 origin/backend-V0 -m "Milestone V0: Initial backend models & MVP"
# 2. Push the tag to origin and verify it exists remotely
git push origin V0
# 3. Delete the old branch only after the tag is confirmed on origin
git push origin --delete backend-V0
```

### 4.4. GitHub Branch Protection Checklist (`main` & `develop`)
- Require a Pull Request before merging (block direct pushes).
- Require `CinePlex CI` status checks to pass (`backend-test`, `backend-integration`, `frontend-test`, `security-scan`).
- Block force pushes and branch deletions on `main` and `develop`.
- Enable **Automatically delete head branches** in repository settings so merged `feat/*`/`fix/*` branches clean up automatically.
