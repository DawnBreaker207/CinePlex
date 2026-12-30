import { CanActivateFn, Router, UrlTree } from '@angular/router';
import { inject } from '@angular/core';
import { ToastService } from '@core/services/ui/toast.service';
import { AuthService } from '@core/auth/auth.service';
import { TranslateService } from '@ngx-translate/core';
import { Observable, map } from 'rxjs';

export const roleGuard: CanActivateFn = (route, state): Observable<boolean | UrlTree> => {
  const toast = inject(ToastService);
  const router = inject(Router);
  const authService = inject(AuthService);
  const translate = inject(TranslateService);
  const requiredRoles = (route.data?.['roles'] as readonly string[] | undefined) ?? [];

  return authService.ensureAuthenticated().pipe(
    map((ok) => {
      if (!ok) {
        toast.createNotification({
          type: 'error',
          title: translate.instant('guard.authRequired.title'),
          message: translate.instant('guard.authRequired.message'),
          position: 'topRight',
        });
        return router.createUrlTree(['/login'], {
          queryParams: state.url ? { returnUrl: state.url } : undefined,
        });
      }

      if (requiredRoles.length === 0 || authService.hasAnyRole([...requiredRoles])) {
        return true;
      }

      toast.createNotification({
        type: 'error',
        title: translate.instant('guard.accessDenied.title'),
        message: translate.instant('guard.accessDenied.message'),
        position: 'topRight',
      });
      return router.parseUrl(authService.hasRole('STAFF') ? '/admin/pos' : '/home');
    }),
  );
};
