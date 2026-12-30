import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject, Injector } from '@angular/core';
import { Router } from '@angular/router';
import { AuthService } from '../auth/auth.service';
import { AuthStore } from '../auth/auth.store';
import { catchError, switchMap, throwError } from 'rxjs';
import { SKIP_AUTH, USE_HEADER } from '@core/constants/http-context.tokens';

function redirectIfOnCheckoutFlow(injector: Injector): void {
  const router = injector.get(Router);
  const url = router.url || '';
  const isCheckoutRoute =
    url.startsWith('/reservation/') ||
    url.startsWith('/payment/') ||
    url.startsWith('/paymentResult');
  if (isCheckoutRoute) {
    // Keep reservationState/lastPayment in storage so login resumes the exact pending booking.
    void router.navigate(['/login'], { queryParams: { returnUrl: url } });
  }
}

export const AuthInterceptor: HttpInterceptorFn = (req, next) => {
  const authService = inject(AuthService);
  const injector = inject(Injector);

  const token = authService.accessToken();
  const skipAuth = req.context.get(SKIP_AUTH);
  const useHeader = req.context.get(USE_HEADER);
  const isRefresh = req.url.includes('/refresh-token');

  let modifiedReq = req;
  const checkApi = req.url.startsWith('/api') || req.url.includes('/api/v1');

  if (checkApi) {
    modifiedReq = req.clone({ withCredentials: true });
  }

  // Refresh-token request uses the httpOnly cookie only, never the access token.
  if (token && !skipAuth && !isRefresh) {
    modifiedReq = modifiedReq.clone({
      setHeaders: { Authorization: `Bearer ${token}` },
    });
  }

  if (skipAuth || useHeader) {
    return next(modifiedReq);
  }

  return next(modifiedReq).pipe(
    catchError((error: HttpErrorResponse) => {
      if (error.status !== 401) return throwError(() => error);
      if (req.url.includes('/refresh-token')) return throwError(() => error);
      if (
        req.url.includes('/auth/login') ||
        req.url.includes('/auth/register') ||
        req.url.includes('/auth/logout')
      ) {
        return throwError(() => error);
      }

      const message =
        typeof error.error?.message === 'string'
          ? error.error.message.toLowerCase()
          : '';
      const tokenInvalid =
        message.includes('not found') ||
        message.includes('invalid') ||
        message.includes('revoked');

      if (tokenInvalid) {
        authService.setAccessToken(null);
        injector.get(AuthStore).clearSession();
        redirectIfOnCheckoutFlow(injector);
        return throwError(() => error);
      }

      // AuthService.silentRefresh() is already single-flight via shareReplay(1)
      // and never throws (returns null on failure), so concurrent callers share
      // one refresh and always terminate cleanly instead of hanging.
      return authService.silentRefresh().pipe(
        switchMap((newToken) => {
          if (!newToken) {
            authService.setAccessToken(null);
            injector.get(AuthStore).clearSession();
            redirectIfOnCheckoutFlow(injector);
            return throwError(() => error);
          }
          return next(
            modifiedReq.clone({
              setHeaders: { Authorization: `Bearer ${newToken}` },
              withCredentials: true,
            }),
          );
        }),
        catchError((refreshErr) => {
          authService.setAccessToken(null);
          injector.get(AuthStore).clearSession();
          redirectIfOnCheckoutFlow(injector);
          return throwError(() => refreshErr);
        }),
      );
    }),
  );
};
