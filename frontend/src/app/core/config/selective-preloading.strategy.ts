import { Injectable } from '@angular/core';
import { PreloadingStrategy, Route } from '@angular/router';
import { Observable, of } from 'rxjs';

interface NetworkInfo {
  saveData?: boolean;
  effectiveType?: string;
}

/**
 * Network-aware selective preloading: skips admin routes and only preloads
 * routes marked with `data: { preload: true }` when not on slow/data-saver links.
 */
@Injectable({ providedIn: 'root' })
export class SelectivePreloadingStrategy implements PreloadingStrategy {
  preload(route: Route, load: () => Observable<unknown>): Observable<unknown> {
    if (route.path === 'admin') return of(null);
    if (!route.data?.['preload']) return of(null);

    if (typeof navigator !== 'undefined') {
      const conn = (navigator as Navigator & { connection?: NetworkInfo }).connection;
      if (conn?.saveData) return of(null);
      if (conn?.effectiveType === '2g' || conn?.effectiveType === 'slow-2g') {
        return of(null);
      }
    }
    return load();
  }
}
