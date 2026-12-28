import {
  Component,
  effect,
  inject,
  Injector,
  OnInit,
  ChangeDetectionStrategy,
} from '@angular/core';
import { NzModalService } from 'ng-zorro-antd/modal';
import { DatePipe } from '@angular/common';
import { NzButtonModule } from 'ng-zorro-antd/button';
import { NzIconModule } from 'ng-zorro-antd/icon';
import { NzSelectModule } from 'ng-zorro-antd/select';
import { NzSpaceModule } from 'ng-zorro-antd/space';
import {
  NzTableModule,
  NzTableQueryParams,
  NzTheadComponent,
  NzThMeasureDirective,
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
import { NzDropDownModule } from 'ng-zorro-antd/dropdown';
import { ICON_COLORS, CHART_COLORS } from '@shared/utils/colors';
import { confirmDelete } from '@shared/utils/confirm-delete';
import { saveFooter } from '@shared/utils/form-utils';
import { ShowtimeStore } from '@domain/showtime/data-access/showtime.store';
import { TheaterStore } from '@domain/theater/data-access/theater.store';
import { formatDate, timeFormat } from '@shared/utils/date.helper';
import { FormShowtimeComponent } from '@features/admin/showtime/form/showtime-form.component';
import { LoadingComponent } from '@shared/components/loading/loading.component';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { HEADER_COLUMNS } from '@core/constants/column';

@Component({
  selector: 'app-showtime',
  imports: [
    DatePipe,
    NzButtonModule,
    NzIconModule,
    NzSelectModule,
    NzSpaceModule,
    NzThMeasureDirective,
    NzTheadComponent,
    NzTableModule,
    NzWaveModule,
    NzSpinModule,
    NzAlertModule,
    ReactiveFormsModule,
    NzFormModule,
    FormsModule,
    NzDatePickerModule,
    NzTagModule,
    NzTooltipModule,
    NzProgressModule,
    NzDropDownModule,
    LoadingComponent,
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
private theaterStore = inject(TheaterStore);
private injector = inject(Injector);
private fb = inject(NonNullableFormBuilder);
private translate = inject(TranslateService);

  showtimes = this.showtimeStore.showtimes;
  theaters = this.theaterStore.theaters;
  pagination = this.showtimeStore.pagination;
  loading = this.showtimeStore.loading;
  error = this.showtimeStore.error;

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
    this.modalService.create({
      nzContent: FormShowtimeComponent,
      nzTitle: undefined,
      nzClosable: true,
      nzData: {
        mode: mode,
        id: id,
      },
      nzWidth: 900,
      nzKeyboard: true,
      nzFooter: mode === 'view' ? null : saveFooter<FormShowtimeComponent>(this.translate),
    });
  }

  onDelete(id: number) {
    confirmDelete(this.modalService, this.translate, 'showtime.deleteTitle', () =>
      this.showtimeStore.deleteShowtime(id),
    );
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
