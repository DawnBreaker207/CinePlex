import {
  Component,
  effect,
  inject,
  output,
  signal,
  ChangeDetectionStrategy,
} from '@angular/core';
import { FormsModule, NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzAlertModule } from 'ng-zorro-antd/alert';
import { NzSelectModule } from 'ng-zorro-antd/select';
import { LucideAngularModule } from 'lucide-angular';
import { NzSpinComponent } from 'ng-zorro-antd/spin';
import { MovieService, TMDBMovie } from '@domain/movie/data-access/movie.service';
import { SettingsService } from '@core/services/ui/settings.service';
import { TranslatePipe } from '@ngx-translate/core';
import { errorMessage } from '@shared/utils/error.helper';

export type TmdbLanguage = 'en-US' | 'vi-VN';

@Component({
  selector: 'app-movie-form-api',
  imports: [
    FormsModule,
    ReactiveFormsModule,
    DatePipe,
    NzInputModule,
    NzButtonModule,
    NzAlertModule,
    NzSelectModule,
    LucideAngularModule,
    NzSpinComponent,
    TranslatePipe,
  ],
  templateUrl: './api-form.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class FormMovieAPIComponent {
  private fb = inject(NonNullableFormBuilder);
  private movieService = inject(MovieService);
  private settings = inject(SettingsService);

  readonly movieSelected = output<TMDBMovie>();
  readonly languageChanged = output<TmdbLanguage>();

  readonly tmdbLanguage = signal<TmdbLanguage>(
    this.settings.lang() === 'vi' ? 'vi-VN' : 'en-US',
  );
  searchCtrl = this.fb.control('');
  searchResults = signal<TMDBMovie[]>([]);
  isLoading = signal<boolean>(false);
  errorMsg = signal<string | null>(null);

  constructor() {
    effect(() => {
      const synced: TmdbLanguage = this.settings.lang() === 'vi' ? 'vi-VN' : 'en-US';
      this.tmdbLanguage.set(synced);
      this.languageChanged.emit(synced);
    });
  }

  onLanguageChange(lang: TmdbLanguage): void {
    this.tmdbLanguage.set(lang);
    this.languageChanged.emit(lang);
    if (this.searchCtrl.value?.trim()) {
      this.onSearch();
    }
  }

  onSearch() {
    const query = this.searchCtrl.value?.trim();
    if (!query) {
      this.searchResults.set([]);
      this.errorMsg.set(null);
      return;
    }
    this.isLoading.set(true);
    this.errorMsg.set(null);
    this.movieService.searchMovies(query, this.tmdbLanguage()).subscribe({
      next: (res) => {
        this.isLoading.set(false);
        this.searchResults.set(res);
      },
      error: (err) => {
        this.isLoading.set(false);
        this.errorMsg.set(errorMessage(err));
      },
    });
  }

  selectMovie(movie: TMDBMovie) {
    this.languageChanged.emit(this.tmdbLanguage());
    this.movieSelected.emit(movie);
  }
}
