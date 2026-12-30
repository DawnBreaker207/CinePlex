import {
  Component,
  input,
  output,
  ChangeDetectionStrategy,
} from '@angular/core';
import { RouterLink } from '@angular/router';
import { NzTypographyModule } from 'ng-zorro-antd/typography';
import { Movie } from '@domain/movie/models/movie.model';
import { TranslatePipe } from '@ngx-translate/core';
import { ImgFallbackDirective } from '@shared/directives/img-fallback.directive';

@Component({
  selector: 'app-movie-item',
  imports: [
    RouterLink,
    NzTypographyModule,
    TranslatePipe,
    ImgFallbackDirective,
  ],
  templateUrl: './movie-item.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MovieItemComponent {
  movie = input.required<Movie>();
  canBook = input(true);
  selectMovie = output<number>();

  onSelectMovie(id: number) {
    if (!this.canBook()) return;
    this.selectMovie.emit(id);
  }
}
