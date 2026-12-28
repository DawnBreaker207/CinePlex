import {
  Component,
  computed,
  effect,
  inject,
  input,
  output,
} from '@angular/core';
import { ChangeDetectionStrategy } from '@angular/core';
import { NzImageModule } from 'ng-zorro-antd/image';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { NzButtonComponent } from 'ng-zorro-antd/button';
import { NzWaveDirective } from 'ng-zorro-antd/core/wave';
import { CommonModule } from '@angular/common';
import { CountdownComponent } from '@features/client/reservation/components/countdown/countdown.component';
import { MovieStore } from '@domain/movie/data-access/movie.store';
import { TheaterStore } from '@domain/theater/data-access/theater.store';
import { ShowtimeStore } from '@domain/showtime/data-access/showtime.store';
import { timeFormat } from '@shared/utils/date.helper';
import { TranslatePipe } from '@ngx-translate/core';
import { SeatStore } from '@features/client/reservation/components/seat/seat.store';

@Component({
  selector: 'app-detail-film',
  imports: [
    NzImageModule,
    NzIconModule,
    NzButtonComponent,
    NzWaveDirective,
    CommonModule,
    CountdownComponent,
    TranslatePipe,
  ],
  templateUrl: './detail-film.component.html',
  styleUrl: './detail-film.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DetailFilmComponent {
  private movieStore = inject(MovieStore);
  private theaterStore = inject(TheaterStore);
  private showtimeStore = inject(ShowtimeStore);
  readonly seatStore = inject(SeatStore);

  index = input<number>(0);
  steps = input<number[]>([]);
  paymentLoading = input(false);
  holdingSeats = input(false);
  stepChange = output<number>();
  confirm = output<void>();
  pay = output<void>();

  readonly movie = this.movieStore.selectedMovie;
  readonly theater = this.theaterStore.selectedTheater;
  readonly showtime = this.showtimeStore.selectedShowtime;

  readonly selectedSeatNumbers = computed(() =>
    this.seatStore.selectedSeats().map((s) => s.seatNumber.replace(/\s+/g, '')),
  );

  private lastLoadedMovieId: number | null = null;

  constructor() {
    effect(() => {
      const movieId = this.showtime()?.movieId;
      // Skip redundant reloads if this effect re-runs for the same movie.
      if (movieId && movieId !== this.lastLoadedMovieId) {
        this.lastLoadedMovieId = movieId as number;
        this.movieStore.loadMovie(movieId as number);
      }
    });
  }

  emitConfirm() {
    this.confirm.emit();
  }

  prevStep() {
    this.stepChange.emit(this.index() - 1);
  }

  emitPay() {
    this.pay.emit();
  }

  protected readonly timeFormat = timeFormat;
}
