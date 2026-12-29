import {
  Component,
  inject,
  output,
  signal,
  ChangeDetectionStrategy,
} from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzAlertModule } from 'ng-zorro-antd/alert';
import { LucideAngularModule } from 'lucide-angular';
import { NzSpinComponent } from 'ng-zorro-antd/spin';
import { MovieService, TMDBMovie } from '@domain/movie/data-access/movie.service';
import { TranslatePipe } from '@ngx-translate/core';
import { errorMessage } from '@shared/utils/error.helper';

@Component({
  selector: 'app-movie-form-api',
  imports: [
    ReactiveFormsModule,
    DatePipe,
    NzInputModule,
    NzButtonModule,
    NzAlertModule,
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

  readonly movieSelected = output<TMDBMovie>();

  searchCtrl = this.fb.control('');
  searchResults = signal<TMDBMovie[]>([]);
  isLoading = signal<boolean>(false);
  errorMsg = signal<string | null>(null);

  onSearch() {
    const query = this.searchCtrl.value?.trim();
    if (!query) {
      this.searchResults.set([]);
      this.errorMsg.set(null);
      return;
    }
    this.isLoading.set(true);
    this.errorMsg.set(null);
    this.movieService.searchMovies(query).subscribe({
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
    this.movieSelected.emit(movie);
  }
}
