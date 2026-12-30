import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { retry, timer } from 'rxjs';

const MAX_RETRIES = 2;
const BASE_DELAY_MS = 350;
const RETRYABLE_STATUSES = new Set([0, 429, 502, 503, 504]);

/**
 * Retries transient network / gateway failures with exponential backoff + jitter
 * ONLY for safe GET requests or requests explicitly carrying an Idempotency-Key header.
 */
export const retryInterceptor: HttpInterceptorFn = (req, next) => {
  const isIdempotent = req.method === 'GET' || req.headers.has('Idempotency-Key');
  if (!isIdempotent || req.url.includes('/refresh-token') || req.url.includes('/ai/chat')) {
    return next(req);
  }

  return next(req).pipe(
    retry({
      count: MAX_RETRIES,
      delay: (err: unknown, attempt: number) => {
        if (!(err instanceof HttpErrorResponse) || !RETRYABLE_STATUSES.has(err.status)) {
          throw err;
        }
        const retryAfterHeader = err.headers?.get('Retry-After');
        const retryAfterSec = retryAfterHeader ? Number(retryAfterHeader) : Number.NaN;
        if (Number.isFinite(retryAfterSec) && retryAfterSec > 0 && retryAfterSec <= 10) {
          return timer(retryAfterSec * 1000);
        }
        const jitter = Math.floor(Math.random() * 150);
        const delayMs = BASE_DELAY_MS * Math.pow(2, attempt - 1) + jitter;
        return timer(delayMs);
      },
    }),
  );
};
