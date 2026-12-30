import { inject } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';

/**
 * Lightweight helper to sync filter dictionaries with URL query params without losing browser history.
 */
export function injectUrlFilters() {
  const route = inject(ActivatedRoute);
  const router = inject(Router);

  return {
    snapshot(): Record<string, string> {
      const out: Record<string, string> = {};
      for (const key of route.snapshot.queryParamMap.keys) {
        const val = route.snapshot.queryParamMap.get(key);
        if (val !== null) out[key] = val;
      }
      return out;
    },
    update(params: Record<string, string | number | null | undefined>): void {
      void router.navigate([], {
        relativeTo: route,
        queryParams: params,
        queryParamsHandling: 'merge',
        replaceUrl: true,
      });
    },
  };
}
