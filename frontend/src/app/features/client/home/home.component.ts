import {
  Component,
  computed,
  effect,
  inject,
  OnInit,
  untracked,
  ChangeDetectionStrategy,
} from '@angular/core';
import { DatePipe, CurrencyPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { rxResource } from '@angular/core/rxjs-interop';
import { NzLayoutModule } from 'ng-zorro-antd/layout';
import { NzGridModule } from 'ng-zorro-antd/grid';
import { NzImageService } from 'ng-zorro-antd/image';
import { NzAlertModule } from 'ng-zorro-antd/alert';
import { NzSkeletonModule } from 'ng-zorro-antd/skeleton';
import { NzModalModule } from 'ng-zorro-antd/modal';
import { NzSelectModule } from 'ng-zorro-antd/select';
import { SliderComponent } from '@features/client/home/components/slider/slider.component';
import { HomeStore } from '@features/client/home/home.store';
import { RecommendationService } from '@domain/movie/data-access/recommendation.service';
import { Movie } from '@domain/movie/models/movie.model';
import { TranslatePipe } from '@ngx-translate/core';
import { ErrorStateComponent } from '@shared/components/error-state/error-state.component';
import { FormsModule } from '@angular/forms';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { MovieItemComponent } from '@shared/components/movie-item/movie-item.component';

import { NzIconModule } from 'ng-zorro-antd/icon';
import { ShowtimeService } from '@domain/showtime/data-access/showtime.service';
import { timeFormat } from '@shared/utils/date.helper';
import { Showtime } from '@domain/showtime/models/showtime.model';
import { VoucherService } from '@domain/voucher/data-access/voucher.service';
import { Voucher } from '@domain/voucher/models/voucher.model';
import { ArticleService } from '@domain/article/data-access/article.service';
import { Article, ArticleStatus } from '@domain/article/models/article.model';
import { catchError, map, of } from 'rxjs';
import { signal } from '@angular/core';
import dayjs from 'dayjs';

@Component({
  selector: 'app-client',
  imports: [
    RouterLink,
    FormsModule,
    DatePipe,
    CurrencyPipe,
    NzLayoutModule,
    NzGridModule,
    NzButtonModule,
    NzAlertModule,
    NzSkeletonModule,
    NzModalModule,
    NzSelectModule,
    NzIconModule,
    SliderComponent,
    TranslatePipe,
    MovieItemComponent,
    ErrorStateComponent,
  ],
  providers: [NzImageService, HomeStore],
  templateUrl: './home.component.html',
  styleUrl: './home.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class HomeComponent implements OnInit {
  readonly homeStore = inject(HomeStore);
  private recommendations = inject(RecommendationService);
  private showtimeService = inject(ShowtimeService);
  private voucherService = inject(VoucherService);
  private articleService = inject(ArticleService);

  readonly suggested = rxResource<Movie[], []>({
    stream: () => this.recommendations.recommend(8).pipe(catchError(() => of([]))),
  });

  readonly featuredVouchers = rxResource<Voucher[], []>({
    stream: () =>
      this.voucherService.getAll({ page: 0, size: 3 }).pipe(
        map((page) => (page?.content ?? []).filter((v) => v.isActive).slice(0, 3)),
        catchError(() => of([])),
      ),
  });

  readonly latestArticles = rxResource<Article[], []>({
    stream: () =>
      this.articleService.getAll({ page: 0, size: 6 }).pipe(
        map((page) =>
          (page?.content ?? [])
            .filter((a) => a.status === ArticleStatus.PUBLISHED)
            .slice(0, 3),
        ),
        catchError(() => of([])),
      ),
  });

  /** Deduplicated recommendations: never repeat movies already visible in Now Showing */
  readonly uniqueSuggested = computed(() => {
    const shownIds = new Set(this.homeStore.nowShowing().map((m) => m.id));
    return (this.suggested.value() ?? []).filter((m) => !shownIds.has(m.id)).slice(0, 4);
  });

  // TAB & 4-STEP QUICK BOOKING RIBBON SIGNALS
  activeTab = signal<'now' | 'soon'>('now');
  quickMode = signal<'movie' | 'theater'>('movie');
  quickMovieId = signal<number | null>(null);
  quickTheaterId = signal<number | null>(null);
  quickDate = signal<string | null>(null);
  quickShowtimeId = signal<number | null>(null);
  quickMovieShowtimes = signal<Showtime[]>([]);
  quickTheaterShowtimes = signal<Showtime[]>([]);
  quickLoadingShowtimes = signal(false);

  // Active showtimes list depending on quickMode
  private readonly activeQuickShowtimes = computed(() =>
    this.quickMode() === 'movie'
      ? this.quickMovieShowtimes()
      : this.quickTheaterShowtimes(),
  );

  // Available movies for selected theater (in 'theater' mode)
  quickAvailableMovies = computed(() => {
    const sts = this.quickTheaterShowtimes();
    const allMovies = this.homeStore.nowShowing();
    if (!this.quickTheaterId() || sts.length === 0) return allMovies;
    const movieIds = new Set(sts.map((s) => s.movieId));
    return allMovies.filter((m) => movieIds.has(m.id));
  });

  // Available theaters for selected movie
  quickAvailableTheaters = computed(() => {
    const sts = this.quickMovieShowtimes();
    const allTheaters = this.homeStore.theaters();
    if (!this.quickMovieId() || sts.length === 0) return allTheaters;
    const theaterIds = new Set(sts.map((s) => s.theaterId));
    return allTheaters.filter((t) => theaterIds.has(t.id));
  });

  private isUpcomingShowtime(st: Showtime): boolean {
    if (!st.showDate || !st.showTime || st.availableSeats === 0) return false;
    const iso = dayjs(st.showDate).format('YYYY-MM-DD');
    const timeStr = st.showTime.toString().slice(0, 8);
    const dt = dayjs(`${iso}T${timeStr}`);
    return !dt.isValid() || !dt.isBefore(dayjs());
  }

  // Available dates for selected movie + theater
  quickAvailableDates = computed(() => {
    const sts = this.activeQuickShowtimes();
    const theaterId = this.quickTheaterId();
    const movieId = this.quickMovieId();
    if (!theaterId || !movieId) return [];
    const dateMap = new Map<string, string>();
    for (const st of sts) {
      if (st.theaterId === theaterId && st.movieId === movieId && this.isUpcomingShowtime(st)) {
        const d = new Date(st.showDate);
        const iso = dayjs(d).format('YYYY-MM-DD');
        if (!dateMap.has(iso)) {
          const dayNames = ['CN', 'T2', 'T3', 'T4', 'T5', 'T6', 'T7'];
          const label = `${dayNames[d.getDay()]} - ${d.getDate()}/${d.getMonth() + 1}`;
          dateMap.set(iso, label);
        }
      }
    }
    return Array.from(dateMap.entries()).map(([iso, label]) => ({ iso, label }));
  });

  // Available showtimes for selected movie + theater + date
  quickAvailableShowtimes = computed(() => {
    const sts = this.activeQuickShowtimes();
    const theaterId = this.quickTheaterId();
    const movieId = this.quickMovieId();
    const dateStr = this.quickDate();
    if (!theaterId || !movieId || !dateStr) return [];
    return sts.filter((st) => {
      if (st.theaterId !== theaterId || st.movieId !== movieId || !this.isUpcomingShowtime(st)) {
        return false;
      }
      return dayjs(st.showDate).format('YYYY-MM-DD') === dateStr;
    });
  });

  constructor() {
    effect(() => {
      if (this.homeStore.theaters().length > 0) {
        untracked(() => this.homeStore.initData());
      }
    });
  }

  ngOnInit() {
    this.homeStore.initData();
  }

  reload() {
    this.homeStore.clearError();
    this.homeStore.initData();
  }

  onSelectedMovie(movieId: number) {
    this.homeStore.handleMovieSelection(movieId);
  }

  setActiveTab(tab: 'now' | 'soon') {
    this.activeTab.set(tab);
  }

  // Quick ribbon handlers
  setQuickMode(mode: 'movie' | 'theater') {
    if (this.quickMode() === mode) return;
    this.quickMode.set(mode);
    this.quickMovieId.set(null);
    this.quickTheaterId.set(null);
    this.quickDate.set(null);
    this.quickShowtimeId.set(null);
    this.quickMovieShowtimes.set([]);
    this.quickTheaterShowtimes.set([]);

    if (mode === 'theater') {
      const activeTheaterId =
        this.homeStore.selectedTheaterId() ??
        this.homeStore.theaters()[0]?.id ??
        null;
      if (activeTheaterId) {
        this.onQuickTheaterChange(activeTheaterId);
      }
    }
  }

  onQuickMovieChange(movieId: number | null) {
    this.quickMovieId.set(movieId);
    this.quickDate.set(null);
    this.quickShowtimeId.set(null);

    if (this.quickMode() === 'theater') {
      const dates = this.quickAvailableDates();
      if (dates.length > 0) {
        this.onQuickDateChange(dates[0].iso);
      }
      return;
    }

    this.quickTheaterId.set(null);
    this.quickMovieShowtimes.set([]);

    if (movieId) {
      this.quickLoadingShowtimes.set(true);
      this.showtimeService.getAvailableShowtimeByMovie(movieId).subscribe({
        next: (sts) => {
          this.quickMovieShowtimes.set(sts || []);
          this.quickLoadingShowtimes.set(false);
          // Auto-select active theater if available
          const activeTheaterId = this.homeStore.selectedTheaterId();
          const avail = this.quickAvailableTheaters();
          if (activeTheaterId && avail.some((t) => t.id === activeTheaterId)) {
            this.onQuickTheaterChange(activeTheaterId);
          } else if (avail.length > 0) {
            this.onQuickTheaterChange(avail[0].id);
          }
        },
        error: () => {
          this.quickLoadingShowtimes.set(false);
        },
      });
    }
  }

  onQuickTheaterChange(theaterId: number | null) {
    this.quickTheaterId.set(theaterId);
    this.quickDate.set(null);
    this.quickShowtimeId.set(null);

    if (this.quickMode() === 'theater') {
      this.quickMovieId.set(null);
      this.quickTheaterShowtimes.set([]);
      if (theaterId) {
        this.quickLoadingShowtimes.set(true);
        this.showtimeService
          .getShowtimeByTheater(theaterId, { page: 0, size: 100 })
          .subscribe({
            next: (res) => {
              this.quickTheaterShowtimes.set(res.content || []);
              this.quickLoadingShowtimes.set(false);
              const availMovies = this.quickAvailableMovies();
              if (availMovies.length > 0) {
                this.onQuickMovieChange(availMovies[0].id);
              }
            },
            error: () => {
              this.quickLoadingShowtimes.set(false);
            },
          });
      }
      return;
    }

    const dates = this.quickAvailableDates();
    if (dates.length > 0) {
      this.onQuickDateChange(dates[0].iso);
    }
  }

  onQuickDateChange(dateIso: string | null) {
    this.quickDate.set(dateIso);
    this.quickShowtimeId.set(null);

    const sts = this.quickAvailableShowtimes();
    if (sts.length > 0) {
      this.quickShowtimeId.set(sts[0].id);
    }
  }

  onQuickShowtimeChange(stId: number | null) {
    this.quickShowtimeId.set(stId);
  }

  submitQuickBooking() {
    const stId = this.quickShowtimeId();
    if (!stId) return;
    this.homeStore.proceedToReservation(stId);
  }

  formatShowtimeTime(date: Date | string | undefined): string {
    if (!date) return '--:--';
    const formatted = timeFormat(date);
    if (formatted !== '-') return formatted;
    const parsed = dayjs(date);
    return parsed.isValid() ? parsed.format('HH:mm') : '--:--';
  }

  articleImage(article: Article, idx = 0): string {
    const fallbacks = [
      'assets/posters/backdrop-1.jpg',
      'assets/posters/backdrop-2.jpg',
      'assets/posters/backdrop-3.jpg',
    ];
    return article.thumbnail || fallbacks[idx % fallbacks.length];
  }

  categoryLabel(type: Article['type'] | string): string {
    if (type === 'PROMOTION') return 'Khuyến mãi';
    if (type === 'NEWS') return 'Tin tức';
    return 'Cập nhật';
  }
}
