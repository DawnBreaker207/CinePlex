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
import { FilterDate, Pagination } from '@core/models/common.model';
import {
  setError,
  setLoaded,
  setLoading,
  withCallState,
} from '@core/stores/call-state.feature';
import { Seat } from '@domain/seat/models/seat.model';
import { ShowtimeService } from '@domain/showtime/data-access/showtime.service';
import {
  Showtime,
  ShowtimeRequest,
} from '@domain/showtime/models/showtime.model';
import { errorMessage } from '@shared/utils/error.helper';

export interface ShowtimeState {
  showtimes: Showtime[];
  seats: Seat[];
  selectedShowtime: Showtime | null;
  pagination: Pagination | null;
  loadingDetails: boolean;
  saving: boolean;
}

const initialState: ShowtimeState = {
  showtimes: [],
  seats: [],
  selectedShowtime: null,
  pagination: null,
  loadingDetails: false,
  saving: false,
};

export const ShowtimeStore = signalStore(
  { providedIn: 'root' },
  withState(initialState),
  withCallState(),
  withComputed((store) => ({
    loading: store.isLoading,
    showtimeCount: computed(() => store.showtimes().length),
    hasShowtime: computed(() => store.showtimes().length > 0),
    price: computed(() => store.selectedShowtime()?.price ?? 0),
  })),
  withMethods((store, showtimeService = inject(ShowtimeService)) => ({
    getShowtimeById(id: number): Showtime | null {
      return store.showtimes().find((s) => s.id === id) || null;
    },

    setSelectedShowtime(showtime: Showtime | null) {
      patchState(store, { selectedShowtime: showtime });
    },

    clearShowtime() {
      patchState(store, { showtimes: [], selectedShowtime: null });
    },

    clearSeats() {
      patchState(store, { seats: [] });
    },

    clearError() {
      patchState(store, setLoaded());
    },

    loadShowtimesByMovieId: rxMethod<{
      movieId: number;
      page: number;
      size: number;
    }>(
      pipe(
        tap(() => patchState(store, setLoading())),
        switchMap(({ movieId, page, size }) =>
          showtimeService.getShowtimeByMovie(movieId, { page, size }).pipe(
            tap(({ content, pagination }) => {
              patchState(
                store,
                { showtimes: content, pagination },
                setLoaded(),
              );
            }),
            catchError((err) => {
              patchState(store, setError(errorMessage(err)));
              return of(null);
            }),
          ),
        ),
      ),
    ),

    loadShowtimesByTheaterId: rxMethod<{
      theaterId: number;
      dateRange?: FilterDate;
      page: number;
      size: number;
    }>(
      pipe(
        tap(() => patchState(store, setLoading())),
        switchMap(({ theaterId, dateRange, page, size }) =>
          showtimeService
            .getShowtimeByTheater(theaterId, {
              page,
              size,
              startDate: dateRange?.startDate,
              endDate: dateRange?.endDate,
            })
            .pipe(
              tap(({ content, pagination }) => {
                patchState(
                  store,
                  { showtimes: content, pagination },
                  setLoaded(),
                );
              }),
              catchError((err) => {
                patchState(store, setError(errorMessage(err)));
                return of(null);
              }),
            ),
        ),
      ),
    ),

    loadShowtime: rxMethod<number>(
      pipe(
        tap(() => patchState(store, { loadingDetails: true })),
        switchMap((id) =>
          showtimeService.getShowtime(id).pipe(
            tap((showtime) => {
              const current = store.showtimes();
              const exists = current.some((s) => s.id === showtime.id);
              const showtimes = exists
                ? current.map((s) => (s.id === showtime.id ? showtime : s))
                : [...current, showtime];
              patchState(
                store,
                {
                  showtimes,
                  selectedShowtime: showtime,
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

    createShowtime: rxMethod<ShowtimeRequest>(
      pipe(
        tap(() => patchState(store, { saving: true })),
        switchMap((showtime) =>
          showtimeService.createShowtime(showtime).pipe(
            tap((created) => {
              patchState(
                store,
                {
                  showtimes: [...store.showtimes(), created],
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

    updateShowtime: rxMethod<{ id: number; showtime: ShowtimeRequest }>(
      pipe(
        tap(() => patchState(store, { saving: true })),
        switchMap(({ id, showtime }) =>
          showtimeService.updateShowtime(id, showtime).pipe(
            tap((updated) => {
              patchState(
                store,
                {
                  showtimes: store
                    .showtimes()
                    .map((s) => (s.id === updated.id ? updated : s)),
                  selectedShowtime:
                    store.selectedShowtime()?.id === updated.id
                      ? updated
                      : store.selectedShowtime(),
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

    deleteShowtime: rxMethod<number>(
      pipe(
        tap(() => patchState(store, { saving: true })),
        switchMap((id) =>
          showtimeService.deleteShowtime(id).pipe(
            tap(() => {
              patchState(
                store,
                {
                  showtimes: store.showtimes().filter((s) => s.id !== id),
                  selectedShowtime:
                    store.selectedShowtime()?.id === id
                      ? null
                      : store.selectedShowtime(),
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
  })),
);
