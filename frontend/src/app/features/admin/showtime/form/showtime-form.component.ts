import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  effect,
  inject,
  Injector,
  input,
  OnInit,
  output,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  FormControl,
  FormGroup,
  FormsModule,
  NonNullableFormBuilder,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { DatePipe, SlicePipe } from '@angular/common';
import { NzFormModule } from 'ng-zorro-antd/form';
import { NzDatePickerModule } from 'ng-zorro-antd/date-picker';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzSelectModule } from 'ng-zorro-antd/select';
import { NzTimePickerModule } from 'ng-zorro-antd/time-picker';
import { NzInputNumberModule } from 'ng-zorro-antd/input-number';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { LucideAngularModule } from 'lucide-angular';
import { TheaterStore } from '@domain/theater/data-access/theater.store';
import { ShowtimeStore } from '@domain/showtime/data-access/showtime.store';
import { MovieStore } from '@domain/movie/data-access/movie.store';
import { Movie } from '@domain/movie/models/movie.model';
import {
  Showtime,
  ShowtimeRequest,
} from '@domain/showtime/models/showtime.model';
import {
  formatDate,
  formatTime,
  timeFormatDay,
} from '@shared/utils/date.helper';
import { RoomService } from '@domain/theater/data-access/room.service';
import { Room } from '@domain/theater/models/room.model';
import { TranslatePipe } from '@ngx-translate/core';
import { CurrencyFormatPipe } from '@shared/pipes/currency-format.pipe';
import {
  debouncedSearch,
  disableForm,
  markFormTouched,
  watchSaveState,
} from '@shared/utils/form-utils';

@Component({
  selector: 'app-form',
  imports: [
    ReactiveFormsModule,
    DatePipe,
    FormsModule,
    NzDatePickerModule,
    NzFormModule,
    NzInputModule,
    NzSelectModule,
    NzTimePickerModule,
    LucideAngularModule,
    NzInputNumberModule,
    NzButtonModule,
    SlicePipe,
    CurrencyFormatPipe,
    TranslatePipe,
  ],
  templateUrl: './showtime-form.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class FormShowtimeComponent implements OnInit {
  private fb = inject(NonNullableFormBuilder);
  private roomService = inject(RoomService);
  private theaterStore = inject(TheaterStore);
  private showtimeStore = inject(ShowtimeStore);
  private movieStore = inject(MovieStore);
  private injector = inject(Injector);
  private destroyRef = inject(DestroyRef);

  readonly mode = input<'add' | 'edit' | 'view'>('add');
  readonly showtimeId = input<number | null>(null);
  readonly active = input<boolean>(true);

  readonly saved = output<void>();
  readonly dirtyChange = output<boolean>();

  readonly submitting = signal(false);
  form!: FormGroup<{
    movieId: FormControl<number | null>;
    moviePosterUrl: FormControl<string>;
    theaterId: FormControl<number | null>;
    roomId: FormControl<number | null>;
    showDate: FormControl<Date | null>;
    showTime: FormControl<Date | null>;
    price: FormControl<number | null>;
    totalSeats: FormControl<number | null>;
  }>;
  searchCtrl = this.fb.control('');
  readonly rooms = signal<Room[]>([]);

  theaters = this.theaterStore.theaters;
  searchMovie = this.movieStore.movies;
  isSearching = signal(false);
  private patchedId: number | null = null;
  selectedMovie = signal<Movie | null>(null);
  searchResults = computed(() => {
    return this.isSearching() && this.searchCtrl.value
      ? this.searchMovie()
      : [];
  });

  ngOnInit() {
    this.initForm();
    this.theaterStore.loadTheaters({ page: 0, size: 100 });

    watchSaveState(
      this.injector,
      this.showtimeStore.saving,
      this.showtimeStore.error,
      () => {
        if (!this.submitting()) return;
        this.submitting.set(false);
        this.form.markAsPristine();
        this.dirtyChange.emit(false);
        this.saved.emit();
      },
      () => {
        if (!this.submitting()) return;
        this.submitting.set(false);
      },
    );

    effect(
      () => {
        const active = this.active();
        const mode = this.mode();
        const id = this.showtimeId();
        if (!active) return;

        this.form.enable({ emitEvent: false });
        if (mode === 'add') {
          this.patchedId = null;
          this.selectedMovie.set(null);
          this.searchCtrl.setValue('', { emitEvent: false });
          this.isSearching.set(false);
          this.form.reset({
            movieId: null,
            moviePosterUrl: '',
            theaterId: null,
            roomId: null,
            showDate: null,
            showTime: null,
            price: null,
            totalSeats: null,
          }, { emitEvent: false });
          this.form.markAsPristine();
          this.dirtyChange.emit(false);
        } else if (id) {
          this.showtimeStore.loadShowtime(id);
        }
      },
      { injector: this.injector },
    );

    effect(
      () => {
        const mode = this.mode();
        const id = this.showtimeId();
        const showtime = this.showtimeStore.selectedShowtime();
        if (mode !== 'add' && id && showtime && showtime.id === id && this.patchedId !== id) {
          this.patchedId = id;
          this.patchFormValue(showtime);
          this.form.markAsPristine();
          this.dirtyChange.emit(false);
          if (mode === 'view') {
            disableForm(this.form);
          }
        }
      },
      { injector: this.injector },
    );

    this.search();
  }

  search() {
    debouncedSearch(this.searchCtrl, 300)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((search) => {
        if (search) {
          this.isSearching.set(true);
          this.movieStore.searchMovies(search);
        } else {
          this.isSearching.set(false);
        }
      });
  }

  clearSelectedMovie() {
    this.selectedMovie.set(null);
    this.form.controls.movieId.setValue(null);
    this.form.markAsDirty();
    this.dirtyChange.emit(true);
  }

  selectMovie(movie: Movie) {
    const movieResult =
      this.searchMovie().find((m) => m.id === movie?.id) ?? null;
    this.form.patchValue({
      movieId: movie.id,
      moviePosterUrl: movie.poster,
    });
    this.form.markAsDirty();
    this.dirtyChange.emit(true);
    this.selectedMovie.set(movieResult);
    this.isSearching.set(false);
    this.searchCtrl.setValue('', { emitEvent: false });
  }

  initForm() {
    this.form = this.fb.group({
      movieId: [null as number | null, Validators.required],
      moviePosterUrl: [''],
      theaterId: [null as number | null, Validators.required],
      roomId: [null as number | null],
      showDate: [null as Date | null, Validators.required],
      showTime: [null as Date | null, Validators.required],
      price: [null as number | null, [Validators.required, Validators.min(1)]],
      totalSeats: [
        null as number | null,
        [Validators.required, Validators.min(1)],
      ],
    });
    this.form.controls.theaterId.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((theaterId) => this.loadRooms(theaterId));
    this.form.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        if (this.form.dirty) this.dirtyChange.emit(true);
      });
  }

  loadRooms(theaterId: number | null) {
    this.rooms.set([]);
    this.form.controls.roomId.setValue(null, { emitEvent: false });
    if (!theaterId) return;
    this.roomService.getByTheater(theaterId).subscribe({
      next: (rooms) => this.rooms.set(rooms),
      error: () => this.rooms.set([]),
    });
  }

  onRoomChange(roomId: number | null) {
    const room = this.rooms().find((r) => r.id === roomId);
    if (room?.totalSeats) {
      this.form.controls.totalSeats.setValue(room.totalSeats);
    }
  }

  private patchFormValue(showtime: Showtime) {
    this.loadRooms(showtime.theaterId);
    this.form.patchValue({
      theaterId: showtime.theaterId,
      movieId: showtime.movieId,
      moviePosterUrl: showtime.moviePosterUrl,
      price: showtime.price,
      totalSeats: showtime.totalSeats,
      showDate: showtime.showDate,
      showTime: timeFormatDay(showtime.showTime) as unknown as Date,
    });
  }

  submit() {
    if (this.mode() === 'view') return;
    if (this.form.invalid || this.submitting()) {
      markFormTouched(this.form);
      return;
    }

    this.submitting.set(true);
    const { showDate, showTime, roomId: _roomId, ...rest } = this.form.getRawValue();
    const showtimeData = {
      ...rest,
      showDate: showDate ? formatDate(showDate) : null,
      showTime: showTime ? formatTime(showTime) : null,
    } as unknown as ShowtimeRequest;

    const id = this.showtimeId();
    if (this.mode() === 'edit' && id) {
      this.showtimeStore.updateShowtime({
        id,
        showtime: showtimeData,
      });
    } else {
      this.showtimeStore.createShowtime(showtimeData);
    }
  }
}
