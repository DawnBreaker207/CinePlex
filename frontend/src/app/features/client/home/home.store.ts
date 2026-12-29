import { Movie } from '@domain/movie/models/movie.model';
import { signalStore, withMethods } from '@ngrx/signals';
import { computed, inject, signal, effect, untracked, DestroyRef } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router } from '@angular/router';
import dayjs from 'dayjs';
import { NzModalService } from 'ng-zorro-antd/modal';
import { StorageService } from '@core/services/storage/storage.service';
import { TheaterStore } from '@domain/theater/data-access/theater.store';
import { ShowtimeStore } from '@domain/showtime/data-access/showtime.store';
import { MovieStore } from '@domain/movie/data-access/movie.store';
import { AuthStore } from '@core/auth/auth.store';
import { ShowtimeModalComponent } from '@features/client/home/components/showtime-modal/modal.component';
import { ReservationStore } from '@features/client/reservation/reservation.store';
import { TranslateService } from '@ngx-translate/core';

export const HomeStore = signalStore(
  withMethods(
    (
      store,
      theaterStore = inject(TheaterStore),
      showtimeStore = inject(ShowtimeStore),
      movieStore = inject(MovieStore),
      authStore = inject(AuthStore),
      router = inject(Router),
      modalService = inject(NzModalService),
      storageService = inject(StorageService),
      reservationStore = inject(ReservationStore),
      translate = inject(TranslateService),
      destroyRef = inject(DestroyRef),
    ) => {
      const theaters = theaterStore.theaters;
      const showtimes = showtimeStore.showtimes;
      const allMovies = movieStore.movies;
      const selectedTheaterId = theaterStore.selectedTheaterId;
      const user = authStore.jwt;

      // Real store flags — can't get stuck true when there's just no data.
      const theaterLoading = theaterStore.loading;
      const movieLoading = movieStore.loading;
      const timedOut = signal(false);
      const loading = computed(
        () => (theaterLoading() || movieLoading()) && !timedOut(),
      );
      const error = signal<string | null>(null);

      const showtimesForTheater = computed(() => {
        const id = selectedTheaterId();
        return id ? showtimes().filter((st) => st.theaterId === id) : [];
      });

      const movies = computed(() => {
        const showtimes = showtimesForTheater();
        const catalog = allMovies();
        if (!catalog.length) return [];
        // Never leave the Home showcase blank while theater showtimes finish
        // loading or when a theater has none scheduled today: show full catalog.
        if (!showtimes.length) return catalog;
        const movieMap = new Map(catalog.map((m) => [m.id, m]));
        const uniqueIds = [...new Set(showtimes.map((st) => st.movieId))];
        const filtered = uniqueIds
          .map((id) => movieMap.get(id))
          .filter((m): m is Movie => !!m);
        return filtered.length > 0 ? filtered : catalog;
      });

      const nowShowing = computed(() =>
        movies().filter((m) => !dayjs(m.releaseDate).isAfter(dayjs(), 'day')),
      );

      const comingSoon = computed(() =>
        movies().filter((m) => dayjs(m.releaseDate).isAfter(dayjs(), 'day')),
      );

      // Auto-select a default theater and load its showtimes once theaters arrive.
      effect(() => {
        const list = theaters();
        if (!list.length || selectedTheaterId()) return;
        untracked(() => {
          const saved = storageService.getSelectedTheaterId();
          const found = list.find((t) => t.id === saved);
          const id = found ? found.id : list[0].id;
          theaterStore.setSelectedTheaterId(id);
          showtimeStore.loadShowtimesByTheaterId({
            theaterId: id,
            page: 0,
            size: 100,
          });
        });
      });

      // Failsafe: stop spinning and surface an error after 15s if hung.
      effect((onCleanup) => {
        if (theaterLoading() || movieLoading()) {
          const timer = setTimeout(() => {
            untracked(() => {
              timedOut.set(true);
              error.set(translate.instant('home.loadFailed'));
            });
          }, 15000);
          onCleanup(() => clearTimeout(timer));
        } else {
          untracked(() => timedOut.set(false));
        }
      });

      return {
        theaters,
        selectedTheaterId,
        movies,
        nowShowing,
        comingSoon,
        showtimesForTheater,
        user,
        loading,
        error: error.asReadonly(),
        setError(msg: string) { error.set(msg); },
        clearError() { error.set(null); },
        initData() {
          const currentTheaters = theaters();
          const currentMovies = allMovies();

          if (currentTheaters.length === 0) {
            theaterStore.loadTheaters({ page: 0, size: 10 });
          }
          if (currentMovies.length === 0) {
            movieStore.loadMovies({ page: 0, size: 100 });
          }

          const currentTheaterId = selectedTheaterId();
          if (currentTheaters.length > 0 && !currentTheaterId) {
            const savedTheater = storageService.getSelectedTheaterId();
            const foundTheater = currentTheaters.find(
              (t) => t.id === savedTheater,
            );

            const id = savedTheater && foundTheater ? savedTheater : currentTheaters[0].id;
            theaterStore.setSelectedTheaterId(id);
            showtimeStore.loadShowtimesByTheaterId({ theaterId: id, page: 0, size: 100 });
          } else if (currentTheaterId && showtimesForTheater().length === 0) {
            showtimeStore.loadShowtimesByTheaterId({
              theaterId: currentTheaterId,
              page: 0,
              size: 100,
            });
          }
        },

        selectTheater(theaterId: number) {
          theaterStore.setSelectedTheaterId(theaterId);
          storageService.setSelectedTheaterId(theaterId);
          showtimeStore.loadShowtimesByTheaterId({
            theaterId,
            page: 0,
            size: 100,
          });
        },

        loadShowtimes(theaterId: number) {
          showtimeStore.loadShowtimesByTheaterId({
            theaterId: theaterId,
            page: 0,
            size: 100,
          });
        },

        handleMovieSelection(movieId: number) {
          const movieShowtimes = showtimesForTheater().filter(
            (st) => st.movieId === movieId,
          );
          const movie = allMovies().find((m) => m.id === movieId);
          const modal = modalService.create({
            nzTitle: undefined,
            nzContent: ShowtimeModalComponent,
            nzData: { showtimes: movieShowtimes, movieTitle: movie?.title },
            nzFooter: null,
          });
          modal.afterClose.pipe(takeUntilDestroyed(destroyRef)).subscribe((stId) => {
            if (stId) this.proceedToReservation(stId);
          });
        },

        proceedToReservation(showtimeId: number) {
          const currentUser = user();
          const theaterId = selectedTheaterId();

          if (!currentUser) {
            router.navigate(['/login'], { queryParams: { returnUrl: '/home' } });
            return;
          }
          if (!theaterId) return;
          reservationStore.initReservation({
            reservationId: '',
            userId: currentUser.userId,
            showtimeId: showtimeId,
            theaterId: theaterId,
          });
        },
      };
    },
  ),
);
