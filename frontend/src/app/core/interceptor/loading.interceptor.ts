import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { finalize } from 'rxjs';
import { LoadingService } from '@core/services/loading/loading.service';
import { SKIP_ERROR_NOTIFICATION } from '@core/constants/http-context.tokens';

const GRACE_MS = 300;

/**
 * Shows global loading indicator only if a request lasts longer than 300ms,
 * preventing spinner flicker on cached or ultra-fast responses.
 */
export const loadingInterceptor: HttpInterceptorFn = (req, next) => {
  if (req.context.get(SKIP_ERROR_NOTIFICATION)) {
    return next(req);
  }
  const loadingService = inject(LoadingService);
  let shown = false;
  const timer = setTimeout(() => {
    shown = true;
    loadingService.show();
  }, GRACE_MS);

  return next(req).pipe(
    finalize(() => {
      clearTimeout(timer);
      if (shown) {
        loadingService.hide();
      }
    }),
  );
};
