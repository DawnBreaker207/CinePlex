import {
  auditTime,
  EMPTY,
  filter,
  fromEvent,
  interval,
  map,
  MonoTypeOperatorFunction,
  Observable,
  OperatorFunction,
  startWith,
  switchMap,
} from 'rxjs';

export function filterNil<T>(): OperatorFunction<T | null | undefined, T> {
  return filter((value): value is T => value !== null && value !== undefined);
}

/** Backpressure operator for high-frequency SSE seat-map bursts (~16ms frame). */
export function throttleFrame<T>(windowMs = 16): MonoTypeOperatorFunction<T> {
  return auditTime<T>(windowMs);
}

/** Visibility-aware polling stream that pauses automatically while the tab is hidden. */
export function pollWhenVisible(intervalMs: number): Observable<number> {
  if (typeof document === 'undefined') {
    return EMPTY;
  }
  return fromEvent(document, 'visibilitychange').pipe(
    startWith(null),
    map(() => document.visibilityState !== 'hidden'),
    switchMap((visible) => (visible ? interval(intervalMs).pipe(startWith(0)) : EMPTY)),
  );
}
