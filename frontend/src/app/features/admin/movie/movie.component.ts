import {
  Component,
  computed,
  inject,
  signal,
  ChangeDetectionStrategy,
} from '@angular/core';
import { NzTableModule, NzTableQueryParams } from 'ng-zorro-antd/table';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzSelectModule } from 'ng-zorro-antd/select';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { LucideAngularModule } from 'lucide-angular';
import { NzModalService } from 'ng-zorro-antd/modal';
import { NzTagComponent } from 'ng-zorro-antd/tag';
import { DatePipe, NgClass } from '@angular/common';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { NzAvatarComponent } from 'ng-zorro-antd/avatar';
import { NzToolTipModule } from 'ng-zorro-antd/tooltip';
import {
  NzListComponent,
  NzListItemComponent,
  NzListItemMetaComponent,
} from 'ng-zorro-antd/list';
import { debouncedSearch } from '@shared/utils/form-utils';
import { NzAlertComponent } from 'ng-zorro-antd/alert';
import { NzSpinModule } from 'ng-zorro-antd/spin';
import { IsDeletedPipe } from '@shared/pipes/is-deleted.pipe';
import { MovieStore } from '@domain/movie/data-access/movie.store';
import { LoadingComponent } from '@shared/components/loading/loading.component';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { HEADER_COLUMNS } from '@core/constants/column';
import { ICON_COLORS } from '@shared/utils/colors';
import { confirmDelete } from '@shared/utils/confirm-delete';

@Component({
  selector: 'app-movie',
  imports: [
    NzTableModule,
    NzInputModule,
    NzSelectModule,
    NzButtonModule,
    LucideAngularModule,
    NzTagComponent,
    DatePipe,
    NzAvatarComponent,
    NzListComponent,
    NzListItemComponent,
    NzListItemMetaComponent,
    NgClass,
    ReactiveFormsModule,
    NzAlertComponent,
NzSpinModule,
NzToolTipModule,
IsDeletedPipe,
    LoadingComponent,
    TranslatePipe,
  ],
  templateUrl: './movie.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [NzModalService],
})
export class MovieComponent {
  private fb = inject(NonNullableFormBuilder);
  private movieStore = inject(MovieStore);
  private modalService = inject(NzModalService);
  private translate = inject(TranslateService);
  private route = inject(ActivatedRoute);
  private router = inject(Router);

  readonly movies = this.movieStore.movies;
  readonly pagination = this.movieStore.pagination;
  readonly loading = this.movieStore.loading;
  readonly error = this.movieStore.error;

  // Local State
  readonly headerColumn = HEADER_COLUMNS.MOVIE;
  readonly ICON_COLORS = ICON_COLORS;
  readonly searchCtrl = this.fb.control('');
  readonly sortCtrl = this.fb.control<'newest' | 'oldest'>('newest');

  readonly activeCount = computed(() => this.movies().filter((m) => !m.isDeleted).length);
  readonly inactiveCount = computed(() => this.movies().filter((m) => m.isDeleted).length);
  readonly statusFilter = signal<'ALL' | 'ACTIVE' | 'INACTIVE'>('ALL');
  readonly visibleMovies = computed(() => {
    const f = this.statusFilter();
    if (f === 'ACTIVE') return this.movies().filter((m) => !m.isDeleted);
    if (f === 'INACTIVE') return this.movies().filter((m) => m.isDeleted);
    return this.movies();
  });

  isSearching = signal(false);
  readonly selectedMovie = this.movieStore.selectedMovie;
  searchResults = computed(() => {
    if (!this.isSearching()) return [];
    const q = (this.searchCtrl.value || '').toLowerCase().trim();
    if (!q) return [];
    return this.movies().filter(
      (m) =>
        m.title.toLowerCase().includes(q) ||
        (m.originalTitle || '').toLowerCase().includes(q),
    );
  });

  constructor() {
    this.sortCtrl.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe(() => this.onSortChange());

    debouncedSearch(this.searchCtrl, 500)
      .pipe(takeUntilDestroyed())
      .subscribe((search) => {
        if (search) {
          this.isSearching.set(true);
          this.movieStore.searchMovies(search);
        } else {
          this.isSearching.set(false);
          this.movieStore.loadMovies({ page: 0, size: 10 });
        }
      });

    const q = this.route.snapshot.queryParamMap.get('q');
    if (q) {
      this.searchCtrl.setValue(q);
      this.isSearching.set(true);
      this.movieStore.searchMovies(q);
    }
  }

  selectMovie(id: number) {
    const movie = this.movies().find((m) => m.id === id);
    if (movie) {
      this.movieStore.setSelectedMovie(movie);
      this.openMovieModal('view', id);
    }
    this.isSearching.set(false);
    this.searchCtrl.setValue('', { emitEvent: false });
  }

  sortParam(): string {
    return this.sortCtrl.value === 'oldest'
      ? 'release_date,asc'
      : 'release_date,desc';
  }

  onSortChange(): void {
    this.movieStore.loadMovies({ page: 0, size: 10, sort: this.sortParam() });
  }

  onQueryParamsChange(params: NzTableQueryParams) {
    const { pageIndex, pageSize } = params;
    this.movieStore.loadMovies({
      page: pageIndex - 1,
      size: pageSize,
      sort: this.sortParam(),
    });
  }

  openMovieModal(mode: 'add' | 'edit' | 'view', id?: string | number) {
    if (mode === 'add') {
      void this.router.navigate(['/admin/movie/new']);
      return;
    }
    void this.router.navigate(['/admin/movie', id], {
      queryParams: mode === 'view' ? { mode: 'view' } : undefined,
    });
  }

  onDelete(id: number) {
    confirmDelete(this.modalService, this.translate, 'movie.deleteTitle', () =>
      this.movieStore.deleteMovie(id),
    );
  }
}
