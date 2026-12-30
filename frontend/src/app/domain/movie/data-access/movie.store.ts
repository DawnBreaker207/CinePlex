import { computed, inject } from '@angular/core';
import {
  patchState,
  signalStore,
  withComputed,
  withMethods,
  withState,
} from '@ngrx/signals';
import { rxMethod } from '@ngrx/signals/rxjs-interop';
import {
  catchError,
  concat,
  distinctUntilChanged,
  EMPTY,
  filter,
  from,
  of,
  pipe,
  switchMap,
  tap,
  throwError,
} from 'rxjs';
import { Pagination } from '@core/models/common.model';
import { StorageService } from '@core/services/browser/storage.service';
import {
  setError,
  setLoaded,
  setLoading,
  withCallState,
} from '@core/stores/call-state.feature';
import { MovieService } from '@domain/movie/data-access/movie.service';
import { Movie, MovieRequest } from '@domain/movie/models/movie.model';
import { errorMessage } from '@shared/utils/error.helper';

export interface MovieState {
  movies: Movie[];
  selectedMovie: Movie | null;
  pagination: Pagination | null;
  loadingDetails: boolean;
  saving: boolean;
  searchQuery: string;
}

const initialState: MovieState = {
  movies: [],
  selectedMovie: null,
  pagination: null,
  loadingDetails: false,
  saving: false,
  searchQuery: '',
};

export const MovieStore = signalStore(
  { providedIn: 'root' },
  withState(initialState),
  withCallState(),
  withComputed((store) => ({
    loading: store.isLoading,
    moviesCount: computed(() => store.movies().length),
    hasMovies: computed(() => store.movies().length > 0),
  })),
  withMethods(
    (
      store,
      movieService = inject(MovieService),
      storage = inject(StorageService),
    ) => ({
      getMovieById(id: number): Movie | null {
        return store.movies().find((m) => m.id === id) || null;
      },

      setSelectedMovie(movie: Movie | null) {
        patchState(store, { selectedMovie: movie });
      },

      clearSelectedMovie() {
        patchState(store, { selectedMovie: null });
      },

      clearError() {
        patchState(store, setLoaded());
      },

      loadMovies: rxMethod<{ page: number; size: number; sort?: string }>(
        pipe(
          tap(() => patchState(store, setLoading())),
          switchMap(({ page, size, sort }) => {
            let hasCache = false;
            const cache$ = from(storage.getMovies(page, size)).pipe(
              filter((res) => res.content.length > 0),
              tap(() => {
                hasCache = true;
              }),
            );

            const network$ = movieService
              .getMovieLists({ page, size, ...(sort ? { sort } : {}) })
              .pipe(
                tap(({ content }) => storage.cacheMovie(content)),
                catchError((err) => {
                  if (hasCache) return EMPTY;
                  return throwError(() => err);
                }),
              );

            return concat(cache$, network$).pipe(
              distinctUntilChanged(
                (prev, curr) =>
                  JSON.stringify(prev.content) ===
                    JSON.stringify(curr.content) &&
                  prev.pagination.totalElements ===
                    curr.pagination.totalElements,
              ),
              tap(({ content, pagination }) => {
                patchState(
                  store,
                  { movies: content, pagination },
                  setLoaded(),
                );
              }),
              catchError((err) => {
                patchState(store, setError(errorMessage(err)));
                return of(null);
              }),
            );
          }),
        ),
      ),

      searchMovies: rxMethod<string>(
        pipe(
          tap((search) => patchState(store, { searchQuery: search }, setLoading())),
          switchMap((search) =>
            movieService.getMovieLists(search).pipe(
              tap(({ content, pagination }) => {
                patchState(
                  store,
                  { movies: content, pagination },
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

      loadMovie: rxMethod<number>(
        pipe(
          tap(() => patchState(store, { loadingDetails: true })),
          switchMap((id) =>
            movieService.findOneMovie(id).pipe(
              tap((movie) => {
                const current = store.movies();
                const exists = current.some((m) => m.id === movie.id);
                const movies = exists
                  ? current.map((m) => (m.id === movie.id ? movie : m))
                  : [...current, movie];
                patchState(
                  store,
                  { movies, selectedMovie: movie, loadingDetails: false },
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

      createMovie: rxMethod<MovieRequest>(
        pipe(
          tap(() => patchState(store, { saving: true })),
          switchMap((movie) =>
            movieService.saveMovie(movie).pipe(
              tap((created) => {
                patchState(
                  store,
                  {
                    movies: [...store.movies(), created],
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

      updateMovie: rxMethod<{ id: number; movie: MovieRequest }>(
        pipe(
          tap(() => patchState(store, { saving: true })),
          switchMap(({ id, movie }) =>
            movieService.updateMovie(id, movie).pipe(
              tap((updated) => {
                patchState(
                  store,
                  {
                    movies: store
                      .movies()
                      .map((m) => (m.id === updated.id ? updated : m)),
                    selectedMovie:
                      store.selectedMovie()?.id === updated.id
                        ? updated
                        : store.selectedMovie(),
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

      deleteMovie: rxMethod<number>(
        pipe(
          tap(() => patchState(store, { saving: true })),
          switchMap((id) =>
            movieService.removeMovie(id).pipe(
              tap(() => {
                patchState(
                  store,
                  {
                    movies: store.movies().filter((m) => m.id !== id),
                    selectedMovie:
                      store.selectedMovie()?.id === id
                        ? null
                        : store.selectedMovie(),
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
    }),
  ),
);
