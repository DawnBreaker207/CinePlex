import {
  Component,
  computed,
  inject,
  signal,
  viewChild,
  ChangeDetectionStrategy,
} from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { NzModalService } from 'ng-zorro-antd/modal';
import { DatePipe } from '@angular/common';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { LucideAngularModule } from 'lucide-angular';
import { NzInputModule } from 'ng-zorro-antd/input';
import { NzSelectModule } from 'ng-zorro-antd/select';
import { NzToolTipModule } from 'ng-zorro-antd/tooltip';
import { NzTableModule, NzTableQueryParams } from 'ng-zorro-antd/table';
import { Router } from '@angular/router';
import { NzAlertComponent } from 'ng-zorro-antd/alert';
import { TheaterStore } from '@domain/theater/data-access/theater.store';
import { FormTheaterComponent } from '@features/admin/theater/form/theater-form.component';
import { AdminDrawerShellComponent } from '@shared/components/admin-drawer-shell/admin-drawer-shell.component';
import { LoadingComponent } from '@shared/components/loading/loading.component';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { HEADER_COLUMNS } from '@core/constants/column';
import { confirmDelete } from '@shared/utils/confirm-delete';
import { debouncedSearch } from '@shared/utils/form-utils';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

@Component({
  selector: 'app-theater',
  imports: [
    NzTableModule,
    NzInputModule,
    NzSelectModule,
    NzButtonModule,
    LucideAngularModule,
    DatePipe,
    NzToolTipModule,
    ReactiveFormsModule,
    NzAlertComponent,
    LoadingComponent,
    AdminDrawerShellComponent,
    FormTheaterComponent,
    TranslatePipe,
  ],
  providers: [NzModalService],
  templateUrl: './theater.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TheaterComponent {
  private modalService = inject(NzModalService);
  private router = inject(Router);
  private theaterStore = inject(TheaterStore);
  private translate = inject(TranslateService);
  private fb = inject(NonNullableFormBuilder);

  readonly theaterFormRef = viewChild(FormTheaterComponent);
  readonly headerColumn = HEADER_COLUMNS.THEATER;
  theaters = this.theaterStore.theaters;
  pagination = this.theaterStore.pagination;
  loading = this.theaterStore.loading;
  error = this.theaterStore.error;

  readonly drawerVisible = signal(false);
  readonly drawerMode = signal<'add' | 'edit' | 'view'>('add');
  readonly drawerTheaterId = signal<number | null>(null);
  readonly drawerDirty = signal(false);

  readonly drawerTitle = computed(() => {
    const m = this.drawerMode();
    if (m === 'add') return this.translate.instant('common.add');
    if (m === 'edit') return this.translate.instant('common.edit');
    return this.translate.instant('common.viewDetail');
  });

  searchCtrl = this.fb.control('');
  sortCtrl = this.fb.control('newest');
  private readonly searchQuery = signal('');

  constructor() {
    debouncedSearch(this.searchCtrl, 300)
      .pipe(takeUntilDestroyed())
      .subscribe((q) => this.searchQuery.set(q));
  }

  filteredTheaters = computed(() => {
    const list = this.theaters();
    const q = this.searchQuery().toLowerCase().trim();
    const sort = this.sortCtrl.value || 'newest';
    let result = q
      ? list.filter(
          (t) => t.name.toLowerCase().includes(q) || t.location.toLowerCase().includes(q),
        )
      : list;
    if (sort === 'oldest') result = [...result].reverse();
    return result;
  });

  openModal(mode: 'add' | 'edit' | 'view', id?: number) {
    this.drawerMode.set(mode);
    this.drawerTheaterId.set(id ?? null);
    this.drawerDirty.set(false);
    this.drawerVisible.set(true);
  }

  onDrawerSaved(): void {
    this.drawerVisible.set(false);
    this.drawerDirty.set(false);
  }

  submitDrawer(): void {
    this.theaterFormRef()?.submit();
  }

  onQueryParamsChange(params: NzTableQueryParams) {
    this.theaterStore.loadTheaters({ page: params.pageIndex - 1, size: params.pageSize });
  }

  goRooms(id: number) {
    this.router.navigate(['/admin/theater', id, 'rooms']);
  }

  onDelete(id: number) {
    confirmDelete(this.modalService, this.translate, 'theater.deleteTitle', () =>
      this.theaterStore.deleteTheater(id),
    );
  }
}
