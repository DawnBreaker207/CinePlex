import { DestroyRef, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { filter, fromEvent, interval, merge, startWith, switchMap } from 'rxjs';
import { signalStoreFeature, withHooks } from '@ngrx/signals';

/**
 * SignalStore trait that polls a loader only while the browser tab is visible.
 */
export function withVisibilityPolling(callback: () => void, intervalMs = 30_000) {
  return signalStoreFeature(
    withHooks({
      onInit() {
        if (typeof document === 'undefined') return;
        const destroyRef = inject(DestroyRef);
        merge(
          interval(intervalMs),
          fromEvent(document, 'visibilitychange').pipe(filter(() => !document.hidden)),
        )
          .pipe(
            startWith(0),
            filter(() => !document.hidden),
            switchMap(async () => callback()),
            takeUntilDestroyed(destroyRef),
          )
          .subscribe();
      },
    }),
  );
}
