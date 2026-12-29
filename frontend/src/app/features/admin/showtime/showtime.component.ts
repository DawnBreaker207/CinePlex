import {
  Component,
  computed,
  effect,
  inject,
  Injector,
  OnInit,
  signal,
  viewChild,
  ChangeDetectionStrategy,
} from '@angular/core';
import { NzModalModule, NzModalService } from 'ng-zorro-antd/modal';
import { NzInputModule } from 'ng-zorro-antd/input';
import { DatePipe, DecimalPipe } from '@angular/common';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { LucideAngularModule } from 'lucide-angular';
import { NzSelectModule } from 'ng-zorro-antd/select';
import {
  NzTableModule,
  NzTableQueryParams,
} from 'ng-zorro-antd/table';
import { NzWaveModule } from 'ng-zorro-antd/core/wave';
import { NzSpinModule } from 'ng-zorro-antd/spin';
import { NzAlertModule } from 'ng-zorro-antd/alert';
import {
  FormControl,
  FormGroup,
  FormsModule,
  NonNullableFormBuilder,
  ReactiveFormsModule,
} from '@angular/forms';
import { NzFormModule } from 'ng-zorro-antd/form';
import { NzDatePickerModule } from 'ng-zorro-antd/date-picker';
import { NzTagModule } from 'ng-zorro-antd/tag';
import { NzTooltipModule } from 'ng-zorro-antd/tooltip';
import { NzProgressModule } from 'ng-zorro-antd/progress';
import { ICON_COLORS, CHART_COLORS } from '@shared/utils/colors';
import { confirmDelete } from '@shared/utils/confirm-delete';
import { ShowtimeStore } from '@domain/showtime/data-access/showtime.store';
import { ShowtimeService } from '@domain/showtime/data-access/showtime.service';
import {
  CounterOpsService,
  ShowtimeCancelImpactDto,
} from '@domain/reservation/data-access/counter-ops.service';
import { ToastService } from '@core/services/ui/toast.service';
import { TheaterStore } from '@domain/theater/data-access/theater.store';
import { formatDate, timeFormat } from '@shared/utils/date.helper';
import { FormShowtimeComponent } from '@features/admin/showtime/form/showtime-form.component';
import { AdminDrawerShellComponent } from '@shared/components/admin-drawer-shell/admin-drawer-shell.component';
import { LoadingComponent } from '@shared/components/loading/loading.component';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { HEADER_COLUMNS } from '@core/constants/column';

@Component({
  selector: 'app-showtime',
  imports: [
    DatePipe,
    DecimalPipe,
    NzButtonModule,
    LucideAngularModule,
    NzSelectModule,
    NzTableModule,
    NzWaveModule,
    NzSpinModule,
    NzAlertModule,
    ReactiveFormsModule,
    NzFormModule,
    FormsModule,
    NzDatePickerModule,
    NzModalModule,
    NzInputModule,
    NzTagModule,
    NzTooltipModule,
    NzProgressModule,
    LoadingComponent,
    AdminDrawerShellComponent,
    FormShowtimeComponent,
    TranslatePipe,
  ],
  templateUrl: './showtime.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [NzModalService],
})
export class ShowtimeComponent implements OnInit {
  protected readonly timeFormat = timeFormat;
private modalService = inject(NzModalService);
private showtimeStore = inject(ShowtimeStore);
private showtimeService = inject(ShowtimeService);
private counterOps = inject(CounterOpsService);
private toast = inject(ToastService);
private theaterStore = inject(TheaterStore);
private injector = inject(Injector);
private fb = inject(NonNullableFormBuilder);
private translate = inject(TranslateService);

  readonly showtimeFormRef = viewChild(FormShowtimeComponent);
  readonly drawerVisible = signal(false);
  readonly drawerMode = signal<'add' | 'edit' | 'view'>('add');
  readonly drawerShowtimeId = signal<number | null>(null);
  readonly drawerDirty = signal(false);

  readonly cancelModalVisible = signal(false);
  readonly cancelTargetId = signal<number | null>(null);
  readonly cancelImpact = signal<ShowtimeCancelImpactDto | null>(null);
  readonly cancelReasonPreset = signal('Sự cố kỹ thuật máy chiếu / âm thanh');
  readonly cancelReasonDetail = signal('');
  readonly canceling = signal(false);
  readonly cancelPresets = [
    'Sự cố kỹ thuật máy chiếu / âm thanh',
    'Mất điện đột xuất tại rạp',
    'Bảo trì khẩn cấp phòng chiếu',
    'Sự cố an toàn / thiên tai',
  ] as const;

  readonly effectiveCancelReason = computed(() => {
    const preset = this.cancelReasonPreset();
    return preset === 'OTHER' ? this.cancelReasonDetail().trim() : preset;
  });

  readonly drawerTitle = computed(() => {
    const mode = this.drawerMode();
    if (mode === 'add') return this.translate.instant('showtime.form.newTitle');
    if (mode === 'edit') return this.translate.instant('showtime.form.editTitle');
    return this.translate.instant('common.viewDetail');
  });

  readonly saving = this.showtimeStore.saving;

  showtimes = this.showtimeStore.showtimes;
  theaters = this.theaterStore.theaters;
  pagination = this.showtimeStore.pagination;
  loading = this.showtimeStore.loading;
  error = this.showtimeStore.error;

  readonly availableCount = computed(() => this.showtimes().filter((s) => s.availableSeats > 0).length);
  readonly soldOutCount = computed(() => this.showtimes().filter((s) => s.availableSeats <= 0).length);

  headerColumn = HEADER_COLUMNS.SHOWTIME;
  readonly ICON_COLORS = ICON_COLORS;
  readonly progressStrokeColor = {
    '0%': CHART_COLORS.success(),
    '100%': CHART_COLORS.primary(),
  };
  form!: FormGroup<{
    theaterId: FormControl<number | null>;
    dateRange: FormControl<Date[] | null>;
  }>;

  constructor() {
    this.initForm();
    this.form.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe(() => this.loadData(1));
  }

  ngOnInit() {
    this.theaterStore.loadTheaters({ page: 0, size: 200 });
    effect(
      () => {
        const theaters = this.theaters();
        if (theaters.length > 0 && !this.form.get('theaterId')?.value) {
          this.form.patchValue({ theaterId: theaters[0].id });
        }
      },
      { injector: this.injector },
    );
  }

  loadData(pageIndex: number, pageSize?: number) {
    const { theaterId, dateRange } = this.form.getRawValue();
    if (!theaterId) return;
    const size = pageSize ?? this.pagination()?.pageSize ?? 10;
    this.showtimeStore.loadShowtimesByTheaterId({
      theaterId: theaterId,
      dateRange: {
        startDate: dateRange ? formatDate(dateRange[0]) : undefined,
        endDate: dateRange ? formatDate(dateRange[1]) : undefined,
      },
      page: pageIndex - 1,
      size: size,
    });
  }

  onQueryParamsChange(params: NzTableQueryParams) {
    const { pageIndex, pageSize } = params;
    this.loadData(pageIndex, pageSize);
  }

  openModal(mode: 'add' | 'edit' | 'view', id?: number) {
    this.drawerMode.set(mode);
    this.drawerShowtimeId.set(id ?? null);
    this.drawerDirty.set(false);
    this.drawerVisible.set(true);
  }

  onDrawerSaved(): void {
    this.drawerVisible.set(false);
    this.drawerDirty.set(false);
    this.loadData(1);
  }

  submitDrawerForm(): void {
    this.showtimeFormRef()?.submit();
  }

  onDelete(id: number) {
    confirmDelete(this.modalService, this.translate, 'showtime.deleteTitle', () =>
      this.showtimeStore.deleteShowtime(id),
    );
  }

  onCancelShowtime(id: number) {
    this.counterOps.getShowtimeCancelImpact(id).subscribe({
      next: (impact) => {
        this.cancelTargetId.set(id);
        this.cancelImpact.set(impact);
        this.cancelReasonPreset.set(this.cancelPresets[0]);
        this.cancelReasonDetail.set('');
        this.cancelModalVisible.set(true);
      },
      error: () => {
        this.toast.createNotification({
          type: 'error',
          title: 'Không thể tải thông tin ảnh hưởng',
          message: 'Vui lòng thử lại.',
        });
      },
    });
  }

  closeCancelModal(): void {
    if (this.canceling()) return;
    this.cancelModalVisible.set(false);
  }

  confirmCancelShowtime(): void {
    const id = this.cancelTargetId();
    const reason = this.effectiveCancelReason();
    if (!id || reason.length < 3 || this.canceling()) return;
    this.canceling.set(true);
    this.showtimeService.cancelShowtime(id, reason).subscribe({
      next: () => {
        this.canceling.set(false);
        this.cancelModalVisible.set(false);
        this.toast.createNotification({
          type: 'success',
          title: 'Đã hủy suất chiếu (Bất khả kháng)',
          message: 'Hệ thống đang giải phóng ghế, xếp hàng hoàn tiền và gửi email cho khách.',
        });
        this.loadData(1);
      },
      error: () => {
        this.canceling.set(false);
        this.toast.createNotification({
          type: 'error',
          title: 'Không thể hủy suất chiếu',
          message: 'Vui lòng thử lại.',
        });
      },
    });
  }

  resetForm() {
    this.form.reset();
    const theaters = this.theaters();
    if (theaters.length > 0) {
      this.form.patchValue({ theaterId: theaters[0].id });
    }
  }

  private initForm() {
    this.form = this.fb.group({
      theaterId: this.fb.control<number | null>(null),
      dateRange: this.fb.control<Date[] | null>(null),
    });
  }
}
