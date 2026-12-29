import { computed } from '@angular/core';
import { patchState, signalStoreFeature, withComputed, withMethods, withState } from '@ngrx/signals';

export interface PaginationState {
  page: number;
  size: number;
  totalElements: number;
}

export function withPagination(defaultPageSize = 10) {
  return signalStoreFeature(
    withState<PaginationState>({
      page: 0,
      size: defaultPageSize,
      totalElements: 0,
    }),
    withComputed((store) => ({
      totalPages: computed(() => Math.max(1, Math.ceil(store.totalElements() / Math.max(1, store.size())))),
      hasNextPage: computed(() => (store.page() + 1) * store.size() < store.totalElements()),
      hasPrevPage: computed(() => store.page() > 0),
    })),
    withMethods((store) => ({
      setPage: (page: number) => patchState(store, { page: Math.max(0, page) }),
      setPageSize: (size: number) => patchState(store, { size: Math.min(100, Math.max(1, size)), page: 0 }),
      setTotalElements: (totalElements: number) => patchState(store, { totalElements: Math.max(0, totalElements) }),
    })),
  );
}
