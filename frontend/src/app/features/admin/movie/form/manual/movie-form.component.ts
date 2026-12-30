import {
  Component,
  DestroyRef,
  effect,
  inject,
  Injector,
  OnInit,
  signal,
  ChangeDetectionStrategy,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import {
  NonNullableFormBuilder,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { NzModalService } from 'ng-zorro-antd/modal';
import { map, take } from 'rxjs';
import { NzAutosizeDirective, NzInputDirective } from 'ng-zorro-antd/input';
import { NzFormModule } from 'ng-zorro-antd/form';
import { NzOptionComponent, NzSelectComponent } from 'ng-zorro-antd/select';
import { NzDatePickerComponent } from 'ng-zorro-antd/date-picker';
import { NzButtonComponent } from 'ng-zorro-antd/button';
import { NzAlertComponent } from 'ng-zorro-antd/alert';
import { NzSpinModule } from 'ng-zorro-antd/spin';
import { LucideAngularModule } from 'lucide-angular';
import { MovieService, TMDBMovie, TMDBMovieDetail } from '@domain/movie/data-access/movie.service';
import { environment } from '@env/environment';
import { MovieStore } from '@domain/movie/data-access/movie.store';
import { Movie, MovieRequest } from '@domain/movie/models/movie.model';
import {
  FormMovieAPIComponent,
  TmdbLanguage,
} from '@features/admin/movie/form/api/api-form.component';
import { UploadService } from '@core/services/io/upload.service';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  disableForm,
  markFormTouched,
  watchSaveState,
} from '@shared/utils/form-utils';
import { confirmDiscardChanges } from '@shared/utils/confirm-discard';

type TMDBFormMovie = Omit<TMDBMovieDetail, 'genres' | 'poster_path' | 'backdrop_path'> & {
  poster_path: string;
  backdrop_path: string;
  genres: string[];
};

@Component({
  selector: 'app-movie-form',
  imports: [
    NzInputDirective,
    ReactiveFormsModule,
    NzFormModule,
    NzSelectComponent,
    NzOptionComponent,
    NzDatePickerComponent,
    NzButtonComponent,
    NzAutosizeDirective,
    NzAlertComponent,
    NzSpinModule,
    LucideAngularModule,
    FormMovieAPIComponent,
    TranslatePipe,
  ],
  providers: [NzModalService],
  templateUrl: './movie-form.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    '(keydown)': 'onKeyDown($event)',
  },
})
export class FormMovieComponent implements OnInit {
  private fb = inject(NonNullableFormBuilder);
  private movieStore = inject(MovieStore);
  private injector = inject(Injector);
  private movieService = inject(MovieService);
  private uploadService = inject(UploadService);
  private modalService = inject(NzModalService);
  private translate = inject(TranslateService);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private destroyRef = inject(DestroyRef);

  mode: 'add' | 'edit' | 'view' = 'add';
  movieId: number | null = null;
  form!: FormGroup<{
    id: FormControl<string>;
    title: FormControl<string>;
    originalTitle: FormControl<string>;
    poster: FormControl<string>;
    backdrop: FormControl<string>;
    overview: FormControl<string>;
    duration: FormControl<number | null>;
    language: FormControl<string>;
    country: FormControl<string>;
    genres: FormControl<string[]>;
    releaseDate: FormControl<Date | null>;
    imdbId: FormControl<string>;
    filmId: FormControl<string | null>;
  }>;
  imageBase = environment.tmdbImageUrl;

  readonly loading = this.movieStore.loadingDetails;
  readonly saving = this.movieStore.saving;
  readonly error = this.movieStore.error;

  readonly submitting = signal(false);
  readonly uploading = signal(false);
  readonly posterBroken = signal(false);
  readonly showTmdbPanel = signal(false);
  readonly tmdbLanguage = signal<TmdbLanguage>('en-US');
  private initialFormValue: MovieRequest | null = null;
  private patched = false;

  ngOnInit() {
    this.initForm();
    this.form.controls.poster.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.posterBroken.set(false));

    const idParam = this.route.snapshot.paramMap.get('id');
    const queryMode = this.route.snapshot.queryParamMap.get('mode');
    if (idParam) {
      const parsed = Number(idParam);
      this.movieId = Number.isFinite(parsed) ? parsed : null;
      this.mode = queryMode === 'view' ? 'view' : 'edit';
    } else {
      this.mode = 'add';
      this.showTmdbPanel.set(true);
    }

    watchSaveState(
      this.injector,
      this.saving,
      this.error,
      () => {
        if (!this.submitting()) return;
        this.submitting.set(false);
        this.form.markAsPristine();
        void this.router.navigate(['/admin/movie']);
      },
      () => {
        if (!this.submitting()) return;
        this.submitting.set(false);
      },
    );

    if (this.mode !== 'add' && this.movieId) {
      this.movieStore.loadMovie(this.movieId);
      effect(
        () => {
          const movie = this.movieStore.selectedMovie();
          if (movie && movie.id === this.movieId && !this.patched) {
            this.patched = true;
            this.patchFormValue(movie);
            this.initialFormValue = this.form.getRawValue() as MovieRequest;
            if (this.mode === 'view') {
              disableForm(this.form);
            }
          }
        },
        { injector: this.injector },
      );
    } else {
      this.initialFormValue = this.form.getRawValue() as MovieRequest;
    }
  }

  onKeyDown(event: KeyboardEvent): void {
    if (this.mode === 'view') return;
    if ((event.ctrlKey || event.metaKey) && event.key === 'Enter') {
      event.preventDefault();
      this.submit();
    }
  }

  hasData(): boolean {
    if (this.mode === 'view') return false;
    if (!this.initialFormValue) return this.form.dirty;
    return (
      this.form.dirty ||
      JSON.stringify(this.initialFormValue) !== JSON.stringify(this.form.getRawValue())
    );
  }

  goBack(): void {
    if (this.hasData()) {
      confirmDiscardChanges(this.modalService, this.translate, () => {
        void this.router.navigate(['/admin/movie']);
      });
      return;
    }
    void this.router.navigate(['/admin/movie']);
  }

  switchToEdit(): void {
    this.mode = 'edit';
    this.form.enable();
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { mode: null },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  }

  initForm() {
    this.form = this.fb.group({
      id: [''],
      title: ['', Validators.required],
      originalTitle: ['', Validators.required],
      poster: ['', Validators.required],
      backdrop: [''],
      overview: ['', Validators.required],
      duration: [
        null as number | null,
        [Validators.required, Validators.min(1)],
      ],
      language: ['', Validators.required],
      country: ['', Validators.required],
      genres: [[] as string[], Validators.required],
      releaseDate: [null as Date | null, Validators.required],
      imdbId: [''],
      filmId: [null as string | null],
    });
  }

  private patchFormValue(movie: Movie) {
    this.form.patchValue({
      title: movie.title,
      originalTitle: movie.originalTitle,
      poster: movie.poster,
      backdrop: movie.backdrop,
      overview: movie.overview,
      duration: movie.duration,
      language: movie.language,
      country: movie.country,
      genres: movie.genres,
      releaseDate: movie.releaseDate,
      imdbId: movie.imdbId,
      filmId: movie.filmId,
    });
  }

  onPosterFile(event: Event) {
    const file = (event.target as HTMLInputElement).files?.[0];
    if (!file) return;
    this.uploading.set(true);
    this.uploadService.uploadAssets(file).subscribe({
      next: (url) => {
        this.form.controls.poster.setValue(url);
        this.form.markAsDirty();
        this.uploading.set(false);
      },
      error: () => this.uploading.set(false),
    });
  }

  submit() {
    if (this.mode === 'view') return;
    if (!this.form.valid || this.submitting()) {
      markFormTouched(this.form);
      return;
    }

    this.submitting.set(true);
    const movieData = this.form.getRawValue() as MovieRequest;

    if (this.mode === 'edit' && this.movieId) {
      this.movieStore.updateMovie({ id: this.movieId, movie: movieData });
    } else if (this.mode === 'add') {
      this.movieStore.createMovie(movieData);
    }
  }

  onTmdbMovieSelected(selectMovie: TMDBMovie) {
    this.showTmdbPanel.set(false);
    this.movieService
      .getMovieDetails(selectMovie.id, this.tmdbLanguage())
      .pipe(
        map((movie: TMDBMovieDetail) => ({
          ...movie,
          poster_path: movie.poster_path
            ? `${this.imageBase}/${movie.poster_path}`
            : '',
          backdrop_path: movie.backdrop_path
            ? `${this.imageBase}/${movie.backdrop_path}`
            : '',
          genres: movie.genres
            ? movie.genres.map((g) => g.name.replace(/^Phim\s/i, ''))
            : [],
        })),
        take(1),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (result: TMDBFormMovie) => {
          this.form.patchValue({
            title: result.title,
            originalTitle: result.original_title,
            poster: result.poster_path,
            backdrop: result.backdrop_path,
            overview: result.overview,
            duration: result.runtime,
            language: result.original_language,
            country: result.origin_country[0],
            genres: result.genres,
            releaseDate: new Date(result.release_date),
            imdbId: result.imdb_id,
            filmId: String(result.id),
          });
          this.form.markAsDirty();
        },
        error: () => {
          // Handled by global HTTP error interceptor.
        },
      });
  }
}
