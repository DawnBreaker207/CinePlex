import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  input,
  output,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { NzSelectModule } from 'ng-zorro-antd/select';
import { TranslatePipe } from '@ngx-translate/core';
import dayjs from 'dayjs';
import { Movie } from '@domain/movie/models/movie.model';
import { ShowtimeService } from '@domain/showtime/data-access/showtime.service';
import { Showtime } from '@domain/showtime/models/showtime.model';
import { Theater } from '@domain/theater/models/theater.model';
import { timeFormat } from '@shared/utils/date.helper';

@Component({
  selector: 'app-quick-booking-ribbon',
  imports: [FormsModule, NzSelectModule, TranslatePipe],
  templateUrl: './quick-booking-ribbon.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class QuickBookingRibbonComponent {
  readonly movies = input<Movie[]>([]);
  readonly theaters = input<Theater[]>([]);
  readonly selectedTheaterId = input<number | null>(null);
  readonly book = output<number>();

  private readonly showtimeService = inject(ShowtimeService);

  readonly quickMovieId = signal<number | null>(null);
  readonly quickTheaterId = signal<number | null>(null);
  readonly quickDate = signal<string | null>(null);
  readonly quickShowtimeId = signal<number | null>(null);
  readonly quickMovieShowtimes = signal<Showtime[]>([]);

  readonly quickAvailableTheaters = computed(() => {
    const sts = this.quickMovieShowtimes();
    const allTheaters = this.theaters();
    if (!this.quickMovieId() || sts.length === 0) return allTheaters;
    const theaterIds = new Set(sts.map((s) => s.theaterId));
    return allTheaters.filter((t) => theaterIds.has(t.id));
  });

  readonly quickAvailableDates = computed(() => {
    const sts = this.quickMovieShowtimes();
    const theaterId = this.quickTheaterId();
    const movieId = this.quickMovieId();
    if (!theaterId || !movieId) return [];
    const dateMap = new Map<string, string>();
    const dayNames = ['CN', 'T2', 'T3', 'T4', 'T5', 'T6', 'T7'];
    for (const st of sts) {
      if (st.theaterId === theaterId && st.movieId === movieId && this.isUpcomingShowtime(st)) {
        const d = new Date(st.showDate);
        const iso = dayjs(d).format('YYYY-MM-DD');
        if (!dateMap.has(iso)) {
          dateMap.set(iso, `${dayNames[d.getDay()]} - ${d.getDate()}/${d.getMonth() + 1}`);
        }
      }
    }
    return Array.from(dateMap.entries()).map(([iso, label]) => ({ iso, label }));
  });

  readonly quickAvailableShowtimes = computed(() => {
    const sts = this.quickMovieShowtimes();
    const theaterId = this.quickTheaterId();
    const movieId = this.quickMovieId();
    const dateStr = this.quickDate();
    if (!theaterId || !movieId || !dateStr) return [];
    return sts.filter((st) =>
      st.theaterId === theaterId
      && st.movieId === movieId
      && this.isUpcomingShowtime(st)
      && dayjs(st.showDate).format('YYYY-MM-DD') === dateStr);
  });

  onQuickMovieChange(movieId: number | null): void {
    this.quickMovieId.set(movieId);
    this.quickDate.set(null);
    this.quickShowtimeId.set(null);
    this.quickTheaterId.set(null);
    this.quickMovieShowtimes.set([]);

    if (!movieId) return;
    this.showtimeService.getAvailableShowtimeByMovie(movieId).subscribe({
      next: (sts) => {
        this.quickMovieShowtimes.set(sts || []);
        const activeTheaterId = this.selectedTheaterId();
        const avail = this.quickAvailableTheaters();
        if (activeTheaterId && avail.some((t) => t.id === activeTheaterId)) {
          this.onQuickTheaterChange(activeTheaterId);
        } else if (avail.length > 0) {
          this.onQuickTheaterChange(avail[0].id);
        }
      },
    });
  }

  onQuickTheaterChange(theaterId: number | null): void {
    this.quickTheaterId.set(theaterId);
    this.quickDate.set(null);
    this.quickShowtimeId.set(null);

    const dates = this.quickAvailableDates();
    if (dates.length > 0) {
      this.onQuickDateChange(dates[0].iso);
    }
  }

  onQuickDateChange(dateIso: string | null): void {
    this.quickDate.set(dateIso);
    this.quickShowtimeId.set(null);
    const sts = this.quickAvailableShowtimes();
    if (sts.length > 0) {
      this.quickShowtimeId.set(sts[0].id);
    }
  }

  onQuickShowtimeChange(stId: number | null): void {
    this.quickShowtimeId.set(stId);
  }

  submitQuickBooking(): void {
    const stId = this.quickShowtimeId();
    if (stId) {
      this.book.emit(stId);
    }
  }

  formatShowtimeTime(date: Date | string | undefined): string {
    if (!date) return '--:--';
    const formatted = timeFormat(date);
    if (formatted !== '-') return formatted;
    const parsed = dayjs(date);
    return parsed.isValid() ? parsed.format('HH:mm') : '--:--';
  }

  private isUpcomingShowtime(st: Showtime): boolean {
    if (!st.showDate || !st.showTime || st.availableSeats === 0) return false;
    const iso = dayjs(st.showDate).format('YYYY-MM-DD');
    const timeStr = st.showTime.toString().slice(0, 8);
    const dt = dayjs(`${iso}T${timeStr}`);
    return !dt.isValid() || !dt.isBefore(dayjs());
  }
}
