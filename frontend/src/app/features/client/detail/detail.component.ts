import {
  Component,
  computed,
  ElementRef,
  inject,
  input,
  linkedSignal,
  numberAttribute,
  OnInit,
  viewChild,
  ChangeDetectionStrategy,
} from '@angular/core';
import { Router } from '@angular/router';
import { DatePipe } from '@angular/common';
import { AuthStore } from '@core/auth/auth.store';
import { ReservationStore } from '@features/client/reservation/reservation.store';
import { NzTabsModule } from 'ng-zorro-antd/tabs';
import { NzAvatarModule } from 'ng-zorro-antd/avatar';
import { NzRateModule } from 'ng-zorro-antd/rate';
import { FormsModule } from '@angular/forms';
import { MovieStore } from '@domain/movie/data-access/movie.store';
import { LoadingComponent } from '@shared/components/loading/loading.component';
import { NzSkeletonModule } from 'ng-zorro-antd/skeleton';
import { ShowtimeStore } from '@domain/showtime/data-access/showtime.store';
import { TheaterStore } from '@domain/theater/data-access/theater.store';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzToolTipModule } from 'ng-zorro-antd/tooltip';
import { TranslatePipe } from '@ngx-translate/core';
import dayjs from 'dayjs';
import {
  CinemaGroup,
  ShowtimeSectionComponent,
} from '@features/client/detail/components/showtime-section/showtime-section.component';
import { DetailHeaderComponent } from '@features/client/detail/components/detail-header/detail-header.component';
import { MovieReviewsPanelComponent } from '@features/client/detail/components/movie-reviews-panel/movie-reviews-panel.component';

interface Review {
  user: string;
  avatar: string;
  rating: number;
  comment: string;
  date: string;
}

@Component({
  selector: 'app-detail',
  imports: [
    DatePipe,
    NzTabsModule,
    NzAvatarModule,
    NzRateModule,
    FormsModule,
    LoadingComponent,
    NzSkeletonModule,
    TranslatePipe,
    NzIconModule,
    NzButtonModule,
    NzToolTipModule,
    DetailHeaderComponent,
    ShowtimeSectionComponent,
    MovieReviewsPanelComponent,
  ],
  templateUrl: './detail.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DetailComponent implements OnInit {
  private authStore = inject(AuthStore);
  private movieStore = inject(MovieStore);
  private showtimeStore = inject(ShowtimeStore);
  private theaterStore = inject(TheaterStore);
  private router = inject(Router);
  private reservationStore = inject(ReservationStore);

  id = input(0, { transform: numberAttribute });
  selectedDate = linkedSignal({
    source: this.id,
    computation: () => dayjs().startOf('day').toDate(),
  });
  // Real store flag — can't get stuck true when a movie has zero showtimes.
  showtimesLoading = this.showtimeStore.loading;

  movie = computed(() => {
    const id = this.id();
    return id ? this.movieStore.getMovieById(id) : null;
  });

  allShowtimes = this.showtimeStore.showtimes;
  allTheaters = this.theaterStore.theaters;
  selectedTheaterId = this.theaterStore.selectedTheaterId;

  dates = computed(() => {
    return Array.from({ length: 7 }).map((_, i) =>
      dayjs().add(i, 'day').toDate(),
    );
  });

  showtimes = computed<CinemaGroup[]>(() => {
    const movie = this.movie();
    const showtimes = this.allShowtimes();
    const theaters = this.allTheaters();
    const currentTheaterId = this.selectedTheaterId();
    const date = this.selectedDate();

    if (!movie || !showtimes.length) return [];

    const filtered = showtimes.filter(
      (st) =>
        st.movieId === movie.id &&
        dayjs(st.showDate).isSame(date, 'day') &&
        (!currentTheaterId || st.theaterId === currentTheaterId),
    );
    if (filtered.length === 0) return [];

    const groupTheater = new Map<number, CinemaGroup>();

    filtered.forEach((st) => {
      const theater = theaters.find((t) => t.id === st.theaterId);
      if (theater) {
        if (!groupTheater.has(theater.id)) {
          groupTheater.set(theater.id, {
            id: theater.id,
            name: theater.name,
            showtimes: [],
          });
        }
        groupTheater.get(theater.id)!.showtimes.push({
          id: st.id,
          time: st.showTime.toString().substring(0, 5),
          roomName: st.roomName,
          availableSeats: st.availableSeats ?? -1,
          totalSeats: st.totalSeats || 100,
        });
      }
    });
    return Array.from(groupTheater.values()).map((group) => ({
      ...group,
      showtimes: [...group.showtimes].sort((a, b) => a.time.localeCompare(b.time)),
    }));
  });

  private showtimesSection = viewChild('showtimesSection', { read: ElementRef });

  scrollToShowtimes(): void {
    this.showtimesSection()?.nativeElement?.scrollIntoView({
      behavior: 'smooth',
      block: 'start',
    });
  }

  bookShowtime(sel: { showtimeId: number; theaterId: number }): void {
    const user = this.authStore.jwt();
    if (!user) {
      this.router.navigate(['/login'], {
        queryParams: { returnUrl: `/movie/detail/${this.id()}` },
      });
      return;
    }
    this.reservationStore.initReservation({
      reservationId: '',
      userId: user.userId,
      showtimeId: sel.showtimeId,
      theaterId: sel.theaterId,
    });
  }

  ngOnInit() {
    const id = this.id();
    if (id) {
      this.movieStore.loadMovie(id);
      this.showtimeStore.loadShowtimesByMovieId({
        movieId: id,
        page: 0,
        size: 100,
      });
      if (this.allTheaters().length === 0) {
        this.theaterStore.loadTheaters({ page: 0, size: 100 });
      }
    }
  }

  selectDate(date: Date) {
    this.selectedDate.set(date);
  }

  reviews: Review[] = [];
}
