import { HttpEvent, HttpInterceptorFn, HttpResponse } from '@angular/common/http';
import { inject } from '@angular/core';
import { AuthService } from '@core/auth/auth.service';
import { BYPASS_CACHE } from '@core/constants/http-context.tokens';
import { finalize, Observable, of, shareReplay, tap } from 'rxjs';

interface CacheEntry {
  response: HttpResponse<unknown>;
  expiry: number;
  resource: string;
}

const cache = new Map<string, CacheEntry>();
const inFlight = new Map<string, Observable<HttpEvent<unknown>>>();

const TTL = 300_000;
const MAX_ENTRIES = 100;

// Never cache realtime-varying data. /user and /permissions are excluded too:
// admin mutations (status toggle, grant/revoke) must read fresh on next load.
const NO_CACHE = [
  '/seats/',
  '/reservation',
  '/voucher/calculate',
  '/voucher/use',
  '/payment/',
  '/dashboard/',
  '/notification/',
  '/audit-logs',
  '/user',
  '/permissions/',
];

const MUTATING_METHODS = new Set(['POST', 'PUT', 'PATCH', 'DELETE']);

function extractResourcePrefix(url: string): string {
  const path = url.split('?')[0];
  const match = path.match(/(\/api\/v\d+\/[^/]+)/);
  return match ? match[1] : path;
}

function invalidateByResource(url: string): void {
  const prefix = extractResourcePrefix(url);
  for (const [key, entry] of cache.entries()) {
    if (entry.resource === prefix || key.includes(prefix)) {
      cache.delete(key);
    }
  }
}

export function clearHttpCache(): void {
  cache.clear();
  inFlight.clear();
}

export const CacheInterceptor: HttpInterceptorFn = (req, next) => {
  if (MUTATING_METHODS.has(req.method)) {
    return next(req).pipe(
      tap(() => invalidateByResource(req.url)),
    );
  }

  if (req.method !== 'GET') return next(req);
  if (req.context.get(BYPASS_CACHE)) return next(req);
  if (NO_CACHE.some((p) => req.url.includes(p))) return next(req);

  const authService = inject(AuthService);
  const authScope = authService.accessToken() ? 'auth' : 'anon';
  const lang =
    typeof document !== 'undefined' ? document.documentElement.lang || 'vi' : 'vi';
  const key = `${authScope}|${lang}|${req.url}|${req.params.toString()}`;

  const entry = cache.get(key);
  if (entry && Date.now() < entry.expiry) {
    return of(entry.response.clone());
  }
  if (entry) {
    cache.delete(key);
  }

  const pending = inFlight.get(key);
  if (pending) {
    return pending;
  }

  const resource = extractResourcePrefix(req.url);
  const request$ = next(req).pipe(
    tap((event) => {
      if (event instanceof HttpResponse && event.status === 200) {
        if (cache.size >= MAX_ENTRIES) {
          const oldestKey = cache.keys().next().value;
          if (oldestKey !== undefined) {
            cache.delete(oldestKey);
          }
        }
        cache.set(key, {
          response: event.clone(),
          expiry: Date.now() + TTL,
          resource,
        });
      }
    }),
    finalize(() => {
      inFlight.delete(key);
    }),
    shareReplay({ bufferSize: 1, refCount: true }),
  );

  inFlight.set(key, request$);
  return request$;
};
