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
- **Read-only archive branches**: `backend-V0`..`backend-V4` preserve historical architecture milestones; do not commit to or delete them.

### 4.2. Merge, Tagging & Hygiene Rules
- **Feature/Fix PRs → `develop`**: Use **Squash & Merge** (1 PR = 1 clean Conventional Commit) after `.github/workflows/ci.yml` passes, then delete the source branch.
- **Release PR `develop` → `main`**: Use **Merge Commit (`--no-ff`)** to preserve release history, then create an annotated SemVer tag (`git tag -a vX.Y.Z -m "Release vX.Y.Z"`).
- **Hotfix PR `hotfix/*` → `main`**: **Squash & Merge**, tag patch `vX.Y.(Z+1)`, and immediately merge/cherry-pick back into `develop` so fixes are never lost.
- **Commit messages**: English Conventional Commits (`type(scope): summary`), zero `Co-Authored-By` or AI trailers.
- **Current convergence path**: `feat/modular-monolith` → PR into `develop` (CI green) → Release PR into `main` + tag `v1.0.0`.
