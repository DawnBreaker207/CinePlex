import { patchState, signalStoreFeature, withMethods, withState } from '@ngrx/signals';

export interface EntityFeedState<T> {
  items: T[];
  hasMore: boolean;
}

/**
 * SignalStore trait for append-style infinite feeds with deduplication by key extractor.
 */
export function withEntityFeed<T>(keyOf: (item: T) => string | number) {
  return signalStoreFeature(
    withState<EntityFeedState<T>>({ items: [], hasMore: true }),
    withMethods((store) => ({
      replaceFeed(items: T[], hasMore: boolean): void {
        patchState(store, { items, hasMore });
      },
      appendFeed(incoming: T[], hasMore: boolean): void {
        const seen = new Set(store.items().map(keyOf));
        const merged = [...store.items()];
        for (const item of incoming) {
          const k = keyOf(item);
          if (!seen.has(k)) {
            seen.add(k);
            merged.push(item);
          }
        }
        patchState(store, { items: merged, hasMore });
      },
    })),
  );
}
