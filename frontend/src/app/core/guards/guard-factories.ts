import { inject } from '@angular/core';
import { CanActivateFn, CanDeactivateFn, Router } from '@angular/router';
import { AuthService } from '@core/auth/auth.service';
import { map } from 'rxjs';

export interface HasUnsavedChanges {
  hasUnsavedChanges(): boolean;
}

export function requireAuthGuard(redirectTo = '/login'): CanActivateFn {
  return () => {
    const auth = inject(AuthService);
    const router = inject(Router);
    return auth.ensureAuthenticated().pipe(
      map((ok) => (ok ? true : router.parseUrl(redirectTo))),
    );
  };
}

export function requireRoleGuard(roles: readonly string[], fallback = '/home'): CanActivateFn {
  return () => {
    const auth = inject(AuthService);
    const router = inject(Router);
    return auth.ensureAuthenticated().pipe(
      map((ok) => {
        if (!ok) return router.parseUrl('/login');
        if (roles.length === 0 || auth.hasAnyRole([...roles])) return true;
        return router.parseUrl(fallback);
      }),
    );
  };
}

export function unsavedChangesGuard(message = 'Bạn có thay đổi chưa lưu. Rời khỏi trang?'): CanDeactivateFn<HasUnsavedChanges> {
  return (component) => {
    if (!component?.hasUnsavedChanges?.()) {
      return true;
    }
    return typeof window === 'undefined' ? true : window.confirm(message);
  };
}
