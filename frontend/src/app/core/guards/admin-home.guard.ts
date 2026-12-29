import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from '@core/auth/auth.service';
import { MANAGER_ROLES } from '@core/constants/enum';
import { map } from 'rxjs';

/**
 * Role-aware landing guard for `/admin`:
 * - Unauthenticated -> `/login?returnUrl=/admin`
 * - MANAGER / ADMIN / OWNER -> `/admin/dashboard`
 * - STAFF -> `/admin/pos` (no false Access Denied toast)
 */
export const adminHomeGuard: CanActivateFn = () => {
  const authService = inject(AuthService);
  const router = inject(Router);

  return authService.ensureAuthenticated().pipe(
    map((ok) => {
      if (!ok) {
        return router.createUrlTree(['/login'], { queryParams: { returnUrl: '/admin' } });
      }
      if (authService.hasAnyRole([...MANAGER_ROLES])) {
        return router.parseUrl('/admin/dashboard');
      }
      return router.parseUrl('/admin/pos');
    }),
  );
};
