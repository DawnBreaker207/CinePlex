# CinePlex Frontend

> Angular 20 Zoneless SPA for customer booking and cinema administration; see [../README.md](../README.md) for full repository setup.

## Commands

```bash
npm start                                           # Dev server at http://localhost:4200
npm run lint                                        # ESLint check
npm run build                                       # Production bundle in dist/
npx ng test --watch=false --browsers=ChromeHeadless # Karma / Jasmine unit tests
npx playwright test                                 # Playwright E2E suite
```

## Component Standard (10-Point Checklist)

1. Template contains bindings, `@if`/`@for`, and event handlers only (no business logic or service calls).
2. `ChangeDetectionStrategy.OnPush` on every component.
3. Signal-based `input()` / `output()` / `model()` instead of `@Input` / `@Output` decorators.
4. Zero `any` types.
5. Zero bare `.subscribe()` calls (use `takeUntilDestroyed()` or `rxMethod`).
6. Zero business logic inside components (delegate to `signalStore`, services, or pure helpers).
7. Every event handler is concise (`<= 3` lines: validate -> `store.method()` / `output.emit()`).
8. `ngOnInit` is `<= 2` lines (store initialization / param reading only).
9. Component TypeScript file stays concise (`<= 350` lines).
10. Clear input -> display -> output flow without inspecting store internals.

## References

- [../docs/agent/rules/frontend.md](../docs/agent/rules/frontend.md) — Frontend agent architecture & coding rules
- [../docs/design/design-system.md](../docs/design/design-system.md) — Design tokens, typography, and component specs
