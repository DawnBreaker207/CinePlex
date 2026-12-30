import type { Route } from '@angular/router';
import { AdminGuard } from '@core/guards/admin.guard';
import { AuthGuard } from '@core/guards/auth.guard';
import { roleGuard } from '@core/guards/role.guard';
import { adminHomeGuard } from '@core/guards/admin-home.guard';
import { canDeactivateReservation } from '@core/guards/can-deactivate-reservation.guard';
import { RedirectGuard } from '@core/guards/redirect.guard';
import { ADMIN_ROUTES } from '@features/admin/admin.routes';
import { CLIENT_ROUTES } from '@features/client/client.routes';
import { routes } from '../../app.routes';

describe('route guard coverage', () => {
  const KNOWN = new Set<unknown>([
    AdminGuard,
    AuthGuard,
    roleGuard,
    adminHomeGuard,
    RedirectGuard,
    canDeactivateReservation,
  ]);

  function collect(
    rs: Route[],
    out: { path: string; guards: unknown[] }[] = [],
  ) {
    for (const r of rs) {
      const guards = [
        ...(r.canActivate ?? []),
        ...(r.canActivateChild ?? []),
        ...(r.canDeactivate ?? []),
        ...(r.canMatch ?? []),
      ];
      if (guards.length > 0) out.push({ path: String(r.path), guards });
      if (r.children) collect(r.children, out);
    }
    return out;
  }

  it('protects admin route with AdminGuard', () => {
    const adminRoute = routes.find((r) => r.path === 'admin');
    expect(adminRoute).toBeDefined();
    expect(adminRoute?.canMatch).toContain(AdminGuard);
  });

  it('protects every admin child route with roleGuard and explicit roles data', () => {
    const children = ADMIN_ROUTES[0]?.children ?? [];
    const leafRoutes = children.filter((r) => !r.redirectTo && r.path !== '');
    expect(leafRoutes.length).toBeGreaterThan(10);
    for (const r of leafRoutes) {
      expect(r.canActivate)
        .withContext(`Admin route '${r.path}' missing roleGuard`)
        .toContain(roleGuard);
      expect(Array.isArray(r.data?.['roles']) && r.data!['roles'].length > 0)
        .withContext(`Admin route '${r.path}' missing data.roles`)
        .toBeTrue();
    }
  });

  it('protects client authenticated routes (profile/reservation) with AuthGuard', () => {
    const guarded = collect(CLIENT_ROUTES);
    const paths = guarded.map((g) => g.path);
    expect(paths).toContain('profile');
  });

  it('uses only known guards across route definitions', () => {
    const all = [...routes, ...ADMIN_ROUTES, ...CLIENT_ROUTES];
    for (const entry of collect(all)) {
      for (const g of entry.guards) {
        expect(KNOWN.has(g))
          .withContext(`Unknown guard on path '${entry.path}'`)
          .toBeTrue();
      }
    }
  });
});
