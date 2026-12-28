import { computed, inject } from '@angular/core';
import {
  patchState,
  signalStore,
  withComputed,
  withMethods,
  withState,
} from '@ngrx/signals';
import { rxMethod } from '@ngrx/signals/rxjs-interop';
import { catchError, of, pipe, switchMap, tap } from 'rxjs';
import { Pagination } from '@core/models/common.model';
import { StorageService } from '@core/services/storage/storage.service';
import {
  setError,
  setLoaded,
  setLoading,
  withCallState,
} from '@core/stores/call-state.feature';
import { TheaterService } from '@domain/theater/data-access/theater.service';
import { Theater, TheaterRequest } from '@domain/theater/models/theater.model';
import { errorMessage } from '@shared/utils/error.helper';

export interface TheaterState {
  theaters: Theater[];
  selectedTheater: Theater | null;
  selectedTheaterId: number | null;
  pagination: Pagination | null;
  loadingDetails: boolean;
  saving: boolean;
}

const initialState: TheaterState = {
  theaters: [],
  selectedTheater: null,
  selectedTheaterId: null,
  pagination: null,
  loadingDetails: false,
  saving: false,
};

export const TheaterStore = signalStore(
  { providedIn: 'root' },
  withState(initialState),
  withCallState(),
  withComputed((store) => ({
    loading: store.isLoading,
    theaterCount: computed(() => store.theaters().length),
    hasTheater: computed(() => store.theaters().length > 0),
  })),
  withMethods(
    (
      store,
      theaterService = inject(TheaterService),
      storageService = inject(StorageService),
    ) => {
      const setSelectedTheaterId = (theaterId: number | null) => {
        patchState(store, { selectedTheaterId: theaterId });
        if (theaterId !== null) {
          storageService.setSelectedTheaterId(theaterId);
        } else {
          storageService.clearSelectedTheaterId();
        }
      };

      return {
        getTheaterById(id: number): Theater | null {
          return store.theaters().find((t) => t.id === id) || null;
        },

        setSelectedTheaterId,

        setSelectedTheater(theater: Theater | null) {
          patchState(store, { selectedTheater: theater });
        },

        clearSelectedTheater() {
          patchState(store, { selectedTheater: null });
        },

        clearError() {
          patchState(store, setLoaded());
        },

        loadTheaters: rxMethod<{ page: number; size: number }>(
          pipe(
            tap(() => patchState(store, setLoading())),
            switchMap(({ page, size }) =>
              theaterService.getTheaters({ page, size }).pipe(
                tap(({ content, pagination }) => {
                  patchState(store, { theaters: content, pagination }, setLoaded());
                  if (!store.selectedTheaterId() && content.length > 0) {
                    const saved = storageService.getSelectedTheaterId();
                    const id =
                      saved != null && content.some((t) => t.id === saved)
                        ? saved
                        : content[0].id;
                    setSelectedTheaterId(id);
                  }
                }),
                catchError((err) => {
                  patchState(store, setError(errorMessage(err)));
                  return of(null);
                }),
              ),
            ),
          ),
        ),

        loadTheater: rxMethod<number>(
          pipe(
            tap(() => patchState(store, { loadingDetails: true })),
            switchMap((id) =>
              theaterService.getTheater(id).pipe(
                tap((theater) => {
                  const current = store.theaters();
                  const exists = current.some((t) => t.id === theater.id);
                  const theaters = exists
                    ? current.map((t) => (t.id === theater.id ? theater : t))
                    : [...current, theater];
                  patchState(
                    store,
                    {
                      theaters,
                      selectedTheater: theater,
                      loadingDetails: false,
                    },
                    setLoaded(),
                  );
                }),
                catchError((err) => {
                  patchState(
                    store,
                    { loadingDetails: false },
                    setError(errorMessage(err)),
                  );
                  return of(null);
                }),
              ),
            ),
          ),
        ),

        createTheater: rxMethod<TheaterRequest>(
          pipe(
            tap(() => patchState(store, { saving: true })),
            switchMap((theater) =>
              theaterService.createTheater(theater).pipe(
                tap((created) => {
                  patchState(
                    store,
                    {
                      theaters: [...store.theaters(), created],
                      saving: false,
                    },
                    setLoaded(),
                  );
                }),
                catchError((err) => {
                  patchState(
                    store,
                    { saving: false },
                    setError(errorMessage(err)),
                  );
                  return of(null);
                }),
              ),
            ),
          ),
        ),

        updateTheater: rxMethod<{ id: number; theater: Theater }>(
          pipe(
            tap(() => patchState(store, { saving: true })),
            switchMap(({ id, theater }) =>
              theaterService.updateTheater(id, theater).pipe(
                tap((updated) => {
                  patchState(
                    store,
                    {
                      theaters: store
                        .theaters()
                        .map((t) => (t.id === updated.id ? updated : t)),
                      selectedTheater:
                        store.selectedTheater()?.id === updated.id
                          ? updated
                          : store.selectedTheater(),
                      saving: false,
                    },
                    setLoaded(),
                  );
                }),
                catchError((err) => {
                  patchState(
                    store,
                    { saving: false },
                    setError(errorMessage(err)),
                  );
                  return of(null);
                }),
              ),
            ),
          ),
        ),

        deleteTheater: rxMethod<number>(
          pipe(
            tap(() => patchState(store, { saving: true })),
            switchMap((id) =>
              theaterService.deleteTheater(id).pipe(
                tap(() => {
                  patchState(
                    store,
                    {
                      theaters: store.theaters().filter((t) => t.id !== id),
                      selectedTheater:
                        store.selectedTheater()?.id === id
                          ? null
                          : store.selectedTheater(),
                      saving: false,
                    },
                    setLoaded(),
                  );
                }),
                catchError((err) => {
                  patchState(
                    store,
                    { saving: false },
                    setError(errorMessage(err)),
                  );
                  return of(null);
                }),
              ),
            ),
          ),
        ),
      };
    },
  ),
);
